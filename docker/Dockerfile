# Build image for QCaret: JDK 21, git, and Xvfb with GTK 3 and 4 for the SWT
# tests.
# The same ./mvnw runs inside as on a host. compose.yaml mounts the working
# tree at run time; nothing from it is baked in.

# Pinned by multi-platform index digest; Dependabot proposes updates.
FROM eclipse-temurin:21.0.13.1_2-jdk-noble@sha256:43151467884a80872f6b3683c08969a8d07188ce3d0c357da52bb7e931c350c1

# git: Spotless reads .gitattributes for line endings.
# unzip: without it ./mvnw fetches the .tar.gz Maven distribution, which fails
# the wrapper's SHA-256 pinned for the .zip.
# xvfb, xauth: xvfb-run for `check`. libgtk-3-0t64, fonts: SWT on GTK 3.
# libwebkit2gtk-4.1-0: SWT's Browser, so the Browser preview and user guide
# tests run. libgtk-4-1: the experimental GTK 4 run. jq: sbom-components.sh.
# x11-utils: xprop and xwininfo for the window stacking and icon tests.
# xz-utils: tar unpacks the llvm-mingw archive that builds qcaret.exe.
# gcc, libc6-dev: VmOptionsTest compiles qcaret.exe's options parser for the
# host.
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      git unzip jq xvfb xauth x11-utils xz-utils gcc libc6-dev libgtk-3-0t64 libgtk-4-1 \
      python3 \
      libwebkit2gtk-4.1-0 fonts-dejavu-core \
 && rm -rf /var/lib/apt/lists/*

# World-writable so the container can run as the caller's uid. MAVEN_USER_HOME
# holds the wrapper's Maven and the repository, .cache/qcaret-build the JDK
# archives and tools dist.xml downloads and the unpacked llvm-mingw;
# compose.yaml backs each with a named
# volume, which takes the directory's mode on any mount while empty.
ENV HOME=/opt/qcaret \
    MAVEN_USER_HOME=/opt/qcaret/.m2

RUN mkdir -p /opt/qcaret/.m2 /opt/qcaret/.cache/qcaret-build \
 && chmod -R a+rwX /opt/qcaret

WORKDIR /work
