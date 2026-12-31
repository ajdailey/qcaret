package io.github.ajdailey.qcaret.core.markdown;

import java.util.Arrays;
import java.util.Set;

/**
 * An image file's size from its own header, read before the toolkit decodes it: a file of some
 * kilobytes can unpack to gigabytes. Reads PNG, JPEG, GIF, BMP, ICO, TIFF and WebP.
 *
 * @param bytes the file to decode; only the first frame of a GIF or page of a TIFF
 * @param width the width in pixels
 * @param height the height in pixels
 * @param cost the heap SWT's decode takes at its peak, in bytes: for all images of an ICO or a WebP
 */
@SuppressWarnings("ArrayRecordComponent")
public record Picture(byte[] bytes, int width, int height, long cost) {
  /** No toolkit draws a longer side; the products of two fit a long. */
  private static final int MAX_SIDE = 1 << 24;

  /** TIFF tags: width, height, bits, strip offsets, samples, rows and strip lengths. */
  private static final Set<Integer> SIZING = Set.of(256, 257, 258, 273, 277, 278, 279);

  /** The bits per pixel of a BMP. */
  private static final Set<Integer> DEPTHS = Set.of(1, 4, 8, 16, 24, 32);

  private static final int[] PNG = {0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

  /** The heap a decode takes per pixel at its peak, measured with SWT 3.136: at most 7. */
  static final int JPEG_BYTES = 8;

  /** As above for the other formats: at most 10. */
  static final int BYTES = 10;

  /** As above for samples of 16 bits. */
  static final int DEEP_BYTES = 20;

  /**
   * Reads a file's header.
   *
   * @param file the file's content
   * @return the picture, or null for another format, a damaged header, or a block that claims to be
   *     longer than the file
   */
  public static Picture read(byte[] file) {
    try {
      return new Reader(file).picture();
    } catch (ArrayIndexOutOfBoundsException e) {
      return null;
    }
  }

  /** Reads a content; a position past its end throws {@link ArrayIndexOutOfBoundsException}. */
  private static final class Reader {
    private final byte[] file;
    private boolean little = true;

    Reader(byte[] file) {
      this.file = file;
    }

    Picture picture() {
      if (starts(0, "BM")) {
        return bmp(file, 14);
      }
      if (starts(0, "GIF8")) {
        return gif();
      }
      if (starts(0, "RIFF") && starts(8, "WEBP")) {
        return webp();
      }
      if (starts(0, "II") || starts(0, "MM")) {
        little = file[0] == 'I';
        return u16(2) == 42 ? tiff() : null;
      }
      if (u8(0) == 0xFF && u8(1) == 0xD8) {
        return jpeg();
      }
      if (u16(0) == 0 && u16(2) == 1) {
        return ico();
      }
      return png(0, file.length);
    }

    private Picture of(byte[] bytes, long width, long height, int perPixel) {
      if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE) {
        return null;
      }
      return new Picture(bytes, (int) width, (int) height, width * height * perPixel);
    }

    private Picture png(int from, int end) {
      for (int i = 0; i < PNG.length; i++) {
        if (u8(from + i) != PNG[i]) {
          return null;
        }
      }
      little = false;
      if (!starts(from + 12, "IHDR")) {
        return null;
      }
      long at = from + 8L;
      while (at < end) {
        int chunk = (int) at;
        at += 12 + u32(chunk);
        if (at > end) {
          return null;
        }
        if (starts(chunk + 4, "IEND")) {
          break;
        }
      }
      return of(file, u32(from + 16), u32(from + 20), u8(from + 24) == 16 ? DEEP_BYTES : BYTES);
    }

    /** The largest frame header before the first scan. */
    private Picture jpeg() {
      little = false;
      Picture found = null;
      int at = 2;
      while (true) {
        while (u8(at) == 0xFF && u8(at + 1) == 0xFF) {
          at++;
        }
        if (u8(at) != 0xFF) {
          return null;
        }
        int marker = u8(at + 1);
        if (marker == 0xDA || marker == 0xD9) {
          return found;
        }
        boolean frame =
            marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
        if (frame) {
          Picture next = of(file, u16(at + 7), u16(at + 5), JPEG_BYTES);
          if (next == null) {
            return null;
          }
          if (found == null || next.cost > found.cost) {
            found = next;
          }
        }
        at += 2 + u16(at + 2);
      }
    }

    /** The file up to its first image. */
    private Picture gif() {
      int at = 13 + colors(u8(10));
      while (u8(at) == 0x21) {
        at = blocks(at + 2);
      }
      if (u8(at) != 0x2C) {
        return null;
      }
      int width = Math.max(u16(6), u16(at + 1) + u16(at + 5));
      int height = Math.max(u16(8), u16(at + 3) + u16(at + 7));
      int end = blocks(at + 11 + colors(u8(at + 9)));
      byte[] first = Arrays.copyOf(file, end + 1);
      first[end] = 0x3B;
      return of(first, width, height, BYTES);
    }

    private static int colors(int flags) {
      return (flags & 0x80) == 0 ? 0 : 3 << ((flags & 7) + 1);
    }

    /** Returns the end of the data blocks at a position. */
    private int blocks(int from) {
      int at = from;
      while (u8(at) != 0) {
        at += 1 + u8(at);
      }
      return at + 1;
    }

    private Picture bmp(byte[] bytes, int header) {
      long size = u32(header);
      if (size == 12) {
        return of(bytes, u16(header + 4), u16(header + 6), BYTES);
      }
      // SWT allocates the compressed data and the color table as claimed.
      boolean compressed = u32(header + 16) != 0;
      if (size < 40
          || !DEPTHS.contains(u16(header + 14))
          || u32(header + 32) > 256
          || compressed && u32(header + 20) > file.length) {
        return null;
      }
      return of(bytes, s32(header + 4), Math.abs(s32(header + 8)), BYTES);
    }

    /** Sums the images, each from its own header: the directory holds a byte per side. */
    private Picture ico() {
      Picture largest = null;
      long cost = 0;
      int count = u16(4);
      for (int i = 0; i < count; i++) {
        little = true;
        long size = u32(6 + 16 * i + 8);
        long at = u32(6 + 16 * i + 12);
        if (at + size > file.length) {
          return null;
        }
        Picture next =
            u8((int) at) == PNG[0] ? png((int) at, (int) (at + size)) : bmp(file, (int) at);
        if (next == null) {
          return null;
        }
        cost += next.cost;
        if (largest == null || next.cost > largest.cost) {
          largest = next;
        }
      }
      return largest == null ? null : new Picture(file, largest.width, largest.height, cost);
    }

    /** The first page alone. */
    private Picture tiff() {
      int at = position(u32(4));
      int entries = u16(at);
      long width = 0;
      long height = 0;
      int perPixel = BYTES;
      for (int i = 0; i < entries; i++) {
        int entry = at + 2 + 12 * i;
        int tag = u16(entry);
        long largest = largest(entry, tag);
        if (tag == 256) {
          width = largest;
        } else if (tag == 257) {
          height = largest;
        } else if (tag == 258 && largest > 16) {
          return null;
        } else if (tag == 258 && largest > 8) {
          perPixel = DEEP_BYTES;
        }
      }
      int next = at + 2 + 12 * entries;
      byte[] first = file.clone();
      Arrays.fill(first, next, next + 4, (byte) 0);
      return of(first, width, height, perPixel);
    }

    /**
     * Returns the largest value of a tag. SWT allocates what the values of the strip tags 273 and
     * 279 claim, so none may pass the file's length, nor their sum in 279.
     */
    private long largest(int entry, int tag) {
      int type = u16(entry + 2);
      if (type != 3 && type != 4) {
        // SWT reads no other type for the tags that size anything.
        inFile(SIZING.contains(tag) ? Long.MAX_VALUE : 0);
        return 0;
      }
      int size = type == 3 ? 2 : 4;
      long count = u32(entry + 4);
      int at = count * size <= 4 ? entry + 8 : position(u32(entry + 8));
      inFile(at + count * size);
      long largest = 0;
      long sum = 0;
      for (int i = 0; i < count; i++) {
        long value = size == 2 ? u16(at + i * size) : u32(at + i * size);
        largest = Math.max(largest, value);
        sum += value;
      }
      if (tag == 273) {
        inFile(largest);
      } else if (tag == 279) {
        inFile(sum);
      }
      return largest;
    }

    private Picture webp() {
      if (starts(12, "VP8X")) {
        long width = 1 + (u32(24) & 0xFFFFFF);
        long height = 1 + (u32(27) & 0xFFFFFF);
        long frames = 0;
        for (long at = 12;
            at + 8 <= file.length;
            at += 8 + u32((int) at + 4) + (u8((int) at + 4) & 1)) {
          frames += starts((int) at, "ANMF") ? 1 : 0;
        }
        Picture canvas = of(file, width, height, BYTES);
        return canvas == null
            ? null
            : new Picture(
                file, canvas.width, canvas.height, canvas.cost * Math.clamp(frames, 1, 1 << 11));
      }
      if (starts(12, "VP8L")) {
        long bits = u32(21);
        return of(file, 1 + (bits & 0x3FFF), 1 + (bits >> 14 & 0x3FFF), BYTES);
      }
      return starts(12, "VP8 ") ? of(file, u16(26) & 0x3FFF, u16(28) & 0x3FFF, BYTES) : null;
    }

    private int position(long at) {
      inFile(at);
      return (int) at;
    }

    private void inFile(long at) {
      if (at > file.length) {
        throw new ArrayIndexOutOfBoundsException();
      }
    }

    private boolean starts(int at, String text) {
      for (int i = 0; i < text.length(); i++) {
        if (u8(at + i) != text.charAt(i)) {
          return false;
        }
      }
      return true;
    }

    private int u8(int at) {
      return file[at] & 0xFF;
    }

    private int u16(int at) {
      return little ? u8(at) | u8(at + 1) << 8 : u8(at) << 8 | u8(at + 1);
    }

    private long u32(int at) {
      return little ? u16(at) | (long) u16(at + 2) << 16 : (long) u16(at) << 16 | u16(at + 2);
    }

    private long s32(int at) {
      return (int) u32(at);
    }
  }
}
