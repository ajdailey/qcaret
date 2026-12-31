package io.github.ajdailey.qcaret.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.core.util.os.FileConfinement;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/** The browser's data folder, which Windows empties when the user cannot write it. */
class PlatformSetupTest {
  @TempDir Path temp;

  /** Keeps the folder {@link PlatformSetup} names. */
  private static final class Placed implements FileConfinement {
    private BrowserData data;

    @Override
    public void confineHome(boolean perUser, Path settings) {
      // Not asked here.
    }

    @Override
    public boolean placeBrowserData(BrowserData given) {
      data = given;
      return true;
    }
  }

  @Test
  void aDataFolderBehindALinkIsRefused() throws Exception {
    Path settings = Files.createDirectory(temp.resolve("settings"));
    final Placed placed = new Placed();
    assertTrue(PlatformSetup.apply(placed, new SettingsLocation(SettingsMode.EXPLICIT, settings)));
    assertEquals(
        settings.resolve(PlatformSetup.CACHE).resolve(PlatformSetup.WEBVIEW2),
        placed.data.folder());
    Files.delete(settings.resolve(PlatformSetup.CACHE).resolve(PlatformSetup.WEBVIEW2));
    Files.delete(settings.resolve(PlatformSetup.CACHE));
    Path target = Files.createDirectory(temp.resolve("target"));
    try {
      Files.createSymbolicLink(settings.resolve(PlatformSetup.CACHE), target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links here");
    }
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            placed.data.folder();
          }
        });
  }
}
