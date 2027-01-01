package io.github.ajdailey.qcaret.core.markdown;

import java.util.Arrays;
import java.util.Set;

/**
 * An image file's size from its own header, read before the toolkit decodes it: a file of some
 * kilobytes can unpack to gigabytes. Reads PNG, JPEG, GIF, BMP, TIFF, WebP and ICO; anything
 * unusual is refused.
 *
 * @param bytes the file to decode: only the first frame of a GIF or WebP, page of a TIFF or the
 *     largest picture of an ICO
 * @param width the width in pixels
 * @param height the height in pixels
 * @param cost the heap SWT's decode takes at its peak, in bytes
 * @param canvas the pixels a program that shows the whole file unpacks at a time
 */
@SuppressWarnings("ArrayRecordComponent")
public record Picture(byte[] bytes, int width, int height, long cost, long canvas) {
  /** The most pixels decoded: a decode cannot be canceled, and this bounds its time. */
  static final long MAX_PIXELS = 1L << 27;

  /**
   * As above for an interlaced PNG, which SWT's own decoder on Windows and macOS takes pixel by
   * pixel: at most 3.3 s measured on two processors.
   */
  static final long MAX_INTERLACED = 1L << 24;

  /** The most bytes looked at in one file, whatever it claims; a photo's header takes some 100. */
  static final int MAX_LOOKS = 1 << 20;

  /** The heap a decode takes per pixel at its peak, measured with SWT 3.136: at most 10. */
  static final int BYTES = 10;

  /** As above for samples of 16 bits. */
  static final int DEEP_BYTES = 20;

  /** As above for a JPEG, and what each of its components adds. */
  static final int JPEG_BYTES = 4;

  static final int COMPONENT_BYTES = 3;

  /** TIFF tags SWT reads: width, height, bits, strip offsets, samples, rows and strip lengths. */
  private static final Set<Integer> SIZING = Set.of(256, 257, 258, 273, 277, 278, 279);

  /** More tags than any photo has. */
  private static final int MAX_TAGS = 200;

  /**
   * More scans than encoders write, which is about 10: a decode goes over all pixels for each, even
   * one of a few bytes. With {@link #MAX_PIXELS} it bounds the time.
   */
  static final int MAX_SCANS = 20;

  /** More pictures than any icon has. */
  private static final int MAX_ICONS = 64;

  /** The bits per pixel of a BMP. */
  private static final Set<Integer> DEPTHS = Set.of(1, 4, 8, 16, 24, 32);

