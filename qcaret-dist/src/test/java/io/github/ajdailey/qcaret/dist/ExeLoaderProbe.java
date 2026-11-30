package io.github.ajdailey.qcaret.dist;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;

/**
 * Run by {@link SmokeTest}: starts the jar named by {@code QCARET_PROBE_JAR} as {@code qcaret.exe}
 * does, through a {@link URLClassLoader} over {@code new File(path).toURI().toURL()} whose parent
 * is the platform class loader, set as the context class loader. The arguments go to the
 * bootstrap's {@code main}.
 */
public final class ExeLoaderProbe {
  private ExeLoaderProbe() {}

  public static void main(String[] args) throws Exception {
    URL jar = new File(System.getenv("QCARET_PROBE_JAR")).toURI().toURL();
    URLClassLoader loader =
        new URLClassLoader(new URL[] {jar}, ClassLoader.getPlatformClassLoader());
    Thread.currentThread().setContextClassLoader(loader);
    Class<?> main = Class.forName("io.github.ajdailey.qcaret.bootstrap.Main", true, loader);
    main.getMethod("main", String[].class).invoke(null, (Object) args);
  }
}
