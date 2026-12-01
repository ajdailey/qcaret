# Continuous integration

`.github/workflows/ci.yml` runs on every push to `main`, every pull request,
every pushed `v*` tag and on demand, with Temurin 21.0.13.1+2 (21.0.12.1+1 on
windows-aarch64). Actions are pinned by commit SHA, and every checkout sets
`persist-credentials: false`. Linux jobs install Xvfb, GTK 3 and the X11
utilities from the Ubuntu archive when the runner image lacks them.

```text
test x6 ------------+----------------------> coverage-badge   push to main; needs test, test-gtk4
                    |
package -> bundle x6 +--> release             v* tag; needs test, test-gtk4, bundle
                    |     |
                    |     +--> winget x2      every run; needs bundle, and release on a v* tag
                    |
test-gtk4 ----------+--> continuous           push to main; needs test, test-gtk4, bundle
test-ibus                                     no job needs it
```

| Job | Runners | Does |
|---|---|---|
| `test` | `ubuntu-24.04`, `ubuntu-24.04-arm`, `windows-2025`, `windows-11-arm`, `macos-15-intel`, `macos-15` | `./mvnw -B verify` on each target natively, SWT tests included (Linux under `xvfb-run`); Linux installs `libwebkit2gtk-4.1-0` for the Browser preview tests; `linux-x86_64` adds `-Pcoverage` and uploads the report as `coverage-report` |
| `test-gtk4` | `ubuntu-24.04` | `verify` of `qcaret-ui-swt`, `qcaret-launcher`, `qcaret-dist` (the distribution tests) and the modules they need, with `SWT_GTK4=1`; gating, with a test that hits a known SWT GTK 4 defect skipped there and the issue named |
| `test-ibus` | `ubuntu-24.04` | `IBusCompositionTest` with `-Dqcaret.ibus.required=true`: a real IBus engine through GTK 3 ([qcaret-ui-swt testing](../qcaret-ui-swt/TESTING.md#ibus-test)); `continue-on-error`, outside `release` |
| `coverage-badge` | `ubuntu-24.04` | Pushes to `main` only, after every `test` and `test-gtk4` job passes: `publish-badge.sh` commits `coverage.svg`, the line coverage of `coverage-report` rounded down to one decimal, as the only file on the `badges` branch; it skips a commit older than the one the branch measured unless it is the `main` head |
| `package` | `ubuntu-24.04` | Builds unsigned with `-Pall-targets,sbom -Drevision=<version>` and uploads the `SHA256SUMS` of its 15 files (seven archives, two disk images, two setups, four packages) as `qcaret-unsigned-sha256`; a push to `main` or a `v*` tag then rebuilds signed ([Signing](#signing)). Uploads the 15 files and the SBOM as `qcaret-archives`. Both artifacts are kept 90 days for a tag, 14 otherwise |
| `bundle` | the six `test` runners | Runs the target's bundle, the universal zip, and its setups, disk image or packages: each launch must open the main window with no `Unhandled failure` or `UI task failed` and take a handoff. Also checks signatures, notarization and install, upgrade and uninstall ([qcaret-dist](../qcaret-dist/README.md#ci-bundle-check)), and the container scripts (below) |
| `release` | `ubuntu-24.04` | `v*` tags only, after every `test`, `test-gtk4` and `bundle` job passes: fails unless the tag is `v` plus `<revision>` without `-SNAPSHOT`, optionally followed by `-rc<N>`; runs `check-reproducible.sh`, checks the rebuild against `qcaret-unsigned-sha256`, writes `SHA256SUMS` over the 15 signed files and creates a draft GitHub Release ([Releases](#releases)) |
| `winget` | `windows-2025`, `windows-11-arm` | Calls `winget.yml` with the run's `qcaret-archives`: writes the WinGet manifests, runs `winget validate`, and, when the run signed the setups (push to `main` or a `v*` tag), installs, starts and uninstalls from them in both scopes ([WinGet](#winget)) |
| `continuous` | `ubuntu-24.04` | Pushes to `main` only, after the same jobs as `release`: `publish-continuous.sh` replaces the `continuous` pre-release with the `package` job's files, the SBOM and `SHA256SUMS`, and moves the `continuous` tag to the commit |
| `analyze` (`codeql.yml`) | `ubuntu-24.04`, one job per language | CodeQL code scanning of `java-kotlin` and `actions` ([Code scanning](#code-scanning)) |

The `bundle` job runs `check-container-args.ps1` on the Windows runners and
`linux-x86_64`: under `QCARET_CONTAINER_DRYRUN=1`,
`container.bat` or `container.sh` must print the `docker compose run` line with
commas, `=`, quoted spaces, `%`, `!` and `^` unchanged, and an `--out`
directory with a space. On Windows, `container.bat` must pause before exit
only when double-clicked.

The `package` and `release` jobs cache the JDK archives, llvm-mingw,
`rcodesign`, `nfpm` and NSIS under `~/.cache/qcaret-build`, keyed on
`qcaret-dist/src/build/dist.xml`. `test linux-x86_64` and `test-gtk4`, which
build the linux-x86_64 bundle, only restore it, taking the newest entry on a
key miss.

The Maven cache (`~/.m2/repository` and `~/.m2/wrapper`) has one entry per OS
and architecture, keyed on every `pom.xml` and `maven-wrapper.properties`; a
key miss restores the newest entry for the OS and architecture. Only the `test`
jobs save it, and `test linux-x86_64` also resolves the CycloneDX plugin for
`package`. Every other job only restores it: a job that skips `verify` or
builds part of the reactor would save a cache lacking plugins, and every later
job would fetch them from Maven Central.

## Signing

A push to `main` or a `v*` tag signs every Windows executable with
Authenticode through Azure Artifact Signing, and each `QCaret.app` and disk
image with an Apple Developer ID certificate ([macOS signing](#macos-signing));
pull requests, other branches and manual runs stay unsigned, with the macOS
bundles ad-hoc signed. The `package` job's `environment` expression names
`signing` only on those refs and no environment on any other run, so no other
run can obtain the Azure token or the Apple secrets.

`.github/scripts/sign.sh login` fetches jsign 7.6 and logs in; `sign.sh
<file>` signs a file in place. The jar is cached in `~/.cache/jsign` under the
key `sign.sh cache-key` prints, and on a miss is downloaded from Maven Central,
or from jsign's GitHub release when Central fails (HTTP 429). Both sources
serve the same bytes; `sign.sh` checks the pinned SHA-256 on every use, cache
hit included.

`-Dqcaret.sign=<command>` turns signing on in `qcaret-dist/src/build/dist.xml`:

```text
package job on main or v*
 1. unsigned build ------------------------> qcaret-unsigned-sha256
 2. sign.sh login
 3. macsign.sh setup
 4. clean build with -Dqcaret.sign=sign.sh -Dqcaret.macsign=macsign.sh
      each Windows target: llvm-mingw -> PeTimestamp -> sign qcaret.exe
      Windows portable zips                     take the signed qcaret.exe
      makensis, each Windows target:
        !uninstfinalize -> sign the uninstaller  stored in the setup
        !finalize       -> sign <target>-setup.exe
      each macOS target:
        ad-hoc sign -> macsign.sh QCaret.app     sign, notarize, staple
        macOS zip, DmgImage                      take the stapled QCaret.app
        macsign.sh <target>.dmg                  sign, notarize, staple
 5. remove the Apple signing files (always)
 6. files other than the Windows and macOS archives match step 1
 7. dist/ ---------------------------------> qcaret-archives
```

`qcaret.cmd` cannot carry an Authenticode signature. The runtime's `java.exe`,
`javaw.exe` and DLLs keep Temurin's signatures (Eclipse Foundation, and
Microsoft on the Visual C++ runtime DLLs): jlink copies them byte for byte
from the jmods, and QCaret does not sign them again. `check-signatures.ps1`
lists their signature status in the `bundle` job log.

Every signature carries an RFC 3161 timestamp from
`http://timestamp.acs.microsoft.com`, which keeps a signature valid after its
short-lived Artifact Signing certificate expires.

The login uses no stored secret:

```text
package job (environment signing, id-token: write)
  |  ACTIONS_ID_TOKEN_REQUEST_URL, audience api://AzureADTokenExchange
  v
GitHub OIDC token, sub repo:ajdailey@31244497/qcaret@1445794108:environment:signing
  |  client_credentials grant, the OIDC token as client_assertion
  v
Entra ID (AZURE_TENANT_ID): app ci-signing, federated credential qcaret-signing
  |  access token, scope https://codesigning.azure.net/.default
  v
jsign --storetype TRUSTEDSIGNING -> SIGNING_ENDPOINT
  |  account SIGNING_ACCOUNT, certificate profile SIGNING_PROFILE
  v
signed file, timestamped by timestamp.acs.microsoft.com
```

`.github/workflows/sign-check.yml`, run by hand from `main`, signs `qcaret.exe`
from the `continuous` Windows x86_64 zip with `sign.sh` and checks the
signature on a Windows runner; it publishes nothing.

### macOS signing

`.github/scripts/macsign.sh` signs with the Developer ID certificate (team
66629G7K4U).
`macsign.sh setup` writes the certificate, its password and the App Store
Connect API key from the `signing` environment's secrets into
`$RUNNER_TEMP/macsign`, which an `always()` step deletes. `macsign.sh <path>`
runs `rcodesign sign --for-notarization` (hardened runtime, Apple timestamp,
and on a `QCaret.app` the bundle's entitlements), then `rcodesign notary-submit
--staple`, which submits the file to Apple's notary service, waits for the
verdict and staples the ticket; a rejection fails the build. Each macOS target
submits its `QCaret.app`, then its disk image.

| Secret | Holds |
|---|---|
| `MACOS_SIGNING_P12` | The certificate and its key as a `.p12`, base64 |
| `MACOS_SIGNING_P12_PASSWORD` | The `.p12` password |
| `MACOS_NOTARY_KEY` | The App Store Connect API key, the `.p8` PEM text |
| `MACOS_NOTARY_KEY_ID` | The API key's ID |
| `MACOS_NOTARY_ISSUER_ID` | The API key's issuer ID |

The certificate is valid to 2027-12-29. Renew it and the Apple Developer
Program membership before expiry, then replace `MACOS_SIGNING_P12` and
`MACOS_SIGNING_P12_PASSWORD`; signatures and tickets already issued stay valid.
The API key does not expire; replace the `MACOS_NOTARY_*` secrets if it is
revoked.

### Rebuild and compare

Signing changes only the Windows and macOS files, so a local or container
`package` with the same `-Drevision` must match the run's
`qcaret-unsigned-sha256`:

```sh
./mvnw -B clean package -Pall-targets -DskipTests "-Drevision=<revision>+<short commit>"
gh run download <run-id> -n qcaret-unsigned-sha256 -D unsigned
(cd dist && sha256sum -c ../unsigned/SHA256SUMS)
```

In the container, prefix the build with `scripts/container.sh`
([building.md](building.md#container-build)). The `release` job runs the same
comparison on its reproducibility rebuild.

### Signing setup

| Piece | Value | Recreate |
|---|---|---|
| Artifact Signing account | `ajdailey-signing`, endpoint `https://eus.codesigning.azure.net/` | Azure portal, Artifact Signing accounts; the endpoint follows the account's region |
| Certificate profile | `public-trust`, Public Trust, subject the validated identity's name, which `check-signatures.ps1` matches | A new Public Trust profile in the account; it needs a validated identity |
| Entra app | `ci-signing`, single tenant | Entra ID, App registrations, New registration; no secret or certificate |
| Federated credential | `qcaret-signing`: issuer `https://token.actions.githubusercontent.com`, subject `repo:ajdailey@31244497/qcaret@1445794108:environment:signing`, audience `api://AzureADTokenExchange` | On the app, Certificates & secrets, Federated credentials, scenario GitHub Actions, entity type Environment `signing`, with the subject in the form below. QLogg has its own, `qlogg-signing` |
| Role | Artifact Signing Certificate Profile Signer, for `ci-signing`, on the account | The account's Access control (IAM), Add role assignment |
| GitHub environment | `signing`: no reviewers, deployment refs branch `main` and tag `v*` | Repository Settings, Environments. Entra matches the subject exactly, so a credential cannot name `v*`; the environment's ref rule limits it instead |
| Environment variables | `AZURE_CLIENT_ID`, `AZURE_TENANT_ID`, `AZURE_SUBSCRIPTION_ID`, `SIGNING_ENDPOINT`, `SIGNING_ACCOUNT`, `SIGNING_PROFILE` | Variables, not secrets, on the `signing` environment: the app's client and tenant IDs, the subscription, and the endpoint, account and profile names |

The OIDC subject uses GitHub's immutable owner and repository IDs: the
credential subject is the `sub_claim_prefix` that `gh api
repos/ajdailey/qcaret/actions/oidc/customization/sub` shows, plus
`:environment:signing`. On a mismatch Entra fails the login with "No matching
federated identity record found for presented assertion subject", naming the
subject the token carried.

## Releases

The draft Release carries the archives, disk images, installers and packages
the `bundle` jobs ran, `SHA256SUMS` and `qcaret-<version>-sbom.cdx.json`, with GitHub's generated
release notes. A tag with a suffix (`v0.2.0-rc1`) drafts a pre-release, which
never becomes the repository's latest release. Only the `release`,
`continuous` and `coverage-badge` jobs have `contents: write`.

The [`continuous`](https://github.com/ajdailey/qcaret/releases/tag/continuous)
pre-release holds the build of the newest `main` commit whose CI run passed,
never marked Latest; its body names the commit, the run and the date.
Publishes run one at a time, and `publish-continuous.sh` skips a commit older
than the one `continuous` holds unless it is the `main` head (a force push), so
a re-run of an older run never replaces a newer build.

Every module's version is `${revision}`, set once in the parent POM
(`<revision>0.2.0-SNAPSHOT</revision>`), so a version change is that one line;
flatten-maven-plugin writes the resolved POM into each jar. The `package` job
builds with `-Drevision`: the tag's version for a `v*` tag, otherwise
`<revision>+<short commit>` (for example `0.2.0-SNAPSHOT+3290f82`), which the
archive names, `Implementation-Version`, `qcaret.exe`'s version text and `-v`
carry. A local build without `-Drevision` uses `<revision>`.

To release:

1. Set `project.build.outputTimestamp` to the release date and commit; the tag
   goes on that commit, whose `<revision>` stays `<version>-SNAPSHOT`. After
   the release, set `<revision>` to the next `-SNAPSHOT` version.
2. Check the bundled Temurin build (`jdk.*` in `qcaret-dist/src/build/dist.xml`)
   against the latest Oracle Critical Patch Update and the OpenJDK advisories;
   move the pins if a fixed build exists.
3. Push an annotated tag. A release candidate adds `-rc<N>` to the tag
   (`v0.2.0-rc1`) on the same `-SNAPSHOT` commit; its archives carry the
   tag's version.

   ```sh
   git tag -a v<version> -m "QCaret <version>" && git push origin v<version>
   ```

4. Review the draft on the repository's Releases page.
5. Replace the generated notes with the hand-written release notes:

   ```sh
   gh release edit v<version> --notes-file <notes>.md
   ```

6. Publish the draft on the Releases page, or with `gh release edit v<version>
   --draft=false`. Publishing starts the [package repository](#package-repository)
   and [Homebrew tap](#homebrew-tap) updates and, for a final tag, the
   [WinGet](#winget) pull request.

To fix a bad draft, delete the draft and the tag
(`gh release delete v<version> --cleanup-tag`) and tag again.

## Package repository

`ajdailey/packages` serves the signed apt and yum repository on GitHub Pages
for the apps listed in its `apps.txt`; its README covers the layout, the workflow, pruning and
the install checks. `.github/workflows/packages.yml` runs when a `v*` release
is published and sends `repository_dispatch` to `ajdailey/packages`:

| Field | Value |
|---|---|
| `event_type` | `publish-packages` |
| `client_payload.app` | `ajdailey/qcaret` |
| `client_payload.tag` | The release tag |
| `client_payload.channel` | `testing` for a `-rc<N>` tag, `stable` for a tag without a suffix; other suffixes send nothing |

Its job `dispatch`, step `Dispatch publish-packages`, reads the token from the
`PACKAGES_DISPATCH_TOKEN` repository secret and ends with a notice, passing,
when the secret is missing. The `continuous` pre-release never reaches it:
`publish-continuous.sh` publishes with `GITHUB_TOKEN`, which starts no
workflow, and the job runs only for `v*` tags. A release published before the
secret existed, or a run that failed, is sent again from `ajdailey/packages`:

```sh
gh workflow run publish.yml --repo ajdailey/packages -f app=ajdailey/qcaret -f tag=v<version> -f channel=<testing|stable>
```

`-f operation=clear` instead removes every QCaret package from the channel.

### Dispatch token

`PACKAGES_DISPATCH_TOKEN` is a fine-grained personal access token of
`ajdailey`, repository access `ajdailey/packages` only, with Contents and
Actions read and write. To recreate it: GitHub Settings, Developer settings,
Fine-grained tokens, Generate new token with those permissions and no expiry;
then `gh secret set PACKAGES_DISPATCH_TOKEN --repo ajdailey/qcaret`, and the
same in `ajdailey/qlogg`, which uses the same token. Replace it only if it
leaks. A revoked token fails the step with HTTP 401.

### Signing key

The repository's GPG key is RSA 4096, fingerprint
`CDFE1E1FA4D163623C3FDEAEF9EF0192786877D9`, expiring 2036-11-26. After expiry
apt and dnf refuse the repository's indexes. Before then, extend the
key or create a new one and replace the public key and the secret, as the
`ajdailey/packages` README describes; a new key means every user downloads the
repository file again.

## Homebrew tap

`ajdailey/homebrew-tap` holds the apps' casks in `Casks/` and formulae in
`Formula/`. The `homebrew-tap` job in `.github/workflows/packages.yml` runs
`.github/scripts/homebrew-tap.sh <tag>` when a `v*` release is published:

| Tag | Writes |
|---|---|
| Final (`v0.2.0`) | `Casks/qcaret.rb` and `Casks/qcaret@beta.rb` |
| `-rc<N>` (`v0.2.0-rc1`) | `Casks/qcaret@beta.rb` |
| Other suffix | Nothing, with a notice |

Each cask installs `QCaret.app` from the release's `.dmg` for the Mac's
architecture, takes the two SHA-256s from the release's `SHA256SUMS`, links
`QCaret.app/Contents/Resources/bin/qcaret` onto the PATH as `qcaret` (`binary`;
the script, not the launcher, so the app keeps its bundle identity:
[qcaret-dist](../qcaret-dist/README.md#launchers)), conflicts with its sibling,
and zaps `~/Library/Application Support/QCaret`,
`~/Library/Caches/io.github.ajdailey.qcaret` and AppKit's preferences and saved
state for `io.github.ajdailey.qcaret`. `qcaret` follows GitHub's latest
release; `qcaret@beta` follows every release tag, pre-releases included. A cask
already at a later version is left as it is, so publishing an older release
never downgrades either. The script writes only QCaret's two files, commits as
Adam Dailey with a one-line subject (`Update qcaret and qcaret@beta to 0.2.0`)
and pushes to `main`; an unchanged cask pushes nothing, and a push that loses a
race with another app's push rebases and retries.

Step `Push the casks` reads the `HOMEBREW_TAP_TOKEN` repository secret and ends
with a notice, passing, when it is missing. A release published before the
secret existed, or a failed run, is pushed again by re-running the
`homebrew-tap` job.

To render without pushing, from the repository root:

```sh
.github/scripts/homebrew-tap.sh --dry-run v<version>
```

`--dry-run` clones the tap anonymously and prints the diff; `--sums <file>`
reads the hashes from a local `SHA256SUMS` in place of the release's.

### Tap token

`HOMEBREW_TAP_TOKEN` is the fine-grained personal access token
`homebrew-tap-publish` of `ajdailey`, repository access
`ajdailey/homebrew-tap` only, with Contents read and write; `ajdailey/qlogg`
and `ajdailey/qconvoy` hold the same token. To replace it: Generate new token
with those permissions and no expiry, then `gh secret set HOMEBREW_TAP_TOKEN
--repo ajdailey/qcaret` and the same in the other two repositories.

## WinGet

`.github/workflows/winget.yml` writes the WinGet manifests of package
`AdamDailey.QCaret` for a release's two Windows setups, validates them, and
installs from them; a final release also opens the pull request that adds them
to `microsoft/winget-pkgs`. Release candidates are tested and never submitted;
`winget install AdamDailey.QCaret` works once that pull request merges.

| Started by | Setups from | winget installs from | Pull request |
|---|---|---|---|
| `ci.yml` job `winget`, every run | The run's `qcaret-archives` | An HTTP server on the runner (`winget-local-url.ps1`), signed runs only | Never |
| A published `v*` release | The release, checked against its `SHA256SUMS` | The release's asset URLs | Final tags |
| Manual run, input `tag` (default `continuous`) | The release, checked against its `SHA256SUMS` | The release's asset URLs | Final tags, with input `submit`; `dry_run` submits nothing |

A `ci.yml` run's manifests name the `continuous` release's asset URLs, or on
a `v*` tag, after waiting for the draft release, the URLs that release gets
when published. Neither holds the run's own setups yet, and a draft's assets
download only with a token, which winget does not send, so
`winget-local-url.ps1` serves the setups over HTTP and installs from a copy of
the manifests whose `InstallerUrl` points there. The URL names the address of
the runner's default route; the script exempts winget from loopback isolation
(`CheckNetIsolation LoopbackExempt`) and sets its `network.downloader` to
`wininet`. With the default downloader, or from `127.0.0.1` or `localhost`,
the download fails with `0x80072EFD`.

`.github/scripts/winget-manifests.sh <setup dir> <tag> <out dir>` writes
schema 1.28.0 manifests in the `winget-pkgs` layout: `AdamDailey.QCaret.yaml`,
`AdamDailey.QCaret.installer.yaml` and `AdamDailey.QCaret.locale.en-US.yaml`,
with the version the setup file names. The installer manifest has four
`nullsoft` installers:

| Architecture | Scope | Switches | `ProductCode` | Installed apps name |
|---|---|---|---|---|
| `x64`, `arm64` | `user` | `/S /USER` | `QCaret.User` | QCaret (current user) |
| `x64`, `arm64` | `machine` | `/S /MACHINE` | `QCaret` | QCaret |

`ProductCode` and `AppsAndFeaturesEntries` name the setup's Installed apps
keys, so winget finds an install made by setup or by winget. Machine scope
carries `ElevationRequirement: elevationRequired`: silent `/MACHINE` from an
unelevated caller exits 5 instead of asking for elevation. Every installer
entry maps exit 7, setup refusing while QCaret runs from the folder, to
`ExpectedReturnCodes` `packageInUse`. The locale manifest names Adam Dailey as publisher and Apache-2.0 as license;
`AppsAndFeaturesEntries` carry Publisher `QCaret`, the value setup writes.

Job `test` runs on `windows-2025` and `windows-11-arm`:

1. `Manifests`: `winget-manifests.sh`; the x64 job uploads them as
   `winget-manifests`.
2. `winget`: `winget-setup.ps1` installs WinGet 1.29.380, SHA-256 checked,
   when the image has none or one older than 1.28, and enables
   `LocalManifestFiles`.
3. `Validate`: `winget validate --manifest`.
4. `Install, run and uninstall`: `winget-install-test.ps1` once per scope,
   user then machine: `winget install --manifest` for the runner's
   architecture, checks the folder and the Installed apps key, name and
   version, starts `qcaret.exe` until its log shows the main window, stops it
   and waits for it to exit, then `winget uninstall --manifest` and checks
   that the folder and key are gone.
   A winget command that runs past 300 s lists the processes started after
   it and fails the step, except an install held by `CHXSmartScreen.exe` with
   no QCaret setup started: winget is stopped, that scope ends untested with a
   warning, and the next scope runs.

The install test runs only on signed setups: a `ci.yml` run passes input
`signed` true on a push to `main` or a `v*` tag, the rule `EXPECT_SIGNED`
follows, and `winget.yml`'s own release and manual runs take release assets,
which signed builds produce. Any other run (pull requests, other branches,
manual `ci.yml` runs) validates only and skips the install with a notice
(step `Unsigned setups`): on `windows-2025`, winget installing an unsigned
setup stops after `Starting package install...` and never exits (cause not
found). A signed setup can stop the same way there with `CHXSmartScreen.exe`
running, the warning case in step 4.

Job `submit` runs on `windows-2025` and submits the manifests the `test`
job's `Manifests` step wrote, from the `winget-manifests` artifact:

1. `wingetcreate`: `wingetcreate-setup.ps1` downloads `wingetcreate.exe`
   1.28.1.0 from the `microsoft/winget-create` release, checks its SHA-256,
   and writes its settings: telemetry off, no browser after a pull request,
   target `microsoft/winget-pkgs`. 1.28.1.0 is the first release on manifest
   schema 1.28.0.
2. `Open the winget-pkgs pull request`: `winget-submit.ps1` ends with a
   notice, passing, when the `WINGET_PAT` secret is missing, when the tag is
   not final (`v` and digits and dots only), when `winget-pkgs` holds the
   version, or when an open pull request's title names the package and
   version. Otherwise it runs `wingetcreate submit --prtitle <title> --no-open
   --token <WINGET_PAT>`, which forks `winget-pkgs` to the token user's
   account when needed and opens the pull request. The title is `New package:
   AdamDailey.QCaret version <version>` for the first version and `New
   version:` after. The step log holds only the masked secret.

A manual run with `dry_run` runs both steps, reports every check, and prints
the `wingetcreate submit` command instead of running it. A release published
before the secret existed, or a failed run, is submitted again with:

```sh
gh workflow run winget.yml -f tag=v<version> -f submit=true
```

### WinGet token

`WINGET_PAT` is a personal access token (classic) of `ajdailey` with the
`public_repo` scope: `wingetcreate` does not support fine-grained tokens, which
cannot contribute to a repository the user is not a member of.
`public_repo` grants write access to every public repository of the account;
the token has no expiry, so revoke and replace it if it leaks.

1. Optional: fork `microsoft/winget-pkgs` to `ajdailey/winget-pkgs`
   (`gh repo fork microsoft/winget-pkgs --clone=false --default-branch-only`);
   the first submission creates the fork otherwise.
2. GitHub Settings, Developer settings, Personal access tokens, Tokens
   (classic), Generate new token (classic): note `winget-pkgs submit`, scope
   `public_repo` only, no expiry.
3. `gh secret set WINGET_PAT --repo ajdailey/qcaret`, and the same in
   `ajdailey/qlogg`, which uses the same token.
4. On the first pull request, sign the Microsoft Contributor License Agreement
   when its bot asks.

A revoked token fails the `Open the winget-pkgs pull request` step
(`wingetcreate` 1.28.1.0's resources word it "Token was invalid"; not
observed). To rotate, use Regenerate token on the token's page, which keeps the
scope, and set the secret again in each repository.

## Code scanning

`.github/workflows/codeql.yml` runs GitHub CodeQL on every push to `main`,
every pull request to `main`, weekly and on manual dispatch. Job `analyze`
runs once per language: `java-kotlin` with `build-mode: none`, which compiles
nothing, and `actions`, which checks the workflows.
`.github/codeql/codeql-config.yml`, passed to `init` as `config-file`, selects
the `security-extended` query suite and skips `**/src/test/**` and
`qcaret-bench/**`, because test and bench code is not shipped. Alerts appear on
the repository's Security tab under Code scanning, for the ref the run
analyzed. CodeQL runs only in CI, so the container build has no counterpart.

For the Java dependency graph, CodeQL runs its own Maven plugin from the file
repository `codeql-depgraph-plugin-repo`. The `analyze` step admits that
repository through `MAVEN_ARGS`
(`-Daether.remoteRepositoryFilter.groupId.noInputOutcome.codeql-depgraph-plugin-repo=true`);
without it the central-only filter in `.mvn/maven.config` fails the plugin, and
CodeQL guesses dependencies from package names.

## Dependencies

- `package -Psbom org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom`
  writes the CycloneDX SBOM to `dist/`, and the `package` job's
  `sbom-components.sh` adds the Temurin, llvm-mingw and NSIS releases
  ([qcaret-dist](../qcaret-dist/README.md#release-artifacts)). Name the goal
  by its plugin coordinates: a `cyclonedx:` prefix makes Maven look the prefix
  up on Central.
- `.mvn/maven.config` sets `--strict-checksums` and a resolver filter that
  admits only the `central` repository, so a repository a third-party POM
  declares is never contacted. A settings mirror replaces `central` with its
  own id; a build through one adds
  `-Daether.remoteRepositoryFilter.groupId.noInputOutcome.<mirror-id>=true`.
  It also retries an HTTP 429 or 503 from the repository 8 times, starting 10
  seconds apart: Maven Central rate-limits GitHub runners.
- The `bannedDependencies` enforcer rule fails the build when the SWT host
  artifact `org.eclipse.platform:org.eclipse.swt` reaches a module: its
  OS-activated profiles add the build host's fragment, a second SWT on the
  class path.
- `.github/workflows/dependency-check.yml` scans the dependencies for known
  vulnerabilities weekly and on demand, failing on CVSS 7 or higher. It reads
  the NVD API key from the optional `NVD_API_KEY` repository secret and
  reviewed false positives from `config/dependency-check-suppressions.xml`.
- Dependabot proposes Maven, Actions and build image updates.
