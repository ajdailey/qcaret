package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.about.UserGuide;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.PreviewRenderer;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.view.DecodedImage;
import io.github.ajdailey.qcaret.app.view.FindListener;
import io.github.ajdailey.qcaret.app.view.FindState;
import io.github.ajdailey.qcaret.app.view.MarkdownViewMode;
import io.github.ajdailey.qcaret.app.view.OutlineEntry;
import io.github.ajdailey.qcaret.core.document.Selection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Help > User Guide in a tab: one read-only Basic tab in Preview whatever renderer is chosen, a
 * second request reusing it at another heading, no session or recovery entry, images read from the
 * jar with nothing written to the settings directory, Find and Outline in the tab, and User Guide
 * in Web Browser launching the written copy.
 */
class GuideTabTest {
  @TempDir Path temp;

  private Harness harness;
  private DocumentController documents;
  private FindState last;

  @BeforeEach
  void create() throws InterruptedException {
    harness = new Harness(temp);
    documents = harness.application.documents();
    Preferences current = harness.application.settings().current();
    harness
        .application
        .settings()
        .set(current.withOptions(current.options().withPreviewRenderer(PreviewRenderer.BROWSER)));
    final GrammarLibrary library = harness.application.grammars();
    harness.application.loadGrammars();
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return library.set() != null;
          }
        },
        "grammars read");
  }

  @AfterEach
  void close() throws InterruptedException {
    documents.dispose();
    harness.close();
  }

  private MarkdownPreview preview() {
    return (MarkdownPreview) documents.markdownPreview();
  }

  /** Runs User Guide and waits for the tab's render and every image's decode. */
  private void openGuide() throws InterruptedException {
    harness.application.execute(CommandId.USER_GUIDE);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            MarkdownPreview p = documents.activeGuide() ? preview() : null;
            if (p == null || p.shown() == null || harness.view.selected == null) {
              return false;
            }
            FakeMarkdownPane pane = (FakeMarkdownPane) harness.view.selected.markdown;
            return pane != null
                && pane.decoded.size() == p.shown().images().size()
                && harness.view.active.get() == 0;
          }
        },
        "guide tab rendered with its images");
  }

  /** Returns the zero-based line of a source line that starts with the text. */
  private int lineStarting(String text) {
    String[] lines = documents.activeDocument().text().toString().split("\n", -1);
    for (int i = 0; i < lines.length; i++) {
      if (lines[i].startsWith(text)) {
        return i;
      }
    }
    throw new AssertionError("no line " + text);
  }

  private int caretLine() {
    Selection primary = documents.activeEditor().selections().selections().primary();
    return documents.activeDocument().text().lineAt(primary.start());
  }

  @Test
  void userGuideOpensOneReadOnlyBasicTabInPreviewWithItsImagesFromTheJar() throws Exception {
    int before = documents.count();
    openGuide();
    assertEquals(before + 1, documents.count());
    assertTrue(documents.activeDocument().isReadOnly());
    assertFalse(documents.activeDocument().isDirty());
    assertNull(documents.activePath());
    assertEquals("User Guide", harness.view.selected.title);
    assertEquals(MarkdownViewMode.PREVIEW, documents.markdownMode());
    assertNull(preview().shown().html(), "Basic, though Browser is chosen");
    assertTrue(preview().shown().rendered().text().contains("Opening files"));
    FakeMarkdownPane pane = (FakeMarkdownPane) harness.view.selected.markdown;
    assertTrue(pane.decoded.size() > 10, "images: " + pane.decoded.size());
    for (DecodedImage image : pane.decoded) {
      assertNotNull(image, "every image reads from the jar");
    }
    assertFalse(Files.exists(temp.resolve("settings").resolve(UserGuide.FOLDER)));
    CommandStates states = new CommandStates(harness.application);
    assertFalse(states.enabled(CommandId.SAVE));
    assertFalse(states.enabled(CommandId.SAVE_AS));
    assertFalse(states.enabled(CommandId.READ_ONLY));
    documents.toggleReadOnly();
    assertTrue(documents.activeDocument().isReadOnly());
  }

  @Test
  void aSecondRequestSelectsTheTabAndMovesItToTheHeading() throws Exception {
    openGuide();
    int count = documents.count();
    documents.newDocument();
    assertFalse(documents.activeGuide());
    documents.showGuide("opening-files");
    final int heading = lineStarting("## Opening files");
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.activeGuide() && caretLine() == heading;
          }
        },
        "caret at the heading");
    assertEquals(count + 1, documents.count(), "no second guide tab");
    FakeMarkdownPane pane = (FakeMarkdownPane) harness.view.selected.markdown;
    assertFalse(pane.scrolls.isEmpty(), "the preview scrolled to the heading");
  }

  @Test
  void theGuideTabIsLeftOutOfTheSessionAndRecovery() throws Exception {
    openGuide();
    for (Session.Tab tab : documents.sessionTabs(true)) {
      assertFalse("User Guide".equals(tab.title()), tab.toString());
    }
    assertEquals(-1, documents.sessionActive(true));
    assertTrue(documents.dirtyBuffers().isEmpty());
  }

  @Test
  void findAndOutlineWorkInTheTab() throws Exception {
    harness
        .application
        .find()
        .addListener(
            new FindListener() {
              @Override
              public void findStateChanged(FindState state) {
                last = state;
              }

              @Override
              public void focusRequested() {
                // The fake view has no field.
              }
            });
    openGuide();
    final MarkdownOutline outline = harness.application.outline();
    outline.toggle();
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            List<OutlineEntry> entries = outline.entries();
            for (OutlineEntry entry : entries) {
              if (entry.text().equals("Opening files")) {
                return true;
              }
            }
            return false;
          }
        },
        "outline lists the guide's headings");
    harness.application.execute(CommandId.FIND);
    harness.application.find().setText("Quick Open");
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            Selection s = documents.activeEditor().selections().selections().primary();
            return last != null && !last.running() && s.end() - s.start() == "Quick Open".length();
          }
        },
        "find selects a match");
    assertEquals(MarkdownViewMode.PREVIEW, documents.markdownMode());
  }

  @Test
  void userGuideInWebBrowserLaunchesTheWrittenCopy() throws Exception {
    harness.application.execute(CommandId.USER_GUIDE_IN_BROWSER);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return harness.view.launched.size() == 1;
          }
        },
        "guide launched");
    Path copy = Path.of(harness.view.launched.get(0));
    assertEquals(
        temp.resolve("settings").resolve(UserGuide.FOLDER).resolve(UserGuide.FILE).toRealPath(),
        copy.toRealPath());
    assertTrue(Files.readString(copy).contains("QCaret User Guide"));
    assertFalse(documents.activeGuide());
  }
}
