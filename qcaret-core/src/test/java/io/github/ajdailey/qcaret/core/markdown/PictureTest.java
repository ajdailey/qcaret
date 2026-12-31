package io.github.ajdailey.qcaret.core.markdown;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** Sizes read from image headers written by hand, and claims a decode would allocate refused. */
class PictureTest {
  /** Bytes from hex pairs; {@code 'text'} for ASCII. */
  private static byte[] bytes(String text) {
    byte[] out = new byte[text.length()];
    int length = 0;
    for (String part : text.split(" ")) {
      byte[] next =
          part.startsWith("'")
              ? part.substring(1, part.length() - 1).getBytes(StandardCharsets.US_ASCII)
              : new byte[] {(byte) Integer.parseInt(part, 16)};
      System.arraycopy(next, 0, out, length, next.length);
      length += next.length;
    }
    return Arrays.copyOf(out, length);
  }

  private static byte[] padded(byte[] start, int length) {
    return Arrays.copyOf(start, length);
  }

  private static void size(int width, int height, long cost, Picture picture) {
    assertNotNull(picture);
    assertEquals(width, picture.width());
    assertEquals(height, picture.height());
    assertEquals(cost, picture.cost());
  }

  private static byte[] png(String width, String depth, String chunkLength) {
    return bytes(
        "89 'PNG' 0D 0A 1A 0A 00 00 00 0D 'IHDR' "
            + width
            + " 00 00 00 02 "
            + depth
            + " 02 00 00 00 00 00 00 00 "
            + chunkLength
            + " 'IDAT' 00 00 00 00 00 00 00 00 'IEND' 00 00 00 00");
  }

  @Test
  void aPngGivesItsHeadersSize() {
    size(3, 2, 6 * Picture.BYTES, Picture.read(png("00 00 00 03", "08", "00 00 00 00")));
    size(3, 2, 6 * Picture.DEEP_BYTES, Picture.read(png("00 00 00 03", "10", "00 00 00 00")));
    size(
        1 << 20,
        2,
        (2L << 20) * Picture.BYTES,
        Picture.read(png("00 10 00 00", "08", "00 00 00 00")));
    assertNull(Picture.read(png("00 00 00 00", "08", "00 00 00 00")));
    assertNull(Picture.read(png("7F FF FF FF", "08", "00 00 00 00")), "no toolkit draws it");
    assertNull(Picture.read(png("00 00 00 03", "08", "7F FF FF FF")), "a chunk past the file");
    byte[] last = png("00 00 00 03", "08", "00 00 00 00");
    last[last.length - 12] = 0x7F;
    assertNull(Picture.read(last), "the last chunk past the file");
  }

  @Test
  void aJpegGivesItsOneFrameHeader() {
    String table = "FF C4 00 03 00 ";
    String frame = "FF C0 00 0B 08 00 02 00 03 01 00 00 00 ";
    String color = "FF C2 00 11 08 00 02 00 03 03 01 11 00 02 11 00 03 11 00 ";
    String end = "FF DA 00 00";
    size(3, 2, 6 * 7, Picture.read(bytes("FF D8 " + table + "FF " + frame + end)));
    size(3, 2, 6 * 13, Picture.read(bytes("FF D8 " + color + end)));
    assertNull(Picture.read(bytes("FF D8 " + frame + color + end)), "two frames");
    assertNull(Picture.read(bytes("FF D8 " + table + end)), "no frame");
    assertNull(
        Picture.read(bytes("FF D8 FF C0 00 0B 08 00 02 00 03 0A 00 00 00 " + end)),
        "10 components");
  }

  /** An animation would unpack every frame, and only the first shows. */
  @Test
  void aGifEndsAfterItsFirstFrame() {
    String start = "'GIF89a' 03 00 02 00 00 00 00 ";
    String control = "21 F9 04 00 00 00 00 00 ";
    String image = "2C 00 00 00 00 03 00 02 00 00 02 01 44 00 ";
    Picture picture = Picture.read(bytes(start + control + image + control + image + "3B"));
    size(3, 2, 6 * Picture.BYTES, picture);
    assertArrayEquals(bytes(start + control + image + "3B"), picture.bytes());
    Picture outside =
        Picture.read(bytes(start + "2C 00 00 00 00 00 10 02 00 00 02 01 44 00 " + "3B"));
    size(4096, 2, 8192 * Picture.BYTES, outside);
  }

