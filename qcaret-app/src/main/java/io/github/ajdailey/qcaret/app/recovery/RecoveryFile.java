package io.github.ajdailey.qcaret.app.recovery;

import io.github.ajdailey.qcaret.core.buffer.ChunkVisitor;
import io.github.ajdailey.qcaret.core.buffer.TextSnapshot;
import io.github.ajdailey.qcaret.core.concurrent.CpuSteps;
import io.github.ajdailey.qcaret.core.document.DocumentBuilder;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import io.github.ajdailey.qcaret.core.io.AtomicFiles;
import io.github.ajdailey.qcaret.core.io.ContentWriter;
import io.github.ajdailey.qcaret.core.io.Digests;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * One buffer's recovery file, format version 1: the line {@code QCARET-RECOVERY 1}, {@code
 * key=value} header lines in UTF-8 with backslash escapes, a blank line, the body, a line break and
 * {@code END <SHA-256 of the body in hex>}. The body is UTF-8 unless the text holds an unpaired
 * surrogate, which UTF-8 cannot carry: then UTF-16BE, written and read one char at a time because
 * the JDK's coder replaces such a char.
 *
 * <p>The text streams through the file in chunks, so no copy of it exists as one array while
 * writing. Every method blocks and runs on a worker.
 */
public final class RecoveryFile {
  /** The file name suffix. */
  public static final String SUFFIX = ".qcr";

  /** The body encoding of a text without unpaired surrogates. */
  public static final String UTF_8 = "UTF-8";

  /** The body encoding of a text with an unpaired surrogate. */
  public static final String UTF_16BE = "UTF-16BE";

  private static final String MAGIC = "QCARET-RECOVERY 1";
  private static final String END = "END ";
  private static final int DIGEST_CHARS = 64;

  /** Bytes after the body: the line break, {@code END }, the digest and a line break. */
  private static final int TRAILER_BYTES = 1 + END.length() + DIGEST_CHARS + 1;

  private static final int MAX_HEADER_BYTES = 4 << 20;

  private static final Runnable NO_STEP =
      new Runnable() {
        @Override
        public void run() {
          // Nothing waits for the write.
        }
      };

  /** Bytes read, or chars written, per {@link CpuSteps} step. */
  private static final int BLOCK_BYTES = 1 << 20;

  /** The file is not a complete recovery file, or its trailer digest does not match the body. */
  public static final class DamagedException extends IOException {
    private static final long serialVersionUID = 1L;

    DamagedException(String message) {
      super(message);
    }
  }

  /**
   * A file's header.
   *
   * @param id the buffer id, a plain file name
   * @param path the file's absolute path, empty for an untitled buffer
   * @param title the untitled title
   * @param created ISO-8601 time of the buffer's first write
   * @param written ISO-8601 time of this write
   * @param revision the document revision
   * @param encoding the charset of the original file
   * @param bom true when the original file has a byte order mark
   * @param lineEnding {@code LF}, {@code CRLF} or {@code CR}
   * @param baseSize the original file's size, -1 for none
   * @param baseModified ISO-8601 modification time of the original file, empty for none
   * @param baseSha256 SHA-256 of the original file in hex, empty for none
   * @param language the grammar the user chose, empty for detection
   * @param selection {@code anchor,caret} pairs, {@code ;}-separated, the primary first
   * @param bodyEncoding {@link #UTF_8} or {@link #UTF_16BE}; set by {@link #write}
   */
  public record Header(
      String id,
      String path,
      String title,
      String created,
      String written,
      long revision,
      String encoding,
      boolean bom,
      String lineEnding,
      long baseSize,
      String baseModified,
      String baseSha256,
      String language,
      String selection,
      String bodyEncoding) {
    Header withBodyEncoding(String value) {
      return new Header(
          id,
          path,
          title,
          created,
          written,
          revision,
          encoding,
          bom,
          lineEnding,
          baseSize,
          baseModified,
          baseSha256,
          language,
          selection,
          value);
    }
  }

  /**
   * A read file.
   *
   * @param header the header
   * @param text the buffer's text, to build the document from
   */
  public record Loaded(Header header, DocumentBuilder text) {}

  private RecoveryFile() {}

  /**
   * Writes a file through a temporary file and an atomic move.
   *
   * @param file the target
   * @param header the header; {@code bodyEncoding} is ignored
   * @param text the buffer's text
   * @throws IOException when the write fails; the target is then unchanged
   */
  public static void write(Path file, Header header, final TextSnapshot text) throws IOException {
    write(file, header, text, NO_STEP);
  }

