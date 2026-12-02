package io.github.ajdailey.qcaret.core.io;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Parses a Java properties file that QCaret wrote or a text editor saved: one leading UTF-8 BOM is
 * dropped, and the rest decodes as UTF-8, or as ISO-8859-1 when a strict UTF-8 decoder reports a
 * malformed sequence. QCaret writes ASCII with Unicode escapes, which reads the same either way.
 */
public final class PropertiesFiles {
  private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

  private PropertiesFiles() {}

  /**
   * Parses a file's bytes.
   *
   * @param bytes the content
   * @return the properties
   * @throws IOException when the text cannot be read
   * @throws IllegalArgumentException when the text holds a malformed Unicode escape
   */
  public static Properties parse(byte[] bytes) throws IOException {
    int start = bomLength(bytes);
    String text;
    try {
      text =
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(bytes, start, bytes.length - start))
              .toString();
    } catch (CharacterCodingException e) {
      text = new String(bytes, start, bytes.length - start, StandardCharsets.ISO_8859_1);
    }
    Properties properties = new Properties();
    properties.load(new StringReader(text));
    return properties;
  }

  private static int bomLength(byte[] bytes) {
    if (bytes.length < BOM.length) {
      return 0;
    }
    for (int i = 0; i < BOM.length; i++) {
      if (bytes[i] != BOM[i]) {
        return 0;
      }
    }
    return BOM.length;
  }
}