  @Test
  void aBmpGivesItsHeadersSizeAndNoClaimPastTheFile() {
    String file = "'BM' 00 00 00 00 00 00 00 00 36 00 00 00 28 00 00 00 03 00 00 00 ";
    String rest = " 00 00 00 00 00 00 00 00 ";
    byte[] flipped =
        bytes(file + "FE FF FF FF 01 00 18 00 00 00 00 00 FF FF FF 7F" + rest + "00 00 00 00");
    size(3, 2, 6 * Picture.BYTES, Picture.read(padded(flipped, 80)));
    byte[] packed =
        bytes(file + "02 00 00 00 01 00 08 00 01 00 00 00 FF FF FF 7F" + rest + "00 00 00 00");
    assertNull(Picture.read(padded(packed, 80)), "compressed data past the file");
    byte[] table =
        bytes(file + "02 00 00 00 01 00 08 00 00 00 00 00 00 00 00 00" + rest + "FF FF FF 7F");
    assertNull(Picture.read(padded(table, 80)), "a color table past the largest");
  }

  private static byte[] tiff(String strips, String next) {
    return padded(
        bytes(
            "'II' 2A 00 08 00 00 00 03 00 00 01 03 00 01 00 00 00 03 00 00 00 01 01 03 00 01 00 00"
                + " 00 02 00 00 00 17 01 04 00 "
                + strips
                + " "
                + next),
        80);
  }

  @Test
  void aTiffIsItsFirstPageWithNoClaimPastTheFile() {
    Picture picture = Picture.read(tiff("01 00 00 00 06 00 00 00", "08 00 00 00"));
    size(3, 2, 6 * Picture.BYTES, picture);
    assertArrayEquals(tiff("01 00 00 00 06 00 00 00", "00 00 00 00"), picture.bytes());
    assertNull(Picture.read(tiff("01 00 00 00 FF FF FF 7F", "00 00 00 00")), "a strip");
    assertNull(Picture.read(tiff("FF FF FF 7F 08 00 00 00", "00 00 00 00")), "their count");
  }

  @Test
  void onlyAStillWebpIsRead() {
    String start = "'RIFF' 00 00 00 00 'WEBP' ";
    String canvas = " 00 00 00 02 00 00 01 00 00";
    size(3, 2, 60, Picture.read(bytes(start + "'VP8X' 0A 00 00 00 10" + canvas)));
    assertNull(Picture.read(bytes(start + "'VP8X' 0A 00 00 00 02" + canvas)), "animated");
    size(3, 2, 60, Picture.read(bytes(start + "'VP8L' 00 00 00 00 2F 02 40 00 00")));
  }

  /** Regression: 65,535 tags that share 15 MiB of values took 20 minutes to read. */
  @Test
  void theWorkIsBoundedWhateverAFileClaims() {
    final int size = 15 << 20;
    ByteBuffer tags = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    tags.put(bytes("'II' 2A 00 08 00 00 00 FF FF"));
    ByteBuffer strips = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    strips.put(bytes("'II' 2A 00 08 00 00 00 01 00"));
    strips.putShort((short) 273).putShort((short) 3).putInt((size - 100) / 2).putInt(100);
    for (int i = 0; i < 65535; i++) {
      tags.putShort((short) (i + 1)).putShort((short) 3).putInt(1 << 20).putInt(800000);
    }
    ByteBuffer chunks = ByteBuffer.allocate(size);
    chunks.put(
        bytes("89 'PNG' 0D 0A 1A 0A 00 00 00 0D 'IHDR' 00 00 00 01 00 00 00 01 08 02 00 00"));
    chunks.position(33);
    while (chunks.remaining() >= 12) {
      chunks.putInt(0).put(bytes("'tEXt'")).putInt(0);
    }
    byte[] fill = new byte[size];
    Arrays.fill(fill, (byte) 0xFF);
    fill[1] = (byte) 0xD8;
    byte[] blocks = new byte[size];
    Arrays.fill(blocks, (byte) 1);
    System.arraycopy(bytes("'GIF89a' 01 00 01 00 00 00 00 21 FE"), 0, blocks, 0, 15);
    for (final byte[] file : List.of(tags.array(), strips.array(), chunks.array(), fill, blocks)) {
      assertTimeoutPreemptively(
          Duration.ofSeconds(30),
          new Executable() {
            @Override
            public void execute() {
              assertNull(Picture.read(file));
            }
          });
    }
  }

  @Test
  void aTiffsTagsAscend() {
    byte[] file = tiff("01 00 00 00 06 00 00 00", "00 00 00 00");
    file[22] = 0;
    assertNull(Picture.read(file), "the width twice");
  }

  @Test
  void anotherFormatAndACutFileGiveNothing() {
    assertNull(Picture.read(new byte[0]));
    assertNull(Picture.read(bytes("'<svg' 20 'xmlns' 00 00 00 00 00 00 00 00")));
    byte[] whole = png("00 00 00 03", "08", "00 00 00 00");
    for (int length = 0; length < 26; length++) {
      assertNull(Picture.read(Arrays.copyOf(whole, length)));
    }
  }
}
