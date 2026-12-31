package io.github.ajdailey.qcaret.core.markdown;

import java.util.Arrays;
import java.util.Set;

/**
 * An image file's size from its own header, read before the toolkit decodes it: a file of some
 * kilobytes can unpack to gigabytes. Reads PNG, JPEG, GIF, BMP, TIFF and a still WebP; anything
 * unusual is refused.
 *
 * @param bytes the file to decode; only the first frame of a GIF or page of a TIFF
 * @param width the width in pixels
 * @param height the height in pixels
 * @param cost the heap SWT's decode takes at its peak, in bytes
 */
@SuppressWarnings("ArrayRecordComponent")
public record Picture(byte[] bytes, int width, int height, long cost) {
  /** The most pixels decoded: a decode cannot be canceled, and this bounds its time. */
  static final long MAX_PIXELS = 1L << 27;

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

  /** The bits per pixel of a BMP. */
  private static final Set<Integer> DEPTHS = Set.of(1, 4, 8, 16, 24, 32);

  private static final int[] PNG = {0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

  /**
   * Reads a file's header, looking at no more than {@link #MAX_LOOKS} bytes.
   *
   * @param file the file's content
   * @return the picture, or null for another format, a damaged or unusual header, a block that
   *     claims to be longer than the file and more than {@link #MAX_PIXELS} pixels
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
      return new Picture(bytes, (int) width, (int) height, width * height * perPixel);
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
      return at > file.length
          ? null
          : of(file, u32(16), u32(20), u8(24) == 16 ? DEEP_BYTES : BYTES);
    }

    /** The one frame header before the first scan. */
    private Picture jpeg() {
      Picture found = null;
      long at = 2;
      while (true) {
        int marker = u16(at);
        if (marker == 0xFFDA) {
          return found;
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
          int components = u8(at + 9);
          if (found != null || components != 1 && components != 3 && components != 4) {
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

    /** A still one: every frame of an animation would be decoded. */
    private Picture webp() {
      if (!starts(8, "WEBPVP8")) {
        return null;
      }
      int kind = u8(15);
      if (kind == 'X') {
        boolean animated = (u8(20) & 2) != 0;
        return animated ? null : of(file, 1 + (u32(24) & 0xFFFFFF), 1 + (u32(26) >> 8), BYTES);
      }
      if (kind == 'L') {
        long bits = u32(21);
        return of(file, 1 + (bits & 0x3FFF), 1 + (bits >> 14 & 0x3FFF), BYTES);
      }
      return kind == ' ' ? of(file, u16(26) & 0x3FFF, u16(28) & 0x3FFF, BYTES) : null;
    }
  }
}
