package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Saves of a file whose earlier save hangs in the middle of a write in place. */
class HungSaveTest {
  /** ISO-8859-1 whose encoder blocks once armed, when the target is truncated. */
  private static final class MidWrite extends Charset {
    final AtomicBoolean armed = new AtomicBoolean();
    final CountDownLatch reached = new CountDownLatch(1);
    final CountDownLatch back = new CountDownLatch(1);
    private final Path target;

    MidWrite(Path target) {
      super("X-QCARET-TEST-MID-WRITE", null);
      this.target = target;
    }

    @Override
    public boolean contains(Charset other) {
      return StandardCharsets.ISO_8859_1.contains(other);
    }

    @Override
    public CharsetDecoder newDecoder() {
      return StandardCharsets.ISO_8859_1.newDecoder();
    }

    private boolean truncated() {
      try {
        return Files.size(target) == 0;
      } catch (IOException e) {
        return false;
      }
    }

    @Override
    public CharsetEncoder newEncoder() {
      return new CharsetEncoder(this, 1, 1) {
        @Override
        protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
          if (armed.get() && truncated() && armed.compareAndSet(true, false)) {
            reached.countDown();
            HungRun.awaitUninterruptibly(back);
          }
          while (in.hasRemaining()) {
            if (!out.hasRemaining()) {
              return CoderResult.OVERFLOW;
            }
            out.put((byte) in.get());
          }
          return CoderResult.UNDERFLOW;
        }
      };
    }
  }

  @TempDir Path temp;

  private Path a;
  private MidWrite gate;
  private HungRun run;

  @BeforeEach
  void create() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    a = Files.writeString(temp.resolve("a.txt"), "a\n").toRealPath();
    // A file with a second hard link is written in place.
    assumeTrue(Files.getFileStore(a).supportsFileAttributeView("unix"));
    Files.createLink(temp.resolve("link.txt"), a);
    gate = new MidWrite(a);
    run = new HungRun(temp, false, new HungDrive());
    run.awaitRestore();
    run.windows.open(run.windows.first(), a);
    run.documents().saveWithEncoding(gate);
    run.windows.settle("the encoding");
    run.documents().activeEditor().type("OLD TEXT THAT IS LONG ");
    gate.armed.set(true);
    run.documents().save();
    run.windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return gate.reached.getCount() == 0;
          }
        },
        "the hung save");
    run.documents().activeEditor().cancel();
  }

  @AfterEach
  void close() throws InterruptedException {
    if (run != null) {
      gate.back.countDown();
      run.windows.close();
    }
  }

  private void saveAs(Path target) {
    run.documents().saveAs();
    run.windows.views.get(0).saveChooser.accept(target);
  }

  /** Waits until a write waits for the hung one or, without a lock, has ended. */
  private void awaitSecond(final DocumentController documents) throws InterruptedException {
    run.windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !documents.activeDocument().isDirty()
                || run.documents().writes().locks().waiting() > 0;
          }
        },
        "the second save");
  }

  @Test
  void aSaveAsBackToItsFileWaits() throws Exception {
    saveAs(temp.resolve("b.txt"));
    run.awaitClean();
    run.documents().activeEditor().type("NEW ");
    saveAs(a);
    awaitSecond(run.documents());
    assertTrue(run.documents().activeDocument().isDirty());
    gate.back.countDown();
    run.awaitClean();
    run.windows.settle("the saves");
    assertEquals(run.documents().activeDocument().text().toString(), Files.readString(a));
    assertFalse(run.documents().activeDocument().isDirty());
    assertEquals(0, run.documents().writes().locks().size());
  }

  @Test
  void aSaveOfAnotherWindowWaits() throws Exception {
    saveAs(temp.resolve("b.txt"));
    run.awaitClean();
    ApplicationController second = run.windows.second();
    second.documents().newDocument();
    second.documents().activeEditor().type("OTHER");
    second.documents().saveAs();
    run.windows.view(second).saveChooser.accept(a);
    awaitSecond(second.documents());
    assertTrue(second.documents().activeDocument().isDirty());
    gate.back.countDown();
    run.windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !second.documents().activeDocument().isDirty();
          }
        },
        "the other window's save");
    run.windows.settle("the saves");
    assertEquals("OTHER", Files.readString(a));
  }
}
