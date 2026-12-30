# Single instance

The lock, endpoint and handoff protocol in `app.ipc` of
[qcaret-app](../README.md). The launcher's side (claim, successor polling,
`BESIDE`) is in the `qcaret-launcher` README.

Without `-m`, a launch hands itself to the primary instance of its settings
directory over TCP on the loopback address. A failure that no new primary
follows opens the launch's own window and logs one WARN. A `-m` process opens
no socket.

| File | Contents | Owner |
|---|---|---|
| `instance.lock` | empty; a `ProcessLock` held for the primary's life | primary |
| `instance.endpoint` | `version=1`, `port=<n>`, `token=<64 hex>`; owner-only, through `AtomicFiles.writeOwnerOnly` | primary |

## Lock and endpoint

`InstanceServer.claim` takes the lock. The lock decides liveness, never the
endpoint file: the OS releases it when the process dies, and the holder deletes
any stale endpoint, binds an ephemeral loopback port and writes a new token.
The delete goes through `AtomicFiles.deleteIfExists`, which retries on Windows
while another launch's `EndpointCheck` read holds the file open without delete
sharing.
`close` stops accepting, deletes the endpoint, then releases the lock; in any
other order a new primary can lose its own endpoint. Close it before
`Workers.close`, which waits for the accept thread.

