package io.github.ajdailey.qcaret.ui.swt.markdown;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.view.DecodedImage;
import io.github.ajdailey.qcaret.app.view.MarkdownImageRequest;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.widgets.Display;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Pictures decoded within a limit. */
@Tag("swt")
class PicturesTest {
  private final MockMemory memory = new MockMemory(150L << 20);

  /** Writes a black PNG of 1 bit a pixel whose header can give another size than its data. */
  private static byte[] png(int width, int height, int headerWidth, int headerHeight)
      throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(bytes);
    out.write(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
    ByteArrayOutputStream header = new ByteArrayOutputStream();
    DataOutputStream fields = new DataOutputStream(header);
    fields.writeInt(headerWidth);
    fields.writeInt(headerHeight);
    fields.write(new byte[] {1, 0, 0, 0, 0});
    chunk(out, "IHDR", header.toByteArray());
    ByteArrayOutputStream data = new ByteArrayOutputStream();
    try (DeflaterOutputStream packed = new DeflaterOutputStream(data)) {
      byte[] row = new byte[1 + (width + 7) / 8];
      for (int i = 0; i < height; i++) {
        packed.write(row);
      }
    }
    chunk(out, "IDAT", data.toByteArray());
    chunk(out, "IEND", new byte[0]);
    return bytes.toByteArray();
  }

  private static void chunk(DataOutputStream out, String type, byte[] data) throws IOException {
    byte[] name = type.getBytes(StandardCharsets.US_ASCII);
    CRC32 crc = new CRC32();
    crc.update(name);
    crc.update(data);
    out.writeInt(data.length);
    out.write(name);
    out.write(data);
    out.writeInt((int) crc.getValue());
  }

  /** Regression: 48 KB unpacked to 1.6 GB and ran the heap out. */
  @Test
  void aSmallFileOfAGiganticPictureIsNotDecoded() throws Exception {
    byte[] file = png(20000, 20000, 20000, 20000);
    assertTrue(file.length < 100_000, file.length + " bytes");
    assertNull(Pictures.load(file, memory, Pictures.OWN, Pictures.ON));
    assertEquals(0, memory.reserved().get());
  }

  @Test
  void aSmallPictureScaledToAGiganticOneIsNotDecoded() throws Exception {
    assertNull(
        Pictures.load(
            png(10, 10, 10, 10),
            memory,
            new Pictures.Scale() {
              @Override
              public int[] of(int width, int height) {
                return new int[] {16000, 16000};
              }
            },
            Pictures.ON));
    assertEquals(0, memory.reserved().get());
  }

  /**
   * The first of two frames, and the larger of two icons; SWT reads no WebP on Windows or macOS.
   */
  @Test
  void anAnimationAndAnIconShowTheirFirstAndLargestPicture() {
    byte[] webp =
        Base64.getDecoder()
            .decode(
                "UklGRoQAAABXRUJQVlA4WAoAAAACAAAABwAABQAAQU5JTQYAAAAAAAAAAABBTk1G"
                    + "KAAAAAAAAAAAAAcAAAUAAGQAAAJWUDhMDwAAAC8HQAEABxD9j/4HIqL/AQBBTk1G"
                    + "KAAAAAAAAAAAAAcAAAUAAGQAAABWUDhMDwAAAC8HQAEAB9D/iP4HIqL/AQA=");
    ImageData data = Pictures.load(webp, memory, Pictures.OWN, Pictures.ON);
    if (data != null) {
      assertEquals(8, data.width);
      assertEquals(new RGB(255, 0, 0), data.palette.getRGB(data.getPixel(1, 1)));
    }
    byte[] icon =
        Base64.getDecoder()
            .decode(
                "AAABAAIAEBAAAAAAIABWAAAAJgAAABgYAAAAACAAYQAAAHwAAACJUE5HDQoaCgAA"
                    + "AA1JSERSAAAAEAAAABAIBgAAAB/z/2EAAAAdSURBVHicY+Q6IfefgQLARInmUQNG"
                    + "DRg1YDAZAAAaiAIPPBQOSAAAAABJRU5ErkJggolQTkcNChoKAAAADUlIRFIAAAAY"
                    + "AAAAGAgGAAAA4Hc9+AAAAChJREFUeJxj5Doh95+BhoCJloaPWjBqwagFoxaMWjBq"
                    + "wagFoxZQDwAAc94CH2uv+Z8AAAAASUVORK5CYII=");
    data = Pictures.load(icon, memory, Pictures.OWN, Pictures.ON);
    assertNotNull(data);
    assertEquals(24, data.width);
  }

