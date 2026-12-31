package io.github.ajdailey.qcaret.core.util.os;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Each system's {@link DialogMemory}. */
class DialogMemoryTest {
  @Test
  void onlyMacHasAFolderToForget() throws IOException {
    assertSame(MacDialogMemory.INSTANCE, OsTraits.of("Mac OS X").dialogMemory());
    for (String system : List.of("Windows 11", "Linux")) {
      DialogMemory memory = OsTraits.of(system).dialogMemory();
      assertSame(NoDialogMemory.INSTANCE, memory);
      memory.forget();
      assertNull(memory.remembered());
    }
  }
}
