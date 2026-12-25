package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.about.UserGuide;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.io.LocalFiles;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Where a Markdown preview reads its local images: {@link #DISK} for a document's files through
 * {@link LocalFiles}, so a device, FIFO or path reaching the network is refused and a read stops at
 * {@link MarkdownImages#MAX_FILE_BYTES}; {@link #GUIDE} for the user guide's images in the jar.
 * Each method blocks; call on a worker.
 */
interface MarkdownImageFiles {
  /** The files on disk. */
  MarkdownImageFiles DISK =
      new MarkdownImageFiles() {
        @Override
        @WorkerThread
        public long size(Path path) throws IOException {
          return LocalFiles.attributes(path).size();
        }

        @Override
        @WorkerThread
        public long modified(Path path) throws IOException {
          return LocalFiles.attributes(path).lastModifiedTime().toMillis();
        }

        @Override
        @WorkerThread
        public byte[] read(Path path) throws IOException {
          return LocalFiles.read(path, (int) MarkdownImages.MAX_FILE_BYTES);
        }
      };

  /** The user guide's images, under {@link UserGuide#TAB_FOLDER}; they never change. */
  MarkdownImageFiles GUIDE =
      new MarkdownImageFiles() {
        @Override
        @WorkerThread
        public long size(Path path) throws IOException {
          return UserGuide.image(path).length;
        }

        @Override
        @WorkerThread
        public long modified(Path path) {
          return 0;
        }

        @Override
        @WorkerThread
        public byte[] read(Path path) throws IOException {
          return UserGuide.image(path);
        }
      };

  /**
   * Returns an image's size.
   *
   * @param path the image
   * @return its size in bytes
   * @throws IOException when it cannot be read
   */
  @WorkerThread
  long size(Path path) throws IOException;

  /**
   * Returns an image's modification time, for the decode cache.
   *
   * @param path the image
   * @return milliseconds since the epoch
   * @throws IOException when it cannot be read
   */
  @WorkerThread
  long modified(Path path) throws IOException;

  /**
   * Reads an image.
   *
   * @param path the image
   * @return its bytes
   * @throws IOException when it cannot be read
   */
  @WorkerThread
  byte[] read(Path path) throws IOException;
}