`ProcessLock` is in [qcaret-core
files](../../qcaret-core/docs/files-and-encodings.md#process-lock). A second
claim in one JVM gets null. On a JDK without `flock`, `claim` throws and the
launch runs alone. Until `close`, `SafePaths.holdLock` makes every open and
save of `instance.lock` fail with `INSTANCE_LOCK_REFUSED`, shown as the usual
open or save failure: a save replaces the file and leaves the lock on the old
one, so the next launch becomes a second primary. A `-m` process holds no lock
and does not refuse the file.

## Protocol

`InstanceClient.handOff` runs in the launcher before the Display exists. It
waits up to 2 s (`ENDPOINT_WAIT`) for a missing or refused endpoint, runs
`Protocol.warm` (the first `SecureRandom` and HMAC use measured up to 1.6 s on
a loaded host), connects within 1 s (`CONNECT_BOUND`), then runs the exchange
on non-blocking channels against one 35 s deadline (`LineChannel`), because
the ArchUnit rules ban `java.net.Socket` and its timeouts. Lines are printable
ASCII, at most 16 KiB, 256 `OPEN` lines and 1 MiB per connection. A launch
naming more than 256 files is not handed off; it opens its own window as a
failed handoff does.

```text
C: QCARET 1 HELLO nonceC
S: QCARET 1 PROOF nonceS HMAC(token, "server" nonceC nonceS)
C: AUTH HMAC(token, "client" nonceS nonceC)
C: WINDOW 0|1 x y width height                (1 = -n; - = not given)
C: OPEN path line column readOnly encoding [heading]
                                              (repeated; 0 and - = none)
C: DIFF left right                            (at most once)
C: END
S: OK | ERR
```

- Nonces are 32 bytes from `SecureRandom`, compared with
  `MessageDigest.isEqual`.
- Paths, encoding names and headings travel as base64url of their UTF-8 bytes,
  so a file name holding a line break cannot split a line.
- The client sends the heading field only for a file with a heading, so a
  primary that reads five fields still takes every other file.
- The server proves the token first, so a client sends no file to a process
  without it; a peer that fails `AUTH` gets no reply.
- A path must be absolute and an encoding known to the runtime, else the
  request gets `ERR`. The server reads a malformed request's remaining lines
  up to `END` before it answers: a socket closed with unread bytes sends a
  reset, and on Windows the reset discards the `ERR` before the client reads
  it.
- The client reads only an endpoint file `EndpointCheck` trusts (below).
- The server takes a request only once it reads `END`. An exchange that fails
  before the client has written `END` runs once more on a new connection to
  the same endpoint, within the same deadline, with one INFO line. A wrong
  proof or the deadline ends the handoff without a retry, and so does a
  failure after `END`, since the primary may have taken the files.
- A lost `OK` after the primary acted opens the files twice: the launch cannot
  tell.
- A failed step throws `HandoffFailedException`, whose `endpointId` names the
  endpoint the handoff read (null when it read none), or
  `HandoffConfigurationException`. The launcher then waits for a successor
  primary, an `InstanceClient.endpointId` other than the failed one.
  `InstanceClient.endpointMissing` picks the wait's bound: 2 s while an
  endpoint file is present, `SUCCESSOR_WAIT` (10 s) while none is. The wait
  ends only at a poll that reads the same endpoint and file presence as the
  poll before, since a successor can replace the endpoint between the two
  reads of one poll.

## Endpoint check

`Endpoint.read` goes through `EndpointCheck`, which treats a refused
`instance.endpoint` as missing: the client waits for it as for a missing file,
the handoff fails, and the launch's WARN names the failed step. The file must
be a regular file, not a link, opened with `NOFOLLOW_LINKS`. Beyond that:

| File system | Refused when |
|---|---|
| POSIX | An owner other than the current user, or any group or other permission bit |
| ACLs without POSIX (Windows) | `AclCheck`: an owner other than the current user, or an allow entry for an untrusted account that applies to the file itself |
| Neither | Never; the owner is not checked |

Java reads no owner or ACL through an open channel, so the checks run by path
before `open` and again while the file is open, after the read, and both must
name the file read. `RegularOpen.openNoFollowHeld` opens it, so a FIFO swapped
in before `open` is refused without blocking, and on Windows the file cannot be
renamed or deleted while open. On POSIX a changed file key, `ctime`, size or
modification time refuses the file: a rename sets `ctime`, so a file renamed
away and back while open is refused.

`AclCheck` accepts deny, audit and alarm entries and inherit-only entries for
any account, since they give no right on the file. It trusts the user, and
through `AclTrust.profileAccounts` the owner of the profile directory (`USERPROFILE`) and the accounts its allow
entries give write, append, delete, delete child, write ACL or write owner:
`SYSTEM` and `Administrators` on a default profile. Windows localizes their
names, so they are not looked up by name. `user.home` is not used, since the
launcher and the tests repoint it. A user name that does not resolve, a
`USERPROFILE` that is not an absolute path, or a profile directory ACL that
cannot be read throws `HandoffConfigurationException` instead of a refusal:
every attempt fails the same way, so the client does not wait for the
endpoint and the launcher does not wait for a successor.
`AtomicFiles.writeOwnerOnly` sets the file's owner to the user, since an
elevated process creates files owned by `Administrators`.

`Launcher.handOff` checks the settings directory through
`SafePaths.settingsDirectory`; a refused one turns the handoff off with a WARN
(`ALONE`). A portable or `--settings` folder accepted although another account
can write it (`SafePaths.acceptUntrusted`), such as a portable installation
under `C:\` that inherits `Authenticated Users: Modify`, passes. That account
can delete or rename the endpoint but cannot create a file the user owns.
Deleting the endpoint, or holding `instance.lock`, makes a launch open its own
window: `BESIDE` while a primary holds the lock, as after a refused endpoint,
and `ALONE` when the claim fails.
A launch that takes the lock replaces a refused endpoint.

## Queued launches

Simultaneous launches queue. `ConnectionLimits` counts the connections:

| Connection | Limit | When full |
|---|---|---|
| Authenticated, in a slot | `MAX_CONNECTIONS` (4) | The next one waits for a slot in arrival order, up to `WINDOW_BOUND` (30 s) from its accept, then gets `ERR` |
| Authenticating, or waiting for a slot | `MAX_UNPROVEN` (32) | A new connection waits for a place, or takes the place of the oldest one that has not proved the token within 2 s (`ConnectionLimits.GRACE`) of its admission, which is closed |
| Not accepted | `BACKLOG` (128) | A connect fails and the launch opens its own window |

- A connection that does not prove the token never takes a slot.
- A connection reads authentication and the request within 20 s
  (`InstanceServer.EXCHANGE_BOUND`), the wait for a slot not counted, long
  enough for a launch or primary stalled by paging.
- `RefusalLog` writes at most one WARN a minute for failed proofs and closed
  connections, with the count of each since the last one; the rest are DEBUG.
- `ConnectionLimits.admit` does not wait for the closed connection's thread:
  `LineChannel.abort` fails that thread's wait, and the thread closes the
  socket.
- After a failed accept, `AcceptRetry` pauses 250 ms and accepts again. `close`
  or an interrupt ends the pause. It logs at most one WARN a minute, with the
  count.
- `start` runs before the first window and `deliverTo` names the `Receiver`
  after it, so until then each request in a slot stays on its connection, at
  most 4 requests of 256 files.
- `deliverTo` does not block; the first released thread delivers the queue in
  arrival order under a lock the UI thread never takes.
- An interrupt of the accept thread ends it, during a held wait answers that
  request `ERR`, and during the wait for a slot closes the connection. Each
  leaves the interrupt flag set.

| Event | Held request | Client |
|---|---|---|
| `deliverTo` | Delivered in arrival order | `OK` once the `Receiver` took it |
| `close` | Refused | `ERR` |
| `WINDOW_BOUND` (30 s from `claim`) with no `deliverTo` | Refused; a later `deliverTo` takes later handoffs | `ERR` |
| Primary process dies | Lost with the connection | Connection error |
| Primary accepts and never answers | None | Time-out at `InstanceClient.EXCHANGE_BOUND` (35 s) |

`InstanceClient.EXCHANGE_BOUND` must exceed `WINDOW_BOUND` and
`InstanceServer.EXCHANGE_BOUND`, so a client reads the `ERR` instead of timing
out. `OK` means the running instance holds the launch: a request `WindowSet`
keeps during a restore has its `OK` already.