  private static final int[] PNG = {0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

  /**
   * Reads a file's header, looking at no more than {@link #MAX_LOOKS} bytes.
   *
   * @param file the file's content
   * @return the picture, or null for another format, a damaged or unusual header, a block that
   *     claims to be longer than the file and more than {@link #MAX_PIXELS} pixels, or {@link
   *     #MAX_INTERLACED} in an interlaced PNG
   */
  public static Picture read(byte[] file) {
    try {
      return new Reader(file).picture();
    } catch (ArrayIndexOutOfBoundsException e) {
      return null;
    }
  }

  /**
   * Reads a content. Every look goes through {@link #u8}, which counts it. A look past the end and
   * one past the count throw {@link ArrayIndexOutOfBoundsException}.
   */
  private static final class Reader {
    private final byte[] file;
    private boolean little = true;
    private int looks;

    Reader(byte[] file) {
      this.file = file;
    }

    private int u8(long at) {
      if (at < 0 || at >= file.length || ++looks > MAX_LOOKS) {
        throw new ArrayIndexOutOfBoundsException();
      }
      return file[(int) at] & 0xFF;
    }

    private int u16(long at) {
      return little ? u8(at) | u8(at + 1) << 8 : u8(at) << 8 | u8(at + 1);
    }

    private long u32(long at) {
      return little ? u16(at) | (long) u16(at + 2) << 16 : (long) u16(at) << 16 | u16(at + 2);
    }

    private boolean starts(long at, String text) {
      for (int i = 0; i < text.length(); i++) {
        if (u8(at + i) != text.charAt(i)) {
          return false;
        }
      }
      return true;
    }

    private Picture of(byte[] bytes, long width, long height, int perPixel) {
      // The first two bounds keep the product from overflowing.
      if (width < 1
          || height < 1
          || width > MAX_PIXELS
          || height > MAX_PIXELS
          || width * height > MAX_PIXELS) {
        return null;
      }
      return new Picture(
          bytes, (int) width, (int) height, width * height * perPixel, width * height);
    }

    Picture picture() {
      if (starts(0, "BM")) {
        return bmp();
      }
      if (starts(0, "GIF8")) {
        return gif();
      }
      if (starts(0, "RIFF")) {
        return webp();
      }
      if (starts(0, "II") || starts(0, "MM")) {
        little = u8(0) == 'I';
        return u16(2) == 42 ? tiff() : null;
      }
      if (u16(0) == 0 && u16(2) == 1) {
        return ico();
      }
      little = false;
      return u16(0) == 0xFFD8 ? jpeg() : png();
    }

    private Picture png() {
      for (int i = 0; i < PNG.length; i++) {
        if (u8(i) != PNG[i]) {
          return null;
        }
      }
      if (!starts(12, "IHDR")) {
        return null;
      }
      // SWT allocates a chunk as long as it claims to be.
      long at = PNG.length;
      boolean ended = false;
      while (at < file.length && !ended) {
        ended = starts(at + 4, "IEND");
        at += 12 + u32(at);
      }
      if (at > file.length) {
        return null;
      }
      Picture found = of(file, u32(16), u32(20), u8(24) == 16 ? DEEP_BYTES : BYTES);
      boolean slow = found != null && u8(28) != 0 && found.canvas > MAX_INTERLACED;
      return slow ? null : found;
    }

    /** The one frame header before the first scan, of a baseline or progressive file. */
    private Picture jpeg() {
      Picture found = null;
      int components = 0;
      boolean progressive = false;
      long at = 2;
      while (true) {
        int marker = u16(at);
        if (marker == 0xFFDA) {
          // A baseline file with every component in its first scan has no other one.
          boolean single = !progressive && u8(at + 4) == components;
          return found == null || single || fewScans(at) ? found : null;
        }
        if (marker == 0xFFFF) {
          // A fill byte.
          at++;
          continue;
        }
        if (marker < 0xFFC0 || marker == 0xFFD9) {
          return null;
        }
        boolean frame =
            marker <= 0xFFCF && marker != 0xFFC4 && marker != 0xFFC8 && marker != 0xFFCC;
        if (frame) {
          components = u8(at + 9);
          progressive = marker == 0xFFC2;
          if (found != null
              || marker > 0xFFC2
              || components != 1 && components != 3 && components != 4) {
            return null;
          }
          int perPixel = JPEG_BYTES + COMPONENT_BYTES * components;
          found = of(file, u16(at + 7), u16(at + 5), perPixel);
          if (found == null) {
            return null;
          }
        }
        at += 2 + u16(at + 2);
      }
    }

    /**
     * Reports whether the scans from the first one on are few. Looks once at each byte of the coded
     * data, which the count of looks cannot hold for a photo.
     */
    private boolean fewScans(long first) {
      int count = 0;
      for (int i = (int) first; i < file.length - 1; i++) {
        if (file[i] == (byte) 0xFF && file[i + 1] == (byte) 0xDA) {
          count++;
          if (count > MAX_SCANS) {
            return false;
          }
        }
      }
      return true;
    }

    /** The file up to its first image, as SWT decodes every one. */
    private Picture gif() {
      long at = 13 + colors(u8(10));
      while (u8(at) == 0x21) {
        at = blocks(at + 2);
      }
      if (u8(at) != 0x2C) {
        return null;
      }
      int width = Math.max(u16(6), u16(at + 1) + u16(at + 5));
      int height = Math.max(u16(8), u16(at + 3) + u16(at + 7));
      int end = (int) blocks(at + 11 + colors(u8(at + 9)));
      byte[] first = Arrays.copyOf(file, end + 1);
      first[end] = 0x3B;
      return of(first, width, height, BYTES);
    }

    private static int colors(int flags) {
      return (flags & 0x80) == 0 ? 0 : 3 << ((flags & 7) + 1);
    }

    /** Returns the end of the data blocks at a position. */
    private long blocks(long from) {
      long at = from;
      int length = u8(at);
      while (length != 0) {
        at += 1 + length;
        length = u8(at);
      }
      return at + 1;
    }

    private Picture bmp() {
      // SWT allocates the compressed data and the color table as claimed.
      boolean compressed = u32(30) != 0;
      if (u32(14) < 40
          || !DEPTHS.contains(u16(28))
          || u32(46) > 256
          || compressed && u32(34) > file.length) {
        return null;
      }
      return of(file, u32(18), Math.abs((long) (int) u32(22)), BYTES);
    }

    /** The first page alone, as SWT decodes every one. Its tags must ascend, so none repeats. */
    private Picture tiff() {
      long at = u32(4);
      int entries = u16(at);
      if (entries > MAX_TAGS) {
        return null;
      }
      long width = 0;
      long height = 0;
      int perPixel = BYTES;
      int last = 0;
      for (int i = 0; i < entries; i++) {
        long entry = at + 2 + 12L * i;
        int tag = u16(entry);
        if (tag <= last || tag == 322) {
          // Out of order, or in tiles.
          return null;
        }
        last = tag;
        if (!SIZING.contains(tag)) {
          if (!inFile(entry)) {
            return null;
          }
          continue;
        }
        long value = sizing(entry, tag);
        if (value < 0) {
          return null;
        }
        if (tag == 256) {
          width = value;
        } else if (tag == 257) {
          height = value;
        } else if (tag == 258 && value > 8) {
          perPixel = DEEP_BYTES;
        }
      }
      long next = at + 2 + 12L * entries;
      u8(next + 3);
      byte[] first = file.clone();
      Arrays.fill(first, (int) next, (int) next + 4, (byte) 0);
      return of(first, width, height, perPixel);
    }

    /** Reports whether a tag's value is inside the file; SWT reads as far as it points. */
    private boolean inFile(long entry) {
      int type = u16(entry + 2);
      long count = u32(entry + 4);
      long size = type == 5 || type == 10 || type == 12 ? 8 : type == 4 || type == 9 ? 4 : 2;
      return count * size <= 4 || u32(entry + 8) + count * size <= file.length;
    }

    /**
     * Returns the largest value of a tag that sizes something, or -1 when it is unusual. SWT
     * allocates what the strip tags 273 and 279 claim, so none may pass the file's length, nor
     * their sum in 279.
     */
    private long sizing(long entry, int tag) {
      int type = u16(entry + 2);
      long count = u32(entry + 4);
      boolean strips = tag == 273 || tag == 279;
      if (type != 3 && type != 4 || count < 1 || !strips && count > (tag == 258 ? 4 : 1)) {
        return -1;
      }
      int size = type == 3 ? 2 : 4;
      long from = count * size <= 4 ? entry + 8 : u32(entry + 8);
      long largest = 0;
      long sum = 0;
      for (long i = 0; i < count; i++) {
        long value = size == 2 ? u16(from + i * size) : u32(from + i * size);
        largest = Math.max(largest, value);
        sum += value;
      }
      boolean refused =
          tag == 273 && largest > file.length
              || tag == 279 && sum > file.length
              || tag == 258 && largest > 16
              || tag == 277 && largest > 4;
      return refused ? -1 : largest;
    }

    /** A still one, or the first frame of an animation as a still one. */
    private Picture webp() {
      if (!starts(8, "WEBPVP8")) {
        return null;
      }
      int kind = u8(15);
      if (kind == 'X') {
        if (u32(16) != 10) {
          return null;
        }
        Picture canvas = of(file, 1 + (u32(24) & 0xFFFFFF), 1 + (u32(26) >> 8), BYTES);
        return canvas != null && (u8(20) & 2) != 0 ? frame(canvas) : canvas;
      }
      if (kind == 'L') {
        long bits = u32(21);
        return of(file, 1 + (bits & 0x3FFF), 1 + (bits >> 14 & 0x3FFF), BYTES);
      }
      return kind == ' ' ? of(file, u16(26) & 0x3FFF, u16(28) & 0x3FFF, BYTES) : null;
    }

    /** The first ANMF chunk of an animation: its data after a header for its own size. */
    private Picture frame(Picture canvas) {
      long at = 12;
      while (!starts(at, "ANMF")) {
        long size = u32(at + 4);
        at += 8 + size + (size & 1);
      }
      long end = at + 8 + u32(at + 4);
      int from = (int) at + 24;
      // Half the left and top edge, and the sides less one.
      long right = 2 * (u32(at + 8) & 0xFFFFFF) + 1 + (u32(at + 14) & 0xFFFFFF);
      long bottom = 2 * (u32(at + 11) & 0xFFFFFF) + 1 + (u32(at + 16) >> 8);
      if (end > file.length || end < from || right > canvas.width || bottom > canvas.height) {
        return null;
      }
      byte[] still = new byte[30 + (int) end - from];
      System.arraycopy(file, 0, still, 0, 30);
      size(still, 4, still.length - 8);
      // Alpha stays, the animation goes.
      still[20] = (byte) (u8(20) & 0x10);
      System.arraycopy(file, (int) at + 14, still, 24, 6);
      System.arraycopy(file, from, still, 30, (int) end - from);
      Picture first = of(still, 1 + (u32(at + 14) & 0xFFFFFF), 1 + (u32(at + 16) >> 8), BYTES);
      return in(first, canvas.canvas);
    }

    private static Picture in(Picture picture, long canvas) {
      return picture == null
          ? null
          : new Picture(picture.bytes, picture.width, picture.height, picture.cost, canvas);
    }

    /**
     * The largest picture of the directory that lies in the file, alone. A browser can choose any,
     * so none may be larger than its entry says, and the canvas is the sum of all.
     */
    private Picture ico() {
      int count = u16(4);
      if (count > MAX_ICONS) {
        return null;
      }
      long best = -1;
      long largest = 0;
      long canvas = 0;
      for (int i = 0; i < count; i++) {
        long entry = 6 + 16L * i;
        long at = u32(entry + 12);
        if (at >= file.length) {
          continue;
        }
        long pixels = pixels(at, u8(entry), u8(entry + 1));
        if (pixels < 0) {
          return null;
        }
        canvas += pixels;
        if (pixels > largest && at + u32(entry + 8) <= file.length) {
          largest = pixels;
          best = entry;
        }
      }
      if (best < 0) {
        return null;
      }
      int from = (int) u32(best + 12);
      int length = (int) u32(best + 8);
      if (u8(from) == PNG[0]) {
        Reader png = new Reader(Arrays.copyOfRange(file, from, from + length));
        png.looks = looks;
        png.little = false;
        return in(png.png(), canvas);
      }
      if (!DEPTHS.contains(u16(from + 14)) || u32(from + 16) != 0 || u32(from + 32) > 256) {
        return null;
      }
      byte[] single = new byte[22 + length];
      System.arraycopy(file, 0, single, 0, 4);
      single[4] = 1;
      System.arraycopy(file, (int) best, single, 6, 12);
      size(single, 18, 22);
      System.arraycopy(file, from, single, 22, length);
      return in(of(single, u32(from + 4), u32(from + 8) / 2, BYTES), canvas);
    }

    /**
     * Returns the pixels of an icon's PNG or bitmap, or -1 when it is unusual or larger than its
     * entry says: 0 there is 256, or more in the files of some tools.
     */
    private long pixels(long at, int width, int height) {
      boolean png = u8(at) == PNG[0];
      if (png ? !starts(at + 12, "IHDR") : u32(at) != 40) {
        return -1;
      }
      little = !png;
      long wide = u32(at + (png ? 16 : 4));
      // A bitmap's height counts the mask too.
      long high = png ? u32(at + 20) : u32(at + 8) / 2;
      little = true;
      boolean refused =
          width != 0 && wide > width
              || height != 0 && high > height
              || wide > MAX_PIXELS
              || high > MAX_PIXELS
              || wide * high > MAX_PIXELS;
      return refused ? -1 : wide * high;
    }

    /** Writes a size, lowest byte first. */
    private static void size(byte[] to, int at, int value) {
      for (int i = 0; i < 4; i++) {
        to[at + i] = (byte) (value >> 8 * i);
      }
    }
  }
}
