package io.github.ajdailey.qcaret.app.ipc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.testkit.Poll;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The handoff server's bounds on one peer: line length, printable ASCII, request bytes, {@code
 * OPEN} lines, unproven connections and slots. A line or byte bound ends the connection with no
 * reply, which tells it from the {@code ERR} of a malformed request. Each case then hands off one
 * more launch.
 */
class HandoffLimitsTest {
  /** A peer's socket bound; outlasts the server's, so a dropped peer reads the close. */
  private static final Duration BOUND = InstanceServer.EXCHANGE_BOUND.plusSeconds(30);

  /** A stall past the 5 s exchange bound that dropped a paged-out launch. */
  private static final Duration STALL = Duration.ofSeconds(6);

  @TempDir Path temp;

  private final List<Throwable> failures = new CopyOnWriteArrayList<Throwable>();
  private final List<StartupRequest> received = new CopyOnWriteArrayList<StartupRequest>();
  private Workers workers;
  private InstanceServer server;

  @BeforeEach
  void setUp() throws IOException {
    workers =
        new Workers(
            2,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failures.add(error);
              }
            });
    server = InstanceServer.claim(temp);
    assertNotNull(server);
    assertTrue(server.start(workers));
    server.deliverTo(
        new InstanceServer.Receiver() {
          @Override
          public boolean deliver(StartupRequest request) {
            received.add(request);
            return true;
          }
        });
  }

  @AfterEach
  void tearDown() {
    server.close();
    assertTrue(workers.close(Workers.CLOSE_BOUND));
    assertTrue(failures.isEmpty(), failures.toString());
  }

  /** A raw loopback peer that writes any bytes and reads the server's lines. */
  private final class Peer implements AutoCloseable {
    private final Socket socket = new Socket();
    private final Endpoint endpoint;
    private final InputStream in;

    Peer() throws IOException {
      endpoint = Endpoint.read(temp);
      socket.connect(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), endpoint.port()),
          (int) BOUND.toMillis());
      socket.setSoTimeout((int) BOUND.toMillis());
      in = socket.getInputStream();
    }

    /** Sends HELLO and AUTH with the endpoint's token. */
    Peer authenticate() throws IOException {
      byte[] nonceC = Protocol.secret();
      send(Protocol.HELLO + Protocol.encode(nonceC));
      String proof = readLine();
      assertNotNull(proof);
      byte[] nonceS = Protocol.decode(proof.substring(Protocol.PROOF.length()).split(" ")[0]);
      send(
          Protocol.AUTH
              + Protocol.encode(Protocol.proof(endpoint.token(), "client", nonceS, nonceC)));
      return this;
    }

    void send(String line) throws IOException {
      send((line + "\n").getBytes(StandardCharsets.ISO_8859_1));
    }

    /** Writes bytes; a write failing because the server closed is ignored. */
    void send(byte[] bytes) throws IOException {
      try {
        socket.getOutputStream().write(bytes);
      } catch (SocketTimeoutException e) {
        throw e;
      } catch (IOException e) {
        // The server closed the connection; readLine reports it.
      }
    }

    /**
     * Reads one line.
     *
     * @return the line; null when the server closed or reset the connection
     * @throws SocketTimeoutException when the server neither replied nor closed within the bound
     */
    String readLine() throws IOException {
      ByteArrayOutputStream line = new ByteArrayOutputStream();
      try {
        int b = in.read();
        while (b != '\n') {
          if (b < 0) {
            return null;
          }
          line.write(b);
          b = in.read();
        }
      } catch (SocketTimeoutException e) {
        throw e;
      } catch (IOException e) {
        return null;
      }
      return line.toString(StandardCharsets.ISO_8859_1);
    }

    /**
     * Reads the end of the stream. A server that closes with unread request bytes resets the
     * connection, and Windows then discards a reply the peer has not read.
     */
    void assertClosedWithoutReset() throws IOException {
      try {
        assertEquals(-1, in.read());
      } catch (SocketException e) {
        throw new AssertionError("Reset after the reply", e);
      }
    }

    @Override
    public void close() throws IOException {
      socket.close();
    }
  }

  /** A WINDOW line that names nothing. */
  private static String window() {
    return Protocol.WINDOW + " 0 - - - -";
  }

  /** An OPEN line for {@code name}, padded to {@code length} by the line field; 0 pads nothing. */
  private String open(String name, int length) {
    String path =
        Protocol.encode(
            temp.resolve(name).toAbsolutePath().toString().getBytes(StandardCharsets.UTF_8));
    String head = Protocol.OPEN + path + " ";
    String tail = " 0 0 -";
    int digits = Math.max(1, length - head.length() - tail.length());
    String line = head + "0".repeat(digits) + tail;
    assertTrue(length == 0 || line.length() == length, line.length() + " for " + length);
    return line;
  }

  private String open(String name) {
    return open(name, 0);
  }

  /** The server closes without a reply and takes nothing; the next launch is taken. */
  private void assertDroppedThenServed(Peer peer) throws IOException {
    assertNull(peer.readLine());
    assertTrue(received.isEmpty(), received.toString());
    assertServesTheNextLaunch();
  }

  private void assertServesTheNextLaunch() throws IOException {
    assertServesTheNextLaunch(InstanceClient.EXCHANGE_BOUND);
  }

  private void assertServesTheNextLaunch(Duration bound) throws IOException {
    StartupRequest next =
        StartupRequest.handoff(
            List.of(new FileRequest(temp.resolve("next.txt").toAbsolutePath())),
            false,
            null,
            null,
            null,
            null,
            null,
            null);
    InstanceClient.handOff(temp, next, bound);
    assertEquals(List.of(next), received);
  }

  @Test
  void aLineAtMaxLineIsTakenAndOneByteMoreIsDropped() throws Exception {
    try (Peer peer = new Peer().authenticate()) {
      peer.send(window());
      peer.send(open("long.txt", Protocol.MAX_LINE));
      peer.send(Protocol.END);
      assertEquals(Protocol.OK, peer.readLine());
    }
    assertEquals(1, received.size());
    received.clear();
    try (Peer peer = new Peer().authenticate()) {
      peer.send(window());
      peer.send(open("long.txt", Protocol.MAX_LINE + 1));
      peer.send(Protocol.END);
      assertDroppedThenServed(peer);
    }
  }

  @Test
  void aByteOutsidePrintableAsciiIsDropped() throws Exception {
    try (Peer peer = new Peer().authenticate()) {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      bytes.writeBytes(Protocol.WINDOW.getBytes(StandardCharsets.US_ASCII));
      bytes.writeBytes(new byte[] {' ', '0', ' ', (byte) 0xd9, (byte) 0xa1, ' ', '-', ' ', '-'});
      bytes.writeBytes(" -\n".getBytes(StandardCharsets.US_ASCII));
      peer.send(bytes.toByteArray());
      peer.send(Protocol.END);
      assertDroppedThenServed(peer);
    }
  }

  @Test
  void aRequestOverMaxRequestIsDropped() throws Exception {
    int lines = Protocol.MAX_OPEN;
    assertTrue((long) lines * Protocol.MAX_LINE > Protocol.MAX_REQUEST);
    try (Peer peer = new Peer().authenticate()) {
      peer.send(window());
      for (int i = 0; i < lines; i++) {
        peer.send(open("f" + i + ".txt", Protocol.MAX_LINE));
      }
      peer.send(Protocol.END);
      assertDroppedThenServed(peer);
    }
  }

  @Test
  void maxOpenLinesAreTakenAndOneMoreIsRefused() throws Exception {
    try (Peer peer = new Peer().authenticate()) {
      peer.send(window());
      for (int i = 0; i < Protocol.MAX_OPEN; i++) {
        peer.send(open("f" + i + ".txt"));
      }
      peer.send(Protocol.END);
      assertEquals(Protocol.OK, peer.readLine());
    }
    assertEquals(Protocol.MAX_OPEN, received.get(0).files().size());
    received.clear();
    try (Peer peer = new Peer().authenticate()) {
      peer.send(window());
      for (int i = 0; i <= Protocol.MAX_OPEN; i++) {
        peer.send(open("f" + i + ".txt"));
      }
      peer.send(Protocol.END);
      assertEquals(Protocol.ERR, peer.readLine());
      peer.assertClosedWithoutReset();
    }
    assertTrue(received.isEmpty(), received.toString());
    assertServesTheNextLaunch();
  }

  /** A launch stalled after PROOF past 5 s and within the exchange bound is still taken. */
  @Test
  void aPeerStalledAfterProofWithinTheExchangeBoundIsTaken() throws Exception {
    assertTrue(STALL.compareTo(InstanceServer.EXCHANGE_BOUND) < 0);
    CountDownLatch neverReleased = new CountDownLatch(1);
    try (Peer peer = new Peer()) {
      byte[] nonceC = Protocol.secret();
      peer.send(Protocol.HELLO + Protocol.encode(nonceC));
      String proof = peer.readLine();
      assertNotNull(proof);
      assertFalse(neverReleased.await(STALL.toMillis(), TimeUnit.MILLISECONDS));
      byte[] nonceS = Protocol.decode(proof.substring(Protocol.PROOF.length()).split(" ")[0]);
      peer.send(
          Protocol.AUTH
              + Protocol.encode(Protocol.proof(peer.endpoint.token(), "client", nonceS, nonceC)));
      peer.send(window());
      peer.send(open("stalled.txt"));
      peer.send(Protocol.END);
      assertEquals(Protocol.OK, peer.readLine());
    }
    assertEquals(1, received.size());
  }

  /** A well-formed request whose connection ends before END is not taken. */
  @Test
  void aRequestWithoutEndIsNotTaken() throws Exception {
    try (Peer peer = new Peer().authenticate()) {
      peer.send(window());
      peer.send(open("unended.txt"));
      peer.socket.shutdownOutput();
      assertNull(peer.readLine());
    }
    assertTrue(received.isEmpty(), received.toString());
    assertServesTheNextLaunch();
  }

  /** A malformed WINDOW line is refused after the rest of the request is read. */
  @Test
  void aMalformedLineIsRefusedAfterTheRestOfTheRequest() throws Exception {
    try (Peer peer = new Peer().authenticate()) {
      peer.send(Protocol.WINDOW + " 2 - - - -");
      for (int i = 0; i < Protocol.MAX_OPEN; i++) {
        peer.send(open("f" + i + ".txt"));
      }
      peer.send(Protocol.END);
      assertEquals(Protocol.ERR, peer.readLine());
      peer.assertClosedWithoutReset();
    }
    assertTrue(received.isEmpty(), received.toString());
    assertServesTheNextLaunch();
  }

  /** A peer that sends a malformed line and never END gets ERR at the exchange bound. */
  @Test
  void aMalformedRequestWithoutEndIsRefusedAtTheExchangeBound() throws Exception {
    try (Peer peer = new Peer().authenticate()) {
      peer.send(Protocol.WINDOW);
      assertEquals(Protocol.ERR, peer.readLine());
    }
    assertTrue(received.isEmpty(), received.toString());
    assertServesTheNextLaunch();
  }

  /**
   * Peers that send nothing, or stop after PROOF, take no slot: a launch beside {@link
   * InstanceServer#MAX_UNPROVEN} less one of them is taken, and each peer is still served after it.
   */
  @Test
  void aLaunchBesideSilentPeersIsTaken() throws Exception {
    List<Peer> peers = new ArrayList<Peer>();
    try {
      for (int i = 0; i < InstanceServer.MAX_UNPROVEN - 1; i++) {
        peers.add(new Peer());
      }
      Peer afterProof = peers.get(0);
      byte[] nonceC = Protocol.secret();
      afterProof.send(Protocol.HELLO + Protocol.encode(nonceC));
      assertTrue(afterProof.readLine().startsWith(Protocol.PROOF));
      assertServesTheNextLaunch();
      received.clear();
      Peer silent = peers.get(1).authenticate();
      silent.send(window());
      silent.send(open("silent.txt"));
      silent.send(Protocol.END);
      assertEquals(Protocol.OK, silent.readLine());
      assertEquals(1, received.size());
    } finally {
      closeAll(peers);
    }
  }

  /**
   * With every unproven place taken, a launch takes the oldest unproven peer's place and is taken
   * before {@link InstanceServer#EXCHANGE_BOUND} drops any peer. Another peer is still served, and
   * the bound drops the rest.
   */
  @Test
  void aLaunchTakesThePlaceOfTheOldestUnprovenPeer() throws Exception {
    List<Peer> peers = new ArrayList<Peer>();
    try {
      for (int i = 0; i < InstanceServer.MAX_UNPROVEN; i++) {
        peers.add(new Peer());
      }
      assertServesTheNextLaunch(InstanceServer.EXCHANGE_BOUND.minusSeconds(5));
      assertNull(peers.get(0).readLine());
      received.clear();
      Peer kept = peers.get(1).authenticate();
      kept.send(window());
      kept.send(open("kept.txt"));
      kept.send(Protocol.END);
      assertEquals(Protocol.OK, kept.readLine());
      assertEquals(1, received.size());
      received.clear();
      for (Peer peer : peers.subList(2, peers.size())) {
        assertNull(peer.readLine());
      }
      assertTrue(received.isEmpty(), received.toString());
      assertServesTheNextLaunch();
    } finally {
      closeAll(peers);
    }
  }

  /** The oldest connection has proved the token and waits for a slot: it keeps its place. */
  @Test
  void anAuthenticatedPeerWaitingForASlotKeepsItsPlace() throws Exception {
    List<Peer> peers = new ArrayList<Peer>();
    try {
      for (int i = 0; i < InstanceServer.MAX_CONNECTIONS; i++) {
        peers.add(new Peer().authenticate());
      }
      awaitFreeSlots(0);
      Peer waiting = new Peer().authenticate();
      peers.add(waiting);
      awaitWaiting(1);
      List<Peer> silent = new ArrayList<Peer>();
      for (int i = 0; i < InstanceServer.MAX_UNPROVEN; i++) {
        Peer peer = new Peer();
        peers.add(peer);
        silent.add(peer);
      }
      assertNull(silent.get(0).readLine());
      peers.get(0).close();
      waiting.send(window());
      waiting.send(open("waiting.txt"));
      waiting.send(Protocol.END);
      assertEquals(Protocol.OK, waiting.readLine());
      assertEquals(1, received.size());
    } finally {
      closeAll(peers);
    }
  }

  /** Authenticated peers hold every slot; one more waits for a slot and is taken when one ends. */
  @Test
  void anAuthenticatedPeerWaitsForASlot() throws Exception {
    List<Peer> peers = new ArrayList<Peer>();
    try {
      for (int i = 0; i < InstanceServer.MAX_CONNECTIONS; i++) {
        peers.add(new Peer().authenticate());
      }
      awaitFreeSlots(0);
      Peer waiting = new Peer().authenticate();
      peers.add(waiting);
      waiting.send(window());
      waiting.send(open("waiting.txt"));
      waiting.send(Protocol.END);
      awaitWaiting(1);
      assertTrue(received.isEmpty(), received.toString());
      peers.get(0).close();
      assertEquals(Protocol.OK, waiting.readLine());
      assertEquals(1, received.size());
    } finally {
      closeAll(peers);
    }
  }

  private void awaitFreeSlots(final int count) throws InterruptedException {
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return server.limits().freeSlots() == count;
              }
            },
            BOUND));
  }

  private void awaitWaiting(final int count) throws InterruptedException {
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return server.limits().waitingForSlot() == count;
              }
            },
            BOUND));
  }

  private static void closeAll(List<Peer> peers) throws IOException {
    for (Peer peer : peers) {
      peer.close();
    }
  }
}
