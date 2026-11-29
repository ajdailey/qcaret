package io.github.ajdailey.qcaret.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@code session.snapshot}: on by default in per-user mode, off in portable and explicit mode. */
class SnapshotDefaultTest {
  @TempDir Path temp;

  private ConfigStore store(SettingsMode mode) {
    return new ConfigStore(new SettingsLocation(mode, temp));
  }

  private boolean loaded(SettingsMode mode) {
    return store(mode).load().options().sessionSnapshot();
  }

  private void conf(String text) throws IOException {
    Files.writeString(temp.resolve(SettingsLocation.SETTINGS_FILE), text);
  }

  @Test
  void aMissingFileDefaultsByMode() {
    assertTrue(loaded(SettingsMode.PER_USER));
    assertFalse(loaded(SettingsMode.PORTABLE));
    assertFalse(loaded(SettingsMode.EXPLICIT));
    assertTrue(store(SettingsMode.PER_USER).defaults().options().sessionSnapshot());
    assertFalse(store(SettingsMode.PORTABLE).defaults().options().sessionSnapshot());
    assertFalse(store(SettingsMode.EXPLICIT).defaults().options().sessionSnapshot());
    assertEquals(Preferences.DEFAULTS, store(SettingsMode.PORTABLE).defaults());
  }

  @Test
  void aFileWithoutTheKeyDefaultsByMode() throws IOException {
    conf("");
    assertFalse(loaded(SettingsMode.PORTABLE));
    assertFalse(loaded(SettingsMode.EXPLICIT));
    conf("ui.theme=dark\n");
    assertTrue(loaded(SettingsMode.PER_USER));
    assertFalse(loaded(SettingsMode.EXPLICIT));
  }

  @Test
  void aMalformedFileDefaultsByMode() throws IOException {
    conf("version=9\n");
    assertTrue(loaded(SettingsMode.PER_USER));
    assertFalse(loaded(SettingsMode.PORTABLE));
  }

  @Test
  void aStoredValueWinsInEveryMode() throws IOException {
    conf("session.snapshot=false\n");
    assertFalse(loaded(SettingsMode.PER_USER));
    conf("session.snapshot=true\n");
    assertTrue(loaded(SettingsMode.PORTABLE));
    assertTrue(loaded(SettingsMode.EXPLICIT));
  }

  @Test
  void theFirstPerUserSaveStoresTheDefault() throws IOException {
    ConfigStore store = store(SettingsMode.PER_USER);
    Preferences loaded = store.load();
    assertTrue(store.save(loaded, loaded.withTheme(ThemeMode.DARK)));
    assertTrue(
        Files.readString(temp.resolve(SettingsLocation.SETTINGS_FILE))
            .contains("session.snapshot=true"));
    assertTrue(loaded(SettingsMode.PORTABLE));
  }
}
