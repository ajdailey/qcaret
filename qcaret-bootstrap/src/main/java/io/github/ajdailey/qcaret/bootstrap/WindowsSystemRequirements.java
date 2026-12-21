package io.github.ajdailey.qcaret.bootstrap;

/** The Windows requirements: none beyond Java 21, which {@link Main} checks. */
final class WindowsSystemRequirements implements SystemRequirements {
  @Override
  public String check() {
    return null;
  }

  @Override
  public void report(String message) {}
}
