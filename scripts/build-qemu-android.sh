#!/usr/bin/env bash
# Cross-compile QEMU system emulators for Android (arm64 host) using the NDK.
# DRAFT: written without being able to run it. Expect to fix dependency flags on first CI run.
# Usage: ANDROID_NDK_HOME=/path/to/ndk scripts/build-qemu-android.sh [qemu-version]
set -euo pipefail

QEMU_VERSION="${1:-9.2.0}"
API=29
TARGETS="aarch64-softmmu,arm-softmmu,x86_64-softmmu,i386-softmmu"
OUT="$(pwd)/core/build-qemu/out"
WORK="$(pwd)/core/build-qemu/work"
JNI="$(pwd)/app/src/main/jniLibs/arm64-v8a"

: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"
TRIPLE=aarch64-linux-android

mkdir -p "$OUT" "$WORK" "$JNI"
cd "$WORK"
curl -fsSL "https://download.qemu.org/qemu-${QEMU_VERSION}.tar.xz" | tar xJ

cat > cross.txt <<CROSS
[binaries]
c = '$TOOLCHAIN/bin/${TRIPLE}${API}-clang'
cpp = '$TOOLCHAIN/bin/${TRIPLE}${API}-clang++'
ar = '$TOOLCHAIN/bin/llvm-ar'
strip = '$TOOLCHAIN/bin/llvm-strip'
pkg-config = 'pkg-config'
[host_machine]
system = 'android'
cpu_family = 'aarch64'
cpu = 'aarch64'
endian = 'little'
CROSS

mkdir -p build && cd build
# Dependencies (glib, pixman, zlib, slirp) come from QEMU's bundled meson subprojects where
# available. GPU backends (virglrenderer, venus, rutabaga/gfxstream) are added in a later step.
"../qemu-${QEMU_VERSION}/configure" \
  --cross-prefix="$TOOLCHAIN/bin/${TRIPLE}${API}-" \
  --target-list="$TARGETS" \
  --disable-tools --disable-docs --disable-guest-agent \
  --disable-gtk --disable-sdl --disable-opengl \
  --enable-slirp --enable-vnc --enable-kvm \
  --prefix="$OUT"
make -j"$(nproc)"
make install

# Android only executes files from nativeLibraryDir, so ship binaries as lib*.so.
for t in aarch64 arm x86_64 i386; do
  cp "$OUT/bin/qemu-system-$t" "$JNI/libqemu-system-$t.so"
done
echo "Binaries copied to $JNI"