  /**
   * Writes a file as {@link #write(Path, Header, TextSnapshot)} does.
   *
   * @param file the file
   * @param header the header
   * @param text the buffer's text
   * @param step runs after each block read or written; a disk that stops ends the steps
   * @throws IOException as {@link #write(Path, Header, TextSnapshot)} does
   */
  static void write(Path file, Header header, final TextSnapshot text, final Runnable step)
      throws IOException {
    final boolean wide =
        CpuSteps.run(
            null,
            new CpuSteps.Step<Boolean>() {
              @Override
              public Boolean run() {
                return hasUnpairedSurrogate(text, step);
              }
            });
    final Header complete = header.withBodyEncoding(wide ? UTF_16BE : UTF_8);
    AtomicFiles.writeOwnerOnly(
        file,
        new ContentWriter() {
          @Override
          public void write(OutputStream out) throws IOException {
            out.write(headerBytes(complete));
            MessageDigest sha = Digests.sha256();
            writeBody(text, wide, sha, out, step);
            String trailer = "\n" + END + Digests.hex(sha) + "\n";
            out.write(trailer.getBytes(StandardCharsets.US_ASCII));
          }
        });
  }

  /** Reports whether the text holds a surrogate without its partner; pairs may span two chunks. */
  static boolean hasUnpairedSurrogate(TextSnapshot text, final Runnable step) {
    final boolean[] found = new boolean[1];
    final boolean[] high = new boolean[1];
    text.readChunks(
        0,
        text.length(),
        new ChunkVisitor() {
          @Override
          public void chunk(CharSequence chunk, int start, int end) {
            for (int i = start; i < end; i++) {
              char c = chunk.charAt(i);
              if (high[0] != Character.isLowSurrogate(c)) {
                found[0] = true;
              }
              high[0] = Character.isHighSurrogate(c);
            }
            step.run();
          }
        });
    return found[0] || high[0];
  }

  /**
   * Writes the body {@value #BLOCK_BYTES} chars at a time: each step encodes and digests into
   * memory, and the calling thread writes.
   */
  private static void writeBody(
      final TextSnapshot text,
      final boolean wide,
      MessageDigest sha,
      OutputStream out,
      Runnable step)
      throws IOException {
    final ByteArrayOutputStream pending = new ByteArrayOutputStream();
    final DigestOutputStream digesting = new DigestOutputStream(pending, sha);
    // The writer holds a high surrogate across calls, so a pair may span two chunks.
    final Writer writer = wide ? null : new OutputStreamWriter(digesting, StandardCharsets.UTF_8);
    final byte[] block = new byte[2 * BLOCK_BYTES];
    int length = text.length();
    for (int from = 0; from < length; from += BLOCK_BYTES) {
      final int start = from;
      final int end = Math.min(length, from + BLOCK_BYTES);
      CpuSteps.run(
          null,
          new CpuSteps.Step<Void>() {
            @Override
            public Void run() throws IOException {
              if (wide) {
                writeWide(text, start, end, block, digesting);
              } else {
                writeUtf8(text, start, end, writer);
              }
              return null;
            }
          });
      pending.writeTo(out);
      pending.reset();
      step.run();
    }
  }

  private static void writeWide(
      TextSnapshot text, int from, int to, final byte[] block, final OutputStream out)
      throws IOException {
    try {
      text.readChunks(
          from,
          to,
          new ChunkVisitor() {
            @Override
            public void chunk(CharSequence chunk, int start, int end) {
              try {
                int n = 0;
                for (int i = start; i < end; i++) {
                  char c = chunk.charAt(i);
                  block[n++] = (byte) (c >>> 8);
                  block[n++] = (byte) c;
                  if (n == block.length) {
                    out.write(block, 0, n);
                    n = 0;
                  }
                }
                out.write(block, 0, n);
              } catch (IOException e) {
                throw new UncheckedIOException(e);
              }
            }
          });
    } catch (UncheckedIOException e) {
      throw e.getCause();
    }
  }

  private static void writeUtf8(TextSnapshot text, int from, int to, final Writer writer)
      throws IOException {
    try {
      text.readChunks(
          from,
          to,
          new ChunkVisitor() {
            @Override
            public void chunk(CharSequence chunk, int start, int end) {
              try {
                writer.append(chunk, start, end);
              } catch (IOException e) {
                throw new UncheckedIOException(e);
              }
            }
          });
    } catch (UncheckedIOException e) {
      throw e.getCause();
    }
    writer.flush();
  }

