package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.view.PreferencesInput;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Preferences, Files, Quit without asking: the effective value and Defaults in each mode. */
class SnapshotDefaultFormTest {
  @TempDir Path temp;

  private static PreferencesInput open(final Harness harness) throws InterruptedException {
    harness.view.preferences = null;
    harness.application.execute(CommandId.PREFERENCES);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return harness.view.preferences != null;
          }
        },
        "dialog");
    return harness.view.preferences;
  }

  @Test
  void perUserShowsItOn() throws Exception {
    Harness harness = new Harness(temp, SettingsMode.PER_USER);
    try {
      PreferencesInput input = open(harness);
      assertTrue(input.form().sessionSnapshot());
      assertTrue(input.defaults().sessionSnapshot());
      assertTrue(harness.application.preferences().options().sessionSnapshot());
    } finally {
      harness.close();
    }
  }

  @Test
  void portableAndExplicitShowItOff() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    Files.writeString(temp.resolve("settings").resolve("qcaret.conf"), "");
    for (SettingsMode mode : new SettingsMode[] {SettingsMode.PORTABLE, SettingsMode.EXPLICIT}) {
      Harness harness = new Harness(temp, mode);
      try {
        PreferencesInput input = open(harness);
        assertFalse(input.form().sessionSnapshot(), mode.name());
        assertFalse(input.defaults().sessionSnapshot(), mode.name());
      } finally {
        harness.close();
      }
    }
  }

  @Test
  void aStoredValueShowsOverThePerUserDefault() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    Files.writeString(temp.resolve("settings").resolve("qcaret.conf"), "session.snapshot=false\n");
    Harness harness = new Harness(temp, SettingsMode.PER_USER);
    try {
      PreferencesInput input = open(harness);
      assertFalse(input.form().sessionSnapshot());
      assertTrue(input.defaults().sessionSnapshot());
      assertFalse(harness.application.preferences().options().sessionSnapshot());
    } finally {
      harness.close();
    }
  }
}
