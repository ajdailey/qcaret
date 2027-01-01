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

  /** Regression: an interlaced PNG of 4.6 MB took 29 s to decode. */
  @Test
  void anInterlacedPngHasALimitOfItsOwn() {
    byte[] most = png("00 80 00 00", "08", "00 00 00 00");
    byte[] more = png("00 80 00 01", "08", "00 00 00 00");
    assertNotNull(Picture.read(more), "not interlaced");
    most[28] = 1;
    more[28] = 1;
    size(1 << 23, 2, Picture.MAX_INTERLACED * Picture.BYTES, Picture.read(most));
    assertNull(Picture.read(more));
    byte[] icon = icon(more);
    icon[6] = 0;
    assertNull(Picture.read(icon), "inside an icon");
    icon = icon(most);
    icon[6] = 0;
    assertArrayEquals(most, Picture.read(icon).bytes());
  }

  /** An icon of one picture. */
  private static byte[] icon(byte[] png) {
    byte[] start = bytes("00 00 01 00 01 00 10 10 00 00 01 00 18 00 00 00 00 00 16 00 00 00");
    byte[] icon = Arrays.copyOf(start, start.length + png.length);
    icon[14] = (byte) png.length;
    System.arraycopy(png, 0, icon, start.length, png.length);
    return icon;
  }

  @Test
  void aJpegGivesItsOneFrameHeader() {
    String table = "FF C4 00 03 00 ";
    String frame = "FF C0 00 0B 08 00 02 00 03 01 00 00 00 ";
    String color = "FF C2 00 11 08 00 02 00 03 03 01 11 00 02 11 00 03 11 00 ";
    String end = "FF DA 00 08 01 01 00 00 00 00";
    size(3, 2, 6 * 7, Picture.read(bytes("FF D8 " + table + "FF " + frame + end)));
    size(3, 2, 6 * 13, Picture.read(bytes("FF D8 " + color + end)));
    assertNull(Picture.read(bytes("FF D8 " + frame + color + end)), "two frames");
    assertNull(Picture.read(bytes("FF D8 " + table + end)), "no frame");
    assertNull(
        Picture.read(bytes("FF D8 FF C0 00 0B 08 00 02 00 03 0A 00 00 00 " + end)),
        "10 components");
  }

  /** Regression: 218 KB with 4,000 scans took 42 s to decode. */
  @Test
  void aJpegOfManyScansIsRefused() {
    String progressive = "FF D8 FF C2 00 11 08 00 02 00 03 03 01 11 00 02 11 00 03 11 00 ";
    String parts = "FF D8 FF C0 00 11 08 00 02 00 03 03 01 11 00 02 11 00 03 11 00 ";
    String scan = "FF DA 00 08 01 01 00 00 00 00 12 34 ";
    for (String start : new String[] {progressive, parts}) {
      assertNotNull(Picture.read(bytes(start + scan.repeat(Picture.MAX_SCANS) + "FF D9")));
      assertNull(Picture.read(bytes(start + scan.repeat(Picture.MAX_SCANS + 1) + "FF D9")));
    }
    // All components in the first scan of a baseline file: a decoder reads no other one.
    String whole = "FF DA 00 0C 03 01 00 02 00 03 00 00 3F 00 ";
    assertNotNull(Picture.read(bytes(parts + whole.repeat(Picture.MAX_SCANS + 1))));
    assertNull(
        Picture.read(bytes(parts.replace("FF C0", "FF CA") + scan)), "an arithmetic coded one");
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
  void aWebpIsItsFirstFrame() {
    String start = "'RIFF' 00 00 00 00 'WEBP' ";
    String header = "'VP8X' 0A 00 00 00 ";
    size(3, 2, 60, Picture.read(bytes(start + header + "10 00 00 00 02 00 00 01 00 00")));
    size(3, 2, 60, Picture.read(bytes(start + "'VP8L' 00 00 00 00 2F 02 40 00 00")));
    String frame = "'ANMF' 14 00 00 00 00 00 00 00 00 00 01 00 00 00 00 00 64 00 00 00 ";
    Picture first =
        Picture.read(
            bytes(
                start
                    + header
                    + "12 00 00 00 02 00 00 01 00 00 'ANIM' 02 00 00 00 00 00 "
                    + frame
                    + "'mock' "
                    + frame
                    + "'more'"));
    size(2, 1, 20, first);
    assertEquals(6, first.canvas());
    assertArrayEquals(
        bytes("'RIFF' 1A 00 00 00 'WEBP' " + header + "10 00 00 00 01 00 00 00 00 00 'mock'"),
        first.bytes());
    assertNull(Picture.read(bytes(start + header + "02 00 00 00 02 00 00 01 00 00")), "no frame");
    assertNull(
        Picture.read(bytes(start + header + "02 00 00 00 02 00 00 01 00 00 " + frame)),
        "a frame past the file");
  }

  /** Regression: a picture larger than its frame or entry passed the limit of a page. */
  @Test
  void aPictureLargerThanTheFileClaimsIsRefused() {
    String start = "'RIFF' 00 00 00 00 'WEBP' 'VP8X' 0A 00 00 00 02 00 00 00 03 00 00 03 00 00 ";
    String length = "'ANMF' 14 00 00 00 ";
    String rest = " 64 00 00 00 'mock'";
    assertNotNull(
        Picture.read(bytes(start + length + "01 00 00 01 00 00 01 00 00 01 00 00" + rest)));
    for (String frame :
        List.of(
            "01 00 00 01 00 00 02 00 00 01 00 00",
            "01 00 00 01 00 00 01 00 00 02 00 00",
            "00 00 00 00 00 00 04 00 00 00 00 00",
            "FF FF FF 00 00 00 00 00 00 00 00 00")) {
      assertNull(Picture.read(bytes(start + length + frame + rest)), frame);
    }

    // The entry says 16 x 16.
    assertNotNull(Picture.read(icon(png("00 00 00 10", "08", "00 00 00 00"))));
    assertNull(Picture.read(icon(png("00 00 00 11", "08", "00 00 00 00"))));
    byte[] large = icon(png("00 00 01 00", "08", "00 00 00 00"));
    assertNull(Picture.read(large));
    large[6] = 0;
    assertNotNull(Picture.read(large));
    // Some tools write a side of 512 as 0 too.
    large = icon(png("00 00 02 00", "08", "00 00 00 00"));
    large[6] = 0;
    assertEquals(1024, Picture.read(large).canvas());
    large = icon(png("7F FF FF FF", "08", "00 00 00 00"));
    large[6] = 0;
    assertNull(Picture.read(large));
    String bitmap = " 01 00 18 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ";
    assertNotNull(
        Picture.read(icon(bytes("28 00 00 00 10 00 00 00 20 00 00 00" + bitmap + "00 00 00 00"))));
    assertNull(
        Picture.read(icon(bytes("28 00 00 00 11 00 00 00 20 00 00 00" + bitmap + "00 00 00 00"))));
    assertNull(
        Picture.read(icon(bytes("28 00 00 00 10 00 00 00 22 00 00 00" + bitmap + "00 00 00 00"))));
  }

  /** A browser chooses among all pictures of an icon, not only the largest one. */
  @Test
  void everyPictureOfAnIcoCounts() {
    String bitmap = "28 00 00 00 20 00 00 00 40 00 00 00 01 00 18 00 00 00 00 00 ";
    String rest = "00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ";
    String entry = " 00 00 01 00 18 00 28 00 00 00 26 00 00 00 ";
    String start = "00 00 01 00 02 00 20 20" + entry;
    assertEquals(2048, Picture.read(bytes(start + "20 20" + entry + bitmap + rest)).canvas());
    assertNull(Picture.read(bytes(start + "10 20" + entry + bitmap + rest)), "the smaller entry");
    String last = " 00 00 01 00 18 00 28 00 00 00 16 04 00 00 ";
    String many = ("20 20" + last).repeat(65);
    assertNull(Picture.read(bytes("00 00 01 00 41 00 " + many + bitmap + rest)), "65 pictures");
    assertEquals(
        64 * 1024,
        Picture.read(bytes("00 00 01 00 40 00 " + many + bitmap + rest)).canvas(),
        "64 pictures");
  }

  @Test
  void anIcoIsItsLargestPictureInTheFile() {
    String image = "28 00 00 00 20 00 00 00 40 00 00 00 01 00 18 00 00 00 00 00 ";
    String rest = "00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ";
    String small = "10 10 00 00 01 00 18 00 28 00 00 00 ";
    String large = "20 20 00 00 01 00 18 00 28 00 00 00 ";
    String outside = "00 00 00 00 01 00 18 00 28 00 00 7F ";
    byte[] file =
        bytes(
            "00 00 01 00 03 00 "
                + small
                + "36 00 00 00 "
                + large
                + "5E 00 00 00 "
                + outside
                + "36 00 00 00 "
                + image.replace("20 00 00 00 40", "10 00 00 00 20")
                + rest
                + image
                + rest);
    Picture picture = Picture.read(file);
    size(32, 32, 1024 * Picture.BYTES, picture);
    assertArrayEquals(
        bytes("00 00 01 00 01 00 " + large + "16 00 00 00 " + image + rest), picture.bytes());
    byte[] png = png("00 00 00 03", "08", "00 00 00 00");
    assertArrayEquals(png, Picture.read(icon(png)).bytes());
    size(3, 2, 60, Picture.read(icon(png)));
    assertNull(Picture.read(bytes("00 00 01 00 00 00")), "no picture");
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