  private static byte[] headerBytes(Header h) {
    StringBuilder text = new StringBuilder(MAGIC).append('\n');
    line(text, "id", h.id());
    line(text, "path", h.path());
    line(text, "title", h.title());
    line(text, "created", h.created());
    line(text, "written", h.written());
    line(text, "revision", Long.toString(h.revision()));
    line(text, "encoding", h.encoding());
    line(text, "bom", Boolean.toString(h.bom()));
    line(text, "lineEnding", h.lineEnding());
    line(text, "base.size", Long.toString(h.baseSize()));
    line(text, "base.modified", h.baseModified());
    line(text, "base.sha256", h.baseSha256());
    line(text, "language", h.language());
    line(text, "selection", h.selection());
    line(text, "bodyEncoding", h.bodyEncoding());
    return text.append('\n').toString().getBytes(StandardCharsets.UTF_8);
  }

  private static void line(StringBuilder text, String key, String value) {
    text.append(key).append('=');
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '\\' -> text.append("\\\\");
        case '\n' -> text.append("\\n");
        case '\r' -> text.append("\\r");
        default -> text.append(c);
      }
    }
    text.append('\n');
  }

  private static String unescape(String value) {
    StringBuilder text = new StringBuilder(value.length());
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == '\\' && i + 1 < value.length()) {
        char next = value.charAt(++i);
        text.append(next == 'n' ? '\n' : next == 'r' ? '\r' : next);
      } else {
        text.append(c);
      }
    }
    return text.toString();
  }

  /**
   * Reads a file's header and checks the body against the trailer digest.
   *
   * @param file the file
   * @return the header
   * @throws DamagedException when the file is not complete or the digest does not match
   * @throws IOException when the file cannot be read
   */
  public static Header check(Path file) throws IOException {
    return read(file, null, LoadReservation.UNMETERED);
  }

  /**
   * Reads a file's header without reading the body.
   *
   * @param file the file
   * @return the header
   * @throws DamagedException when the header does not parse
   * @throws IOException when the file cannot be read
   */
  public static Header header(Path file) throws IOException {
    try (FileChannel channel = OsTraits.current().regularOpen().openNoFollow(file);
        InputStream in = new BufferedInputStream(Channels.newInputStream(channel))) {
      return parseHeader(in, new long[1]);
    }
  }

  /**
   * Reads a file, its body straight into rope leaves.
   *
   * @param file the file
   * @param reservation charged as the text arrives
   * @return the header and the text
   * @throws DamagedException when the file is not complete or the digest does not match
   * @throws io.github.ajdailey.qcaret.core.document.LoadTooLargeException when the budget cannot
   *     hold the text
   * @throws IOException when the file cannot be read
   */
  public static Loaded load(Path file, LoadReservation reservation) throws IOException {
    DocumentBuilder text = new DocumentBuilder();
    Header header = read(file, text, reservation);
    return new Loaded(header, text);
  }

  private static Header read(Path file, DocumentBuilder text, LoadReservation reservation)
      throws IOException {
    try (FileChannel channel = OsTraits.current().regularOpen().openNoFollow(file);
        InputStream in = new BufferedInputStream(Channels.newInputStream(channel))) {
      long size = channel.size();
      long[] consumed = new long[1];
      Header header = parseHeader(in, consumed);
      long body = size - consumed[0] - TRAILER_BYTES;
      if (body < 0) {
        throw new DamagedException("Truncated");
      }
      MessageDigest sha = Digests.sha256();
      if (UTF_16BE.equals(header.bodyEncoding())) {
        readWide(in, body, sha, text, reservation);
      } else {
        readUtf8(in, body, sha, text, reservation);
      }
      String trailer = new String(in.readNBytes(TRAILER_BYTES), StandardCharsets.US_ASCII);
      if (!trailer.equals("\n" + END + Digests.hex(sha) + "\n")) {
        throw new DamagedException("Digest mismatch");
      }
      return header;
    }
  }

  private static Header parseHeader(InputStream in, long[] consumed) throws IOException {
    String first = readLine(in, consumed);
    if (!MAGIC.equals(first)) {
      throw new DamagedException("Not a recovery file");
    }
    Map<String, String> keys = new HashMap<String, String>();
    while (true) {
      String line = readLine(in, consumed);
      if (line == null) {
        throw new DamagedException("Truncated");
      }
      if (line.isEmpty()) {
        break;
      }
      int equals = line.indexOf('=');
      if (equals <= 0) {
        throw new DamagedException("Malformed header");
      }
      keys.put(line.substring(0, equals), unescape(line.substring(equals + 1)));
    }
    String id = keys.get("id");
    String bodyEncoding = keys.get("bodyEncoding");
    if (id == null || !(UTF_8.equals(bodyEncoding) || UTF_16BE.equals(bodyEncoding))) {
      throw new DamagedException("Malformed header");
    }
    try {
      return new Header(
          id,
          keys.getOrDefault("path", ""),
          keys.getOrDefault("title", ""),
          keys.getOrDefault("created", ""),
          keys.getOrDefault("written", ""),
          Long.parseLong(keys.getOrDefault("revision", "0")),
          keys.getOrDefault("encoding", UTF_8),
          "true".equals(keys.get("bom")),
          keys.getOrDefault("lineEnding", "LF"),
          Long.parseLong(keys.getOrDefault("base.size", "-1")),
          keys.getOrDefault("base.modified", ""),
          keys.getOrDefault("base.sha256", ""),
          keys.getOrDefault("language", ""),
          keys.getOrDefault("selection", ""),
          bodyEncoding);
    } catch (NumberFormatException e) {
      throw new DamagedException("Malformed header");
    }
  }

  /** Reads up to a line feed; null at the end of the stream or past the header's limit. */
  private static String readLine(InputStream in, long[] consumed) throws IOException {
    ByteArrayOutputStream line = new ByteArrayOutputStream();
    while (consumed[0] < MAX_HEADER_BYTES) {
      int b = in.read();
      if (b < 0) {
        return null;
      }
      consumed[0]++;
      if (b == '\n') {
        return line.toString(StandardCharsets.UTF_8);
      }
      line.write(b);
    }
    return null;
  }

  /** Reads the body block by block; each block is digested and decoded as a step. */
  private static void readUtf8(
      InputStream in,
      final long length,
      final MessageDigest sha,
      final DocumentBuilder text,
      final LoadReservation reservation)
      throws IOException {
    final CharsetDecoder decoder =
        StandardCharsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
    final ByteBuffer bytes = ByteBuffer.allocate(BLOCK_BYTES);
    final CharBuffer chars = CharBuffer.allocate(BLOCK_BYTES);
    long left = length;
    while (left > 0) {
      int want = (int) Math.min(left, bytes.remaining());
      final int read = in.readNBytes(bytes.array(), bytes.position(), want);
      if (read < want) {
        throw new DamagedException("Truncated");
      }
      left -= read;
      final long remaining = left;
      CpuSteps.run(
          null,
          new CpuSteps.Step<Void>() {
            @Override
            public Void run() throws IOException {
              sha.update(bytes.array(), bytes.position(), read);
              bytes.position(bytes.position() + read);
              bytes.flip();
              decode(decoder, bytes, chars, remaining == 0, text);
              bytes.compact();
              charge(text, reservation, length - remaining);
              return null;
            }
          });
    }
    CpuSteps.run(
        null,
        new CpuSteps.Step<Void>() {
          @Override
          public Void run() throws IOException {
            if (length == 0) {
              bytes.flip();
              decode(decoder, bytes, chars, true, text);
            }
            if (decoder.flush(chars).isError()) {
              throw new DamagedException("Not UTF-8");
            }
            drain(chars, text);
            return null;
          }
        });
  }

  private static void charge(DocumentBuilder text, LoadReservation reservation, long read)
      throws IOException {
    if (text != null) {
      reservation.charge(text.heapBytes(), read);
    }
  }

  private static void decode(
      CharsetDecoder decoder,
      ByteBuffer bytes,
      CharBuffer chars,
      boolean last,
      DocumentBuilder text)
      throws IOException {
    while (true) {
      CoderResult result = decoder.decode(bytes, chars, last);
      if (result.isError()) {
        throw new DamagedException("Not UTF-8");
      }
      drain(chars, text);
      if (result.isUnderflow()) {
        return;
      }
    }
  }

  private static void drain(CharBuffer chars, DocumentBuilder text) throws IOException {
    chars.flip();
    if (text != null) {
      text.append(chars.array(), 0, chars.limit());
    }
    chars.clear();
  }

  /** Reads a UTF-16BE body block by block; each block is digested and converted as a step. */
  private static void readWide(
      InputStream in,
      long length,
      final MessageDigest sha,
      final DocumentBuilder text,
      final LoadReservation reservation)
      throws IOException {
    if (length % 2 != 0) {
      throw new DamagedException("Odd body length");
    }
    final byte[] block = new byte[BLOCK_BYTES];
    final char[] chars = new char[BLOCK_BYTES / 2];
    long left = length;
    while (left > 0) {
      final int want = (int) Math.min(left, block.length);
      if (in.readNBytes(block, 0, want) < want) {
        throw new DamagedException("Truncated");
      }
      left -= want;
      final long read = length - left;
      CpuSteps.run(
          null,
          new CpuSteps.Step<Void>() {
            @Override
            public Void run() throws IOException {
              sha.update(block, 0, want);
              if (text != null) {
                for (int i = 0; i < want; i += 2) {
                  chars[i / 2] = (char) ((block[i] & 0xff) << 8 | block[i + 1] & 0xff);
                }
                text.append(chars, 0, want / 2);
              }
              charge(text, reservation, read);
              return null;
            }
          });
    }
  }
}
