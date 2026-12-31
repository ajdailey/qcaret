package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.recovery.RecoveryTexts;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;

/**
 * One run over the saved session of a settings folder, with files on a {@link HungDrive}, and what
 * the folder holds. The test fires the patience itself ({@link #expire}).
 */
final class HungRun {
  final Windows windows;

  /** Starts over the saved session; the restore stops at the first file that hangs. */
  HungRun(Path temp, boolean snapshot, HungDrive on) {
    windows = new Windows(temp, true);
    Settings running = windows.first().settings();
    running.set(
        running
            .current()
            .withOptions(RecoveryControllerTest.options(running.current(), 30, snapshot)));
    windows.set.turns().setResolver(on);
    windows.set.turns().setPatience(OpenTurns.PATIENCE, OpenTurns.PATIENCE);
    windows.set.quitSequence().setBounds(Duration.ofMillis(100), Duration.ofSeconds(30));
    SessionStore store = store(temp);
    windows.first().startSession(store, store.load(), true);
  }

  private static SessionStore store(Path temp) {
    return new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("settings")));
  }

  static Session saved(Path temp) {
    return store(temp).load();
  }

  DocumentController documents() {
    return windows.first().documents();
  }

  void write(String text) {
    documents().newDocument();
    documents().activeEditor().type(text);
  }

  /** Runs out the patience of every file that has not answered. */
  void expire() {
    windows.ui.runLongTimers();
    windows.ui.runPending();
  }

  void awaitBlocked(final HungDrive drive, final int count) throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return drive.blocked() >= count;
          }
        },
        count + " hung files");
    windows.ui.runPending();
  }

  void awaitRestore() throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !windows.set.session().restoring();
          }
        },
        "the restore");
    windows.settle("restore");
  }

  void awaitClean() throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !documents().activeDocument().isDirty();
          }
        },
        "the save");
  }

  void awaitQuit() throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.views.get(0).disposed;
          }
        },
        "the quit");
  }

  /** Holds the recovery queue until the latch is counted down. */
  CountDownLatch holdRecovery() {
    final CountDownLatch held = new CountDownLatch(1);
    windows
        .set
        .recovery()
        .submit(
            new Runnable() {
              @Override
              public void run() {
                awaitUninterruptibly(held);
              }
            });
    return held;
  }

  static void awaitUninterruptibly(CountDownLatch latch) {
    boolean interrupted = false;
    boolean waiting = true;
    while (waiting) {
      try {
        latch.await();
        waiting = false;
      } catch (InterruptedException e) {
        interrupted = true;
      }
    }
    if (interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  static List<String> snapshots(Path temp) throws IOException {
    return texts(temp.resolve("settings").resolve(RecoveryStore.SNAPSHOT));
  }

  static List<String> recoveryTexts(Path temp) throws IOException {
    List<String> texts = new ArrayList<String>();
    try (DirectoryStream<Path> instances =
        Files.newDirectoryStream(temp.resolve("settings").resolve(RecoveryStore.DIRECTORY))) {
      for (Path instance : instances) {
        texts.addAll(texts(instance));
      }
    }
    texts.sort(null);
    return texts;
  }

  private static List<String> texts(Path directory) throws IOException {
    List<String> texts = new ArrayList<String>();
    if (Files.isDirectory(directory)) {
      try (DirectoryStream<Path> files =
          Files.newDirectoryStream(directory, "*" + RecoveryFile.SUFFIX)) {
        for (Path file : files) {
          if (Files.isRegularFile(file)) {
            texts.add(RecoveryTexts.of(RecoveryFile.load(file, LoadReservation.UNMETERED)));
          }
        }
      }
    }
    texts.sort(null);
    return texts;
  }
}