  /** SWT unpacks what the header says, whatever follows. */
  @Test
  void theHeadersSizeBoundsTheData() throws Exception {
    ImageData data = Pictures.load(png(20000, 20000, 10, 10), memory, Pictures.OWN, Pictures.ON);
    if (data != null) {
      assertEquals(10, data.width);
      assertEquals(10, data.height);
    }
    assertEquals(0, memory.reserved().get());
  }

  @Test
  void everyFormatTheGuideNamesDecodes() {
    PaletteData palette = new PaletteData(0xff0000, 0xff00, 0xff);
    for (int format : new int[] {SWT.IMAGE_PNG, SWT.IMAGE_JPEG, SWT.IMAGE_BMP, SWT.IMAGE_TIFF}) {
      ImageLoader loader = new ImageLoader();
      // SWT's own TIFF writer, on Windows and macOS, takes rows without padding only.
      ImageData sample = new ImageData(32, 32, 24, palette, 1, new byte[32 * 32 * 3]);
      loader.data = new ImageData[] {sample};
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      loader.save(out, format);
      ImageData data = Pictures.load(out.toByteArray(), memory, Pictures.OWN, Pictures.ON);
      assertNotNull(data, "format " + format);
      assertEquals(32, data.width);
      assertEquals(32, data.height);
    }
    byte[] gif = {
      'G',
      'I',
      'F',
      '8',
      '9',
      'a',
      1,
      0,
      1,
      0,
      (byte) 0x80,
      0,
      0,
      0,
      0,
      0,
      -1,
      -1,
      -1,
      0x2C,
      0,
      0,
      0,
      0,
      1,
      0,
      1,
      0,
      0,
      2,
      2,
      0x44,
      1,
      0,
      0x3B
    };
    ImageData data = Pictures.load(gif, memory, Pictures.OWN, Pictures.ON);
    assertNotNull(data);
    assertEquals(1, data.width);
    assertEquals(0, memory.reserved().get());
  }

  private static MarkdownImageRequest request(int width) {
    return new MarkdownImageRequest(0, Path.of("mock.png"), "", width, 0, 0);
  }

  /** Regression: cairo takes no side over 32,767 pixels, and the pane failed on the image. */
  @Test
  void noPictureIsLongerThanTheToolkitDraws() throws Exception {
    MockMemory room = new MockMemory(1L << 30);
    SwtImageDecoder decoder = new SwtImageDecoder(800);
    byte[][] files = {png(1, 40000, 1, 40000), png(1, 50, 1, 50)};
    int[] widths = {0, 800};
    for (int i = 0; i < files.length; i++) {
      DecodedImage image = decoder.decode(files[i], request(widths[i]), room, Pictures.ON);
      assertNotNull(image);
      assertTrue(image.height() <= 32767, image.height() + " pixels high");
      assertTrue(image.width() >= 1);
    }
    DecodedImage stretched = decoder.decode(files[1], request(800), room, Pictures.ON);
    assertEquals(655, stretched.width(), "the proportions stay");
  }

  @Test
  void anImageTheToolkitRefusesShowsAsAPlaceholder() {
    Display display = new Display();
    try {
      PaneImages images = new PaneImages(display);
      MarkdownImageRequest request = request(0);
      images.reset(List.of(request));
      assertTrue(images.accept(request, new SwtDecodedImage(null)));
      assertTrue(images.failed(0));
      assertNull(images.image(0));
      assertEquals(0, images.live());
      images.dispose();
    } finally {
      display.dispose();
    }
  }
}
