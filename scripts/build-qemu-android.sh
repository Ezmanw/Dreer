#!/usr/bin/env bash
# Cross-compile QEMU system emulators for Android (arm64 host) using the NDK.
# First CI run failed on compiler naming (NDK has clang, not gcc); this version adds
# gcc-style wrappers and builds glib and pixman first. Still unverified past that point.
# Usage: ANDROID_NDK_HOME=/path/to/ndk scripts/build-qemu-android.sh [qemu-version]
set -euo pipefail

QEMU_VERSION="${1:-9.2.0}"
API=29
TARGETS="aarch64-softmmu,arm-softmmu,x86_64-softmmu,i386-softmmu"
ROOT="$(pwd)"
OUT="$ROOT/core/build-qemu/out"
WORK="$ROOT/core/build-qemu/work"
DEPS="$ROOT/core/build-qemu/deps"
JNI="$ROOT/app/src/main/jniLibs/arm64-v8a"

: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"
TRIPLE=aarch64-linux-android
PFX="${TRIPLE}${API}"

mkdir -p "$OUT" "$WORK" "$DEPS" "$JNI" "$WORK/bin"

# QEMU's configure expects gcc-style tool names behind --cross-prefix. The NDK only has
# clang and llvm-*, so make tiny wrappers with the names configure looks for.
wrap() { printf '#!/bin/sh\nexec "%s" "$@"\n' "$2" > "$WORK/bin/${PFX}-$1"; chmod +x "$WORK/bin/${PFX}-$1"; }
wrap gcc "$TOOLCHAIN/bin/${PFX}-clang"
wrap cc "$TOOLCHAIN/bin/${PFX}-clang"
wrap g++ "$TOOLCHAIN/bin/${PFX}-clang++"
wrap ar "$TOOLCHAIN/bin/llvm-ar"
wrap ranlib "$TOOLCHAIN/bin/llvm-ranlib"
wrap nm "$TOOLCHAIN/bin/llvm-nm"
wrap strip "$TOOLCHAIN/bin/llvm-strip"
wrap objcopy "$TOOLCHAIN/bin/llvm-objcopy"
wrap ld "$TOOLCHAIN/bin/ld.lld"
wrap pkg-config "$(command -v pkg-config)"
export PATH="$WORK/bin:$PATH"

cat > "$WORK/cross.txt" <<CROSS
[binaries]
c = '$TOOLCHAIN/bin/${PFX}-clang'
cpp = '$TOOLCHAIN/bin/${PFX}-clang++'
ar = '$TOOLCHAIN/bin/llvm-ar'
strip = '$TOOLCHAIN/bin/llvm-strip'
pkg-config = 'pkg-config'
[built-in options]
default_library = 'static'
[host_machine]
system = 'android'
cpu_family = 'aarch64'
cpu = 'aarch64'
endian = 'little'
CROSS

export PKG_CONFIG_LIBDIR="$DEPS/lib/pkgconfig:$DEPS/lib64/pkgconfig:$DEPS/share/pkgconfig"
unset PKG_CONFIG_PATH

cd "$WORK"

# --- glib (libffi and pcre2 come from meson wraps) ---
if [ ! -d glib ]; then
  git clone --depth 1 --branch 2.82.4 https://gitlab.gnome.org/GNOME/glib.git glib
fi
meson setup glib-build glib --cross-file cross.txt --prefix "$DEPS" --libdir lib \
  -Dtests=false -Dglib_debug=disabled -Dselinux=disabled -Dxattr=false -Dlibmount=disabled \
  -Dnls=disabled -Dintrospection=disabled -Dman-pages=disabled -Ddocumentation=false \
  --wrap-mode=forcefallback
ninja -C glib-build install

# --- pixman ---
if [ ! -d pixman ]; then
  git clone --depth 1 --branch pixman-0.43.4 https://gitlab.freedesktop.org/pixman/pixman.git pixman
fi
meson setup pixman-build pixman --cross-file cross.txt --prefix "$DEPS" --libdir lib \
  -Dtests=disabled -Ddemos=disabled -Dgtk=disabled -Dlibpng=disabled
ninja -C pixman-build install

# --- QEMU ---
# Android's libc has no shm_open/shm_unlink (used by the shm memory backend). Stub them
# so it compiles; the backend then fails at runtime, which Dreer does not use.
cat > "$WORK/android_shim.h" <<'SHIM'
#include <errno.h>
#include <sys/types.h>
static inline int shm_open(const char *n, int f, mode_t m) { (void)n; (void)f; (void)m; errno = ENOSYS; return -1; }
static inline int shm_unlink(const char *n) { (void)n; errno = ENOSYS; return -1; }
SHIM
curl -fsSL "https://download.qemu.org/qemu-${QEMU_VERSION}.tar.xz" | tar xJ
mkdir -p qemu-build && cd qemu-build
"../qemu-${QEMU_VERSION}/configure" \
  --cross-prefix="${PFX}-" \
  --extra-cflags="-include $WORK/android_shim.h" \
  --target-list="$TARGETS" \
  --disable-tools --disable-docs --disable-guest-agent --disable-werror \
  --disable-gtk --disable-sdl --disable-opengl --disable-slirp \
  --enable-vnc --enable-kvm \
  --disable-vhost-user --disable-vhost-net --disable-vhost-kernel --disable-vhost-crypto --disable-vhost-vdpa \
  --disable-virtfs --disable-libvduse --disable-vduse-blk-export --disable-vhost-user-blk-server \
  --prefix="$OUT"
# Build only the emulators; the full target also builds qtest binaries that fail on Android.
make -j"$(nproc)" qemu-system-aarch64 qemu-system-arm qemu-system-x86_64 qemu-system-i386

# Android only executes files from nativeLibraryDir, so ship binaries as lib*.so.
for t in aarch64 arm x86_64 i386; do
  cp "$WORK/qemu-build/qemu-system-$t" "$JNI/libqemu-system-$t.so"
done
echo "Binaries copied to $JNI"
