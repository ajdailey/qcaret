package io.github.ajdailey.qcaret.app.ipc;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.io.ProcessLock;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.io.Closeable;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The primary instance's side of the single-instance handoff. {@link #claim} takes the OS lock on
 * {@code instance.lock}, which the OS releases when the process dies, so a stale {@code
 * instance.endpoint} never decides liveness: the holder deletes any endpoint file, binds an
 * ephemeral port on the loopback address and writes the new endpoint with a fresh token. Until
 * {@link #close}, {@link SafePaths#holdLock} keeps the lock file out of every open and save: a save
 * replaces the file and leaves the lock on the old one.
 *
 * <p>{@link #start} accepts on a {@code qcaret-ipc-} thread and serves each connection on its own.
 * A connection takes one of {@link #MAX_CONNECTIONS} slots once it authenticates; at most {@link
 * #MAX_UNPROVEN} more authenticate or wait for a slot. When those places are full, a new connection
 * waits for one, or takes the place of the oldest one that has not proved the token within {@link
 * ConnectionLimits#GRACE}. A failed accept is tried again after a pause ({@link AcceptRetry});
 * launches not yet accepted wait in the socket backlog of {@link #BACKLOG}. Authentication and the
 * request run within {@link #EXCHANGE_BOUND}, the wait for a slot not counted. A peer that fails
 * authentication gets no reply and no file is opened. Each path must be absolute; the {@link
 * Receiver} opens it like a command-line path. A malformed request gets {@code ERR} once the rest
 * of it is read, up to {@code END}. A request is taken only once its {@code END} is read.
 *
 * <p>Until {@link #deliverTo} names the {@link Receiver}, each authenticated request stays on its
 * open connection, so at most {@link #MAX_CONNECTIONS} requests of {@link Protocol#MAX_OPEN} files
 * are held. {@code deliverTo} releases them in arrival order and each client then gets {@code OK}.
 * A request still held at {@link #close}, or {@link #WINDOW_BOUND} after {@link #claim}, gets
 * {@code ERR}.
 *
 * <p>{@link #close} stops accepting, deletes the endpoint, then releases the lock, in that order,
 * so a new primary never loses its own endpoint file. Close it before {@link Workers#close}, which
 * waits for the accept thread.
 */
public final class InstanceServer implements AutoCloseable {
  /** Receives a handoff. */
  public interface Receiver {
    /**
     * Takes a launch; called on a {@code qcaret-ipc-} thread.
     *
     * @param request the files with absolute paths and their options, {@code -n}, the geometry and
     *     {@code --diff}
     * @return false when the instance is quitting and takes nothing
     */
    boolean deliver(StartupRequest request);
  }

  /** Most authenticated connections served at once. */
  public static final int MAX_CONNECTIONS = 4;

  /** Most connections authenticating or waiting for a slot at once. */
  public static final int MAX_UNPROVEN = 32;

  /** Connections the socket backlog keeps waiting to be accepted. */
  public static final int BACKLOG = 128;

  /**
   * Longest read of one client's authentication and request, from accept and without the wait for a
   * slot; shorter than {@link InstanceClient#EXCHANGE_BOUND}. It covers a launch or primary stalled
   * for seconds by paging.
   */
  public static final Duration EXCHANGE_BOUND = Duration.ofSeconds(20);

  /**
   * How long after {@link #claim} requests are held for {@link #deliverTo}; shorter than {@link
   * InstanceClient#EXCHANGE_BOUND}, so a client reads the {@code ERR} rather than timing out.
   */
  public static final Duration WINDOW_BOUND = Duration.ofSeconds(30);

  /** Most lines read after a refused line: the {@code OPEN} lines, {@code DIFF} and {@code END}. */
  private static final int SKIPPED_LINES = Protocol.MAX_OPEN + 2;

  private static final Logger LOG = LoggerFactory.getLogger(InstanceServer.class);

  /** The receiver before {@link #deliverTo}. */
  private static final Receiver REFUSE =
      new Receiver() {
        @Override
        public boolean deliver(StartupRequest request) {
          return false;
        }
      };

  private final Path directory;
  private final ProcessLock lock;
  private final ServerSocketChannel server;
  private final byte[] token;
  private final long windowDeadline;
  private final AtomicBoolean closed = new AtomicBoolean();
  private final ConnectionLimits limits = new ConnectionLimits();
  private final RefusalLog refusals = new RefusalLog();
  private final AcceptRetry retry = new AcceptRetry(AcceptRetry.PAUSE);
  private final CountDownLatch released = new CountDownLatch(1);
  private final Queue<Held> held = new ConcurrentLinkedQueue<Held>();
  private final ReentrantLock delivering = new ReentrantLock();
  private volatile Receiver receiver = REFUSE;

  private InstanceServer(
      Path directory,
      ProcessLock lock,
      ServerSocketChannel server,
      byte[] token,
      long windowDeadline) {
    this.directory = directory;
    this.lock = lock;
    this.server = server;
    this.token = token;
    this.windowDeadline = windowDeadline;
  }

  /**
   * Becomes the primary instance for a settings directory when no live instance is.
   *
   * @param directory the settings directory
   * @return the server, bound, its endpoint written; null when a live instance holds the lock
   * @throws IOException when the lock file, the port or the endpoint file fails
   */
  public static InstanceServer claim(Path directory) throws IOException {
    return claim(directory, WINDOW_BOUND);
  }

  /**
   * Becomes the primary instance for a settings directory when no live instance is.
   *
   * @param directory the settings directory
   * @param windowBound how long requests are held for {@link #deliverTo}
   * @return the server, bound, its endpoint written; null when a live instance holds the lock
   * @throws IOException when the lock file, the port or the endpoint file fails
   */
  static InstanceServer claim(Path directory, Duration windowBound) throws IOException {
    ProcessLock lock = ProcessLock.tryAcquire(SafePaths.child(directory, Endpoint.LOCK));
    if (lock == null) {
      return null;
    }
    InstanceServer claimed = null;
    ServerSocketChannel server = null;
    try {
      Endpoint.delete(directory);
      server = ServerSocketChannel.open();
      server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), BACKLOG);
      int port = ((InetSocketAddress) server.getLocalAddress()).getPort();
      byte[] token = Protocol.secret();
      new Endpoint(port, token).write(directory);
      long windowDeadline = System.nanoTime() + windowBound.toNanos();
      SafePaths.holdLock(
          SafePaths.child(directory, Endpoint.LOCK), UiText.INSTANCE_LOCK_REFUSED.text());
      claimed = new InstanceServer(directory, lock, server, token, windowDeadline);
      return claimed;
    } finally {
      if (claimed == null) {
        if (server != null) {
          server.close();
        }
        lock.close();
      }
    }
  }

  /**
   * Starts accepting handoffs; requests wait for {@link #deliverTo}.
   *
   * @param workers starts the {@code qcaret-ipc-} threads
   * @return false when the workers are closed
   */
  public boolean start(final Workers workers) {
    return workers.tryStart(
        Workers.Kind.IPC,
        new Runnable() {
          @Override
          public void run() {
            accept(workers, listener());
          }
        });
  }

  /**
   * Returns the source of this server's connections.
   *
   * @return the acceptor over the server socket
   */
  AcceptRetry.Acceptor listener() {
    return new AcceptRetry.Acceptor() {
      @Override
      public SocketChannel next() throws IOException {
        return server.accept();
      }
    };
  }

  /**
   * Names the receiver and releases the held requests to it. Does not block, so the UI thread may
   * call it.
   *
   * @param target takes the launches, from now on
   */
  public void deliverTo(Receiver target) {
    receiver = target;
    released.countDown();
  }

  /**
   * Counts the requests waiting for {@link #deliverTo}.
   *
   * @return the count
   */
  int heldRequests() {
    return held.size();
  }

  /**
   * Returns the connection limits.
   *
   * @return the limits
   */
  ConnectionLimits limits() {
    return limits;
  }

  /**
   * Accepts connections until {@link #close} or an interrupt, which stays set. After a failed
   * accept it pauses and tries again.
   *
   * @param workers starts a {@code qcaret-ipc-} thread per connection
   * @param acceptor the source of the connections
   */
  void accept(Workers workers, AcceptRetry.Acceptor acceptor) {
    while (true) {
      final LineChannel line;
      final ConnectionLimits.Place place;
      try {
        line = retry.next(acceptor);
        if (line == null) {
          return;
        }
        place = admit(line);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        LOG.debug("Handoff listener interrupted");
        return;
      }
      boolean started =
          workers.tryStart(
              Workers.Kind.IPC,
              new Runnable() {
                @Override
                public void run() {
                  try {
                    serve(line, place);
                  } finally {
                    if (place.displaced()) {
                      refusals.displaced(System.nanoTime());
                    }
                    place.close();
                  }
                }
              });
      if (!started) {
        place.close();
        closeQuietly(line);
      }
    }
  }

  /** Gives a connection its place; an interrupt closes the connection. */
  private ConnectionLimits.Place admit(LineChannel line) throws InterruptedException {
    ConnectionLimits.Place place = null;
    try {
      place = limits.admit(line);
      return place;
    } finally {
      if (place == null) {
        closeQuietly(line);
      }
    }
  }

  private void serve(LineChannel accepted, ConnectionLimits.Place place) {
    long start = System.nanoTime();
    long deadline = start + EXCHANGE_BOUND.toNanos();
    try (LineChannel line = accepted) {
      line.extendDeadline(deadline);
      if (!authenticate(line)) {
        refusals.refused(System.nanoTime());
        return;
      }
      if (!place.prove()) {
        return;
      }
      long proven = System.nanoTime();
      boolean served = place.takeSlot(start + WINDOW_BOUND.toNanos()) && !closed.get();
      line.extendDeadline(deadline + System.nanoTime() - proven);
      StartupRequest request = served ? readRequest(line) : null;
      if (request == null) {
        skipToEnd(line);
      }
      boolean taken = request != null && hand(request);
      line.extendDeadline(System.nanoTime() + EXCHANGE_BOUND.toNanos());
      line.writeLine(taken ? Protocol.OK : Protocol.ERR);
      if (!served) {
        LOG.info("Handoff refused: no free slot, or the instance is quitting");
      } else if (request == null) {
        LOG.warn("Handoff refused: malformed request");
      } else if (LOG.isInfoEnabled()) {
        LOG.info("Handoff of {} files {}", request.files().size(), taken ? "taken" : "refused");
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      LOG.debug("Handoff interrupted while waiting for a slot");
    } catch (IOException e) {
      LOG.debug("Handoff connection ended: {}", LogText.oneLine(e.getMessage()));
    }
  }

  /**
   * Reads and discards lines up to {@code END}, at most {@link #SKIPPED_LINES}, so the {@code ERR}
   * that follows is not lost: closing a socket with unread bytes resets the connection, and on
   * Windows the reset discards a reply the client has not read. The deadline or a {@link
   * LineChannel} bound ends the skip early.
   */
  private static void skipToEnd(LineChannel line) {
    try {
      int skipped = 0;
      while (skipped < SKIPPED_LINES && !Protocol.END.equals(line.readLine())) {
        skipped++;
      }
    } catch (IOException e) {
      LOG.debug("Refused request ended: {}", LogText.oneLine(e.getMessage()));
    }
  }

  /** A request in arrival order; {@link #taken} is guarded by {@link #delivering}. */
  private static final class Held {
    private final StartupRequest request;
    private boolean taken;

    private Held(StartupRequest request) {
      this.request = request;
    }
  }

  /**
   * Queues a request, waits for {@link #deliverTo}, then delivers everything queued, in order. An
   * interrupt ends the wait as the window's end does and stays set.
   *
   * @param request the authenticated request
   * @return true when the receiver took the launch
   */
  boolean hand(StartupRequest request) {
    Held entry = new Held(request);
    held.add(entry);
    boolean open = false;
    try {
      open = released.await(windowDeadline - System.nanoTime(), TimeUnit.NANOSECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      LOG.debug("Held handoff interrupted");
    }
    // A request already polled is in a delivery; the lock in deliverHeld waits for its outcome.
    if ((!open || closed.get()) && held.remove(entry)) {
      return false;
    }
    deliverHeld();
    return entry.taken;
  }

  private void deliverHeld() {
    delivering.lock();
    try {
      Held next = held.poll();
      while (next != null) {
        next.taken = !closed.get() && receiver.deliver(next.request);
        next = held.poll();
      }
    } finally {
      delivering.unlock();
    }
  }

  /** Runs HELLO, PROOF and AUTH; false when the peer's proof is wrong. */
  private boolean authenticate(LineChannel line) throws IOException {
    String hello = line.readLine();
    if (!hello.startsWith(Protocol.HELLO)) {
      return false;
    }
    byte[] nonceC = Protocol.decode(hello.substring(Protocol.HELLO.length()));
    if (nonceC.length != Protocol.SECRET_BYTES) {
      return false;
    }
    byte[] nonceS = Protocol.secret();
    line.writeLine(
        Protocol.PROOF
            + Protocol.encode(nonceS)
            + " "
            + Protocol.encode(Protocol.proof(token, "server", nonceC, nonceS)));
    String auth = line.readLine();
    return auth.startsWith(Protocol.AUTH)
        && Protocol.matches(
            Protocol.proof(token, "client", nonceS, nonceC),
            Protocol.decode(auth.substring(Protocol.AUTH.length())));
  }

  /**
   * Reads WINDOW, the OPEN lines, an optional DIFF and END.
   *
   * @return the request, or null when a line is malformed
   */
  private static StartupRequest readRequest(LineChannel line) throws IOException {
    String[] window = line.readLine().split(" ", -1);
    if (window.length != 6
        || !Protocol.WINDOW.equals(window[0])
        || !("0".equals(window[1]) || "1".equals(window[1]))) {
      return null;
    }
    try {
      Integer x = number(window[2]);
      Integer y = number(window[3]);
      Integer width = number(window[4]);
      Integer height = number(window[5]);
      List<FileRequest> files = new ArrayList<FileRequest>();
      Path[] diff = new Path[2];
      while (true) {
        String next = line.readLine();
        if (next.equals(Protocol.END)) {
          return StartupRequest.handoff(
              files, "1".equals(window[1]), x, y, width, height, diff[0], diff[1]);
        }
        boolean parsed;
        if (next.startsWith(Protocol.DIFF) && diff[0] == null) {
          parsed = parseDiff(next.substring(Protocol.DIFF.length()), diff);
        } else if (next.startsWith(Protocol.OPEN) && files.size() < Protocol.MAX_OPEN) {
          FileRequest file = parseOpen(next.substring(Protocol.OPEN.length()));
          parsed = file != null && files.add(file);
        } else {
          parsed = false;
        }
        if (!parsed) {
          return null;
        }
      }
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static Integer number(String text) {
    return Protocol.NONE.equals(text) ? null : Integer.valueOf(text);
  }

  /** Parses {@code <left> <right>} into {@code diff}; false when malformed or not absolute. */
  private static boolean parseDiff(String text, Path[] diff) {
    String[] parts = text.split(" ", -1);
    if (parts.length != 2) {
      return false;
    }
    diff[0] = absolutePath(parts[0]);
    diff[1] = absolutePath(parts[1]);
    return diff[0] != null && diff[1] != null;
  }

  /**
   * Parses {@code <path> <line> <column> <readOnly> <encoding> [<heading>]}.
   *
   * @return the file; null when malformed, not absolute or in an encoding the runtime lacks
   */
  static FileRequest parseOpen(String text) {
    String[] parts = text.split(" ", -1);
    if (parts.length < 5 || parts.length > 6 || !("0".equals(parts[3]) || "1".equals(parts[3]))) {
      return null;
    }
    String heading = parts.length == 6 ? decodeText(parts[5]) : null;
    if (parts.length == 6 && (heading == null || heading.isEmpty())) {
      return null;
    }
    Path path = absolutePath(parts[0]);
    boolean named = !Protocol.NONE.equals(parts[4]);
    String encoding = named ? decodeText(parts[4]) : null;
    try {
      int line = Integer.parseInt(parts[1]);
      int column = Integer.parseInt(parts[2]);
      if (path == null || line < 0 || column < 0 || (named && !supported(encoding))) {
        return null;
      }
      return new FileRequest(path, line, column, "1".equals(parts[3]), encoding, heading);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static boolean supported(String encoding) {
    try {
      return encoding != null && Charset.isSupported(encoding);
    } catch (IllegalCharsetNameException e) {
      return false;
    }
  }

  private static Path absolutePath(String encoded) {
    String name = decodeText(encoded);
    if (name == null || name.indexOf('\0') >= 0) {
      return null;
    }
    try {
      Path path = Path.of(name);
      return path.isAbsolute() ? path : null;
    } catch (InvalidPathException e) {
      return null;
    }
  }

  /** Decodes base64url UTF-8; null when malformed. */
  private static String decodeText(String encoded) {
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(Protocol.decode(encoded)))
          .toString();
    } catch (CharacterCodingException e) {
      return null;
    }
  }

  /**
   * Stops accepting, refuses the held requests, deletes the endpoint file and releases the lock; a
   * second call does nothing. Callable from any thread.
   */
  @Override
  public void close() {
    if (!closed.compareAndSet(false, true)) {
      return;
    }
    released.countDown();
    limits.stop();
    retry.stop();
    closeQuietly(server);
    try {
      Endpoint.delete(directory);
    } catch (IOException e) {
      LOG.warn("Cannot delete the handoff endpoint: {}", LogText.oneLine(e.getMessage()));
    }
    SafePaths.releaseLock(directory.resolve(Endpoint.LOCK));
    try {
      lock.close();
    } catch (IOException e) {
      LOG.debug("Cannot release the instance lock: {}", LogText.oneLine(e.getMessage()));
    }
  }

  private static void closeQuietly(Closeable channel) {
    try {
      channel.close();
    } catch (IOException e) {
      LOG.debug("Close failed: {}", LogText.oneLine(e.getMessage()));
    }
  }
}
