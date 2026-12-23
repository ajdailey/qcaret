#!/usr/bin/env bash
# Runs the containerized build on Linux and WSL; Windows uses container.bat.
# compose.yaml holds mounts, caches and environment; this script maps
# subcommands, sets the output directory and runs as the caller.
set -euo pipefail

cd "$(dirname "$0")/.."

SERVICE=build
IMAGE="${QCARET_IMAGE:-qcaret-build:local}"

say() { printf '==> %s\n' "$1"; }
die() { printf '%s\n' "$1" >&2; exit 1; }

usage() {
  cat <<'USAGE'
usage: container.sh [--rebuild] [--out DIR] [command]

  (no command)   clean package -Pall-targets,sbom: archives, installers, packages
                 and the SBOM into dist/
  build          same as no command
  check [ARGS]   xvfb-run ./mvnw clean verify [ARGS] at 1280x1024: every test,
                 SWT included; check -Pcoverage adds the coverage report;
                 stops after 90 minutes with exit status 124
  clean          ./mvnw clean, and empty dist/
  shell          an interactive shell in the build image
  <anything>     run verbatim inside the image at the repository root

  --rebuild      rebuild the build image first
  --out DIR      write the archives to DIR instead of dist/

environment:
  QCARET_IMAGE              build image name (default qcaret-build:local)
  QCARET_CONTAINER_ENGINE   docker or podman (default: whichever is on PATH)
  QCARET_OUT                output directory, as --out
  QCARET_CONTAINER_DRYRUN   1: print the output directory and the compose run
                            line, and run nothing
USAGE
}

# Under MSYS a mount source must be a Windows path; container.bat handles that.
case "$(uname -s)" in
  MINGW* | MSYS* | CYGWIN*)
    die "run scripts/container.bat on Windows; this script is for Linux and WSL" ;;
esac

DRYRUN="${QCARET_CONTAINER_DRYRUN:-}"
ENGINE="${QCARET_CONTAINER_ENGINE:-}"
if [ -z "$ENGINE" ]; then
  for candidate in docker podman; do
    if command -v "$candidate" >/dev/null 2>&1; then ENGINE="$candidate"; break; fi
  done
fi
if [ "$DRYRUN" = 1 ]; then
  ENGINE="${ENGINE:-docker}"
else
  [ -n "$ENGINE" ] || die "no docker or podman on PATH"
  "$ENGINE" compose version >/dev/null 2>&1 \
    || die "$ENGINE has no compose support; install the compose plugin"
fi

REBUILD=0
OUT_DIR="${QCARET_OUT:-dist}"
while [ $# -gt 0 ]; do
  case "$1" in
    --rebuild) REBUILD=1; shift ;;
    --out) [ $# -ge 2 ] || die "--out needs a directory"; OUT_DIR="$2"; shift 2 ;;
    --out=*) OUT_DIR="${1#--out=}"; shift ;;
    -h | --help) usage; exit 0 ;;
    *) break ;;
  esac
done

INTERACTIVE=0
SUB="${1:-build}"
CMD=()
case "$SUB" in
  # Empty: compose.yaml's command runs.
  build) ;;
  check) CMD=(timeout 90m xvfb-run -a -s "-screen 0 1280x1024x24" ./mvnw -B clean verify "${@:2}") ;;
  # dist/ is a mount source: empty it, never remove it.
  clean) CMD=(sh -c './mvnw -B clean && find dist -mindepth 1 -delete') ;;
  shell) CMD=(bash); INTERACTIVE=1 ;;
  *) CMD=("$@") ;;
esac

run=("$ENGINE" compose run --rm)
# compose refuses a TTY when either end is not a terminal.
if [ "$INTERACTIVE" -eq 0 ] && { [ ! -t 0 ] || [ ! -t 1 ]; }; then
  run+=(-T)
fi

if [ "$DRYRUN" = 1 ]; then
  printf 'QCARET_OUT=%s\n' "$(realpath -m "$OUT_DIR")"
  printf '%q ' "${run[@]}" "$SERVICE" ${CMD[@]+"${CMD[@]}"}
  printf '\n'
  exit 0
fi

# A mount source must exist; one the engine creates belongs to root.
mkdir -p dist "$OUT_DIR"
QCARET_OUT="$(cd "$OUT_DIR" && pwd)"
QCARET_UID="$(id -u)"
QCARET_GID="$(id -g)"
export QCARET_OUT QCARET_UID QCARET_GID

# compose.yaml stamps the image with this label; a different or missing value
# means the image predates docker/Dockerfile.
LABEL=io.github.ajdailey.qcaret.dockerfile-sha256
QCARET_DOCKERFILE_SHA256="$(sha256sum docker/Dockerfile | cut -d' ' -f1)"
export QCARET_DOCKERFILE_SHA256

if [ "$REBUILD" -eq 1 ] || ! "$ENGINE" image inspect "$IMAGE" >/dev/null 2>&1; then
  say "Building $IMAGE"
  "$ENGINE" compose build "$SERVICE"
else
  built="$("$ENGINE" image inspect -f "{{index .Config.Labels \"$LABEL\"}}" "$IMAGE")"
  if [ "${built,,}" != "$QCARET_DOCKERFILE_SHA256" ]; then
    say "Note: $IMAGE was not built from this docker/Dockerfile; --rebuild refreshes it"
  fi
fi

# A volume first mounted from an image without its directory, or written by a
# root run, keeps a root-owned 755 tree; open both caches to the caller.
if [ "$QCARET_UID" != 0 ]; then
  "$ENGINE" compose run --rm -T --no-deps --user 0:0 --entrypoint chmod "$SERVICE" \
    -R a+rwX /opt/qcaret/.m2 /opt/qcaret/.cache/qcaret-build
fi

if [ "$SUB" = "build" ]; then
  say "Archives: $QCARET_OUT"
fi

exec "${run[@]}" "$SERVICE" ${CMD[@]+"${CMD[@]}"}
