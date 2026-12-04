# Dreer

Dreer is a universal Android VM manager. It runs Android 2 through 17 guests on an Android phone, so one device can host old and new Android versions side by side.

Status: early. The app builds in CI and `:core`'s unit tests pass. QEMU for Android also builds in CI (aarch64, arm, x86_64 and i386 system emulators, no GPU backends yet). Nothing has been run on a device, so no guest has booted. The binaries are about 115 MB and are not committed, so a normal build has no engine yet and Start reports that. Material 3 Expressive is not enabled: the app uses the standard Material 3 theme until material3 is pinned to a 1.5.0 alpha that exposes the Expressive API.

## Building

1. **App:** open the project in Android Studio, or see the "Build app" workflow, which also uploads a debug APK.
2. **QEMU:** run the "Build QEMU for Android" workflow (Actions tab) or `ANDROID_NDK_HOME=... scripts/build-qemu-android.sh`. It uploads `libqemu-system-*.so` as a build artifact.
3. **Bundle the engine:** copy those files into `app/src/main/jniLibs/arm64-v8a/` before building the APK.
4. **Images:** `catalog/images.json` lists what the Market can download. Android 17 is a prepared Cuttlefish bundle on this repo's releases (`scripts/prep-cuttlefish.sh`, layout notes in `docs/IMAGES.md`). Other versions have no image yet.

## Vision

- One app that runs any Android version from 2 to 17 as a guest.
- Pick a guest, pick a size, boot it. Dreer chooses the hypervisor and GPU path for that guest.
- Custom ROMs (LineageOS and DerpFest style) can be imported, given GApps, rooted and booted without a desktop machine.
- Host sensors (motion, light, proximity, GPS, camera, microphone) can be forwarded into a guest.

## Features (planned)

- VM configuration: name, Android version, architecture (ARM, ARM64, x86, x86_64), CPU cores, RAM, disk size.
- Backend selection: AVF or KVM for ARM64 guests on newer Android versions when the host supports them, QEMU TCG otherwise.
- GPU mode selection by guest version: software rendering, VIRGL, gfxstream or virtio-Venus.
- ROM builder: import a system image or ROM zip, add GApps, inject Magisk or KernelSU.
- Sensor bridge: forward host sensor data to the guest.
- Image catalog for Android 2 through 17.

## Honest limitations

- **KVM and AVF availability varies by device.** AVF needs a recent Android host with the right kernel support. KVM depends on the vendor kernel. Many phones will only get TCG, which is slow.
- **No raw host GPU passthrough without root.** Guests reach the GPU through translation layers (VIRGL, gfxstream, Venus). Direct device passthrough needs root and a kernel that allows it.
- **Android 2 through 4 need software emulation.** These guests expect ARMv5 or ARMv6 CPUs. Current phone cores cannot expose those to a guest, so Dreer runs them with QEMU TCG and a CPU rasterizer. Expect low speed.
- **Older guests have weak graphics.** Guests before Android 4 have little or no GLES 2 support, so graphics are software-rendered.
- **Root and ROM tooling depend on the image.** KernelSU needs a kernel with KernelSU support. Magisk works by patching the boot image.

## Roadmap

0. Done: app UI, QEMU command builder and process backend, VNC viewer, Market downloader, QEMU CI build.
1. Core interfaces and stubs (`:core`). Done in this scaffold.
2. Image catalog and per-version defaults, settled once the Android version numbering is decided.
3. QEMU TCG launch for Android 2 through 4 on ARM64 hosts.
4. AVF and KVM launch for ARM64 guests on API 8 and newer.
5. Host sensor probe and forwarding.
6. GPU paths: VIRGL first, then gfxstream and Venus.
7. ROM builder: system image and ROM zip import, GApps, Magisk and KernelSU.
8. App UI on top of `:core`.

## Repository layout

- `core/` is the `:core` Android library, package `dev.dreer.core`, minSdk 29.
- `docs/ARCHITECTURE.md` describes the app, core and native VMM layers.
- The root Gradle files and the `:app` module are maintained separately.

See `docs/ARCHITECTURE.md` for the layer design and open questions.
