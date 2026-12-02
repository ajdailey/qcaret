package io.github.ajdailey.qcaret.app.ipc;

import com.sun.nio.file.ExtendedOpenOption;
import io.github.ajdailey.qcaret.core.util.Streams;
import io.github.ajdailey.qcaret.core.util.os.EnvPaths;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * Reads {@code instance.endpoint} only when no other account can have written it or read its token:
 * a regular file, opened without following links, owned by the current user and open to no other
 * account. On POSIX the file has no group or other permission; where there are ACLs instead
 * (Windows), {@link AclCheck} accepts its owner and ACL. A file system with neither is accepted.
 *
 * <p>Java reads no owner or ACL through an open channel, so the file is checked by path before it
 * is opened and again while it is open, after the read, and both checks must name the file read. On
 * Windows the file is opened without delete sharing, so it cannot be renamed or deleted while open.
 * On POSIX the file key and {@code ctime} must match: a rename sets {@code ctime}, so a file
 * renamed away and back while open is refused.
 */
final class EndpointCheck {
  /** A refused endpoint file: the handoff treats it as missing. */
  static final class Refused extends NoSuchFileException {
    private static final long serialVersionUID = 1L;

    Refused(Path file, String reason) {
      super(file.toString(), null, reason);
    }
  }

  /** A step run while the file is open. */
  interface Step {
    /**
     * Runs the step.
     *
     * @throws IOException when it fails
     */
    void run() throws IOException;
  }

  /** What identifies the file between the two checks; {@code changed} is null without ctime. */
  private record Seen(Object key, Object changed, long size, FileTime modified) {}

  private static final Set<PosixFilePermission> OTHERS =
      EnumSet.of(
          PosixFilePermission.GROUP_READ,
          PosixFilePermission.GROUP_WRITE,
          PosixFilePermission.GROUP_EXECUTE,
          PosixFilePermission.OTHERS_READ,
          PosixFilePermission.OTHERS_WRITE,
          PosixFilePermission.OTHERS_EXECUTE);

  private EndpointCheck() {}

  /**
   * Reads the endpoint file after checking it.
   *
   * @param file the endpoint file
   * @param user the current user's name
   * @param limit the most bytes
   * @return the content
   * @throws NoSuchFileException when there is no file; {@link Refused}, naming the failed step,
   *     when it is not trusted
   * @throws HandoffConfigurationException when the user name or {@code USERPROFILE} fails the check
   * @throws IOException when it cannot be read or is over the limit
   */
  static byte[] read(Path file, String user, int limit) throws IOException {
    return read(file, user, limit, null);
  }

  /**
   * Reads the endpoint file after checking it, as {@link #read(Path, String, int)}.
   *
   * @param file the endpoint file
   * @param user the current user's name
   * @param limit the most bytes
   * @param whileOpen runs after the read, before the second check; null for none
   * @return the content
   * @throws IOException as {@link #read(Path, String, int)}, or from {@code whileOpen}
   */
  static byte[] read(Path file, String user, int limit, Step whileOpen) throws IOException {
    Seen before = check(file, user);
    byte[] bytes;
    try (SeekableByteChannel channel = Files.newByteChannel(file, options(file))) {
      bytes = Streams.readLimited(Channels.newInputStream(channel), limit);
      if (whileOpen != null) {
        whileOpen.run();
      }
      if (!before.equals(check(file, user))) {
        refuse(file, "instance.endpoint changed while it was read");
      }
    }
    return bytes;
  }

  /** Opens without following links; where there are ACLs and no POSIX, without delete sharing. */
  private static Set<OpenOption> options(Path file) {
    Set<OpenOption> options = new HashSet<OpenOption>();
    options.add(StandardOpenOption.READ);
    options.add(LinkOption.NOFOLLOW_LINKS);
    Set<String> views = file.getFileSystem().supportedFileAttributeViews();
    if (views.contains("acl") && !views.contains("posix")) {
      options.add(ExtendedOpenOption.NOSHARE_DELETE);
    }
    return options;
  }

  /** Checks the file and returns what identifies it. */
  private static Seen check(Path file, String user) throws IOException {
    BasicFileAttributes attributes = attributes(file);
    refuse(file, refusal(file, attributes, user));
    Object changed = null;
    if (file.getFileSystem().supportedFileAttributeViews().contains("unix")) {
      try {
        changed = Files.getAttribute(file, "unix:ctime", LinkOption.NOFOLLOW_LINKS);
      } catch (NoSuchFileException e) {
        throw e;
      } catch (IOException e) {
        throw new Refused(file, "the ctime of instance.endpoint cannot be read: " + e);
      }
    }
    return new Seen(
        attributes.fileKey(), changed, attributes.size(), attributes.lastModifiedTime());
  }

  /**
   * Checks the endpoint file without reading it.
   *
   * @param file the endpoint file
   * @param user the current user's name
   * @return null when it is trusted, else the reason, naming the failed step
   * @throws NoSuchFileException when there is no file
   */
  static String refusal(Path file, String user) throws NoSuchFileException {
    try {
      return refusal(file, attributes(file), user);
    } catch (Refused e) {
      return e.getReason();
    } catch (HandoffConfigurationException e) {
      return e.getMessage();
    }
  }

  private static BasicFileAttributes attributes(Path file) throws NoSuchFileException {
    try {
      return Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    } catch (NoSuchFileException e) {
      throw e;
    } catch (IOException e) {
      throw new Refused(file, "the attributes of instance.endpoint cannot be read: " + e);
    }
  }

  private static void refuse(Path file, String reason) throws Refused {
    if (reason != null) {
      throw new Refused(file, reason);
    }
  }

  private static String refusal(Path file, BasicFileAttributes attributes, String user)
      throws HandoffConfigurationException {
    if (attributes.isSymbolicLink()) {
      return "instance.endpoint is a symbolic link";
    }
    if (!attributes.isRegularFile()) {
      return "instance.endpoint is not a regular file";
    }
    Set<String> views = file.getFileSystem().supportedFileAttributeViews();
    if (views.contains("posix")) {
      return posixRefusal(file, user);
    }
    if (!views.contains("acl")) {
      return null;
    }
    Path profile = EnvPaths.absolute(System.getenv("USERPROFILE"));
    if (profile == null) {
      throw new HandoffConfigurationException("USERPROFILE is not an absolute path");
    }
    return AclCheck.refusal(file, user, profile);
  }

  private static String posixRefusal(Path file, String user) throws HandoffConfigurationException {
    PosixFileAttributes attributes;
    try {
      attributes = Files.readAttributes(file, PosixFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    } catch (IOException e) {
      return "the owner and permissions of instance.endpoint cannot be read: " + e;
    }
    UserPrincipal me;
    try {
      me = file.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(user);
    } catch (IOException e) {
      throw new HandoffConfigurationException("the user name " + user + " does not resolve: " + e);
    }
    if (!attributes.owner().equals(me)) {
      return "instance.endpoint belongs to another account";
    }
    Set<PosixFilePermission> permissions = EnumSet.noneOf(PosixFilePermission.class);
    permissions.addAll(attributes.permissions());
    permissions.retainAll(OTHERS);
    if (!permissions.isEmpty()) {
      return "instance.endpoint has group or other permissions";
    }
    return null;
  }
}
