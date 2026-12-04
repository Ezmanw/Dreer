# Dreer

Dreer is a universal Android VM manager. It runs Android 1 through 17 guests on an Android phone, so one device can host old and new Android versions side by side.

Status: early, not yet bootable. The app (Material 3: VMs, Market, Settings), the QEMU command builder and process backend, a VNC display viewer and the Market downloader are written. Nothing has been compiled or run on a device, and no QEMU binaries are bundled yet, so Start reports that no engine is available.

## Building

1. Open the project in Android Studio (it generates the Gradle wrapper jar).
2. Build QEMU for Android: run the "Build QEMU for Android" workflow under the Actions tab, or run `ANDROID_NDK_HOME=... scripts/build-qemu-android.sh` locally. The workflow's first run failed on compiler naming; the script has since been changed and is unverified.
3. Copy the resulting `libqemu-system-*.so` files into `app/src/main/jniLibs/arm64-v8a/`.
4. Host system images and list them in `catalog/images.json` (URL and SHA-256 per Android version) so the Market can download them.

## Vision

- One app that runs any Android version from 1 to 17 as a guest.
- Pick a guest, pick a size, boot it. Dreer chooses the hypervisor and GPU path for that guest.
- Custom ROMs (LineageOS and DerpFest style) can be imported, given GApps, rooted and booted without a desktop machine.
- Host sensors (motion, light, proximity, GPS, camera, microphone) can be forwarded into a guest.

## Features (planned)

- VM configuration: name, Android version, architecture (ARM, ARM64, x86, x86_64), CPU cores, RAM, disk size.
- Backend selection: AVF or KVM for ARM64 guests on newer Android versions when the host supports them, QEMU TCG otherwise.
- GPU mode selection by guest version: software rendering, VIRGL, gfxstream or virtio-Venus.
- ROM builder: import a system image or ROM zip, add GApps, inject Magisk or KernelSU.
- Sensor bridge: forward host sensor data to the guest.
- Image catalog for Android 1 through 17.

## Honest limitations

- **KVM and AVF availability varies by device.** AVF needs a recent Android host with the right kernel support. KVM depends on the vendor kernel. Many phones will only get TCG, which is slow.
- **No raw host GPU passthrough without root.** Guests reach the GPU through translation layers (VIRGL, gfxstream, Venus). Direct device passthrough needs root and a kernel that allows it.
- **Android 1 through 4 need software emulation.** These guests expect ARMv5 or ARMv6 CPUs. Current phone cores cannot expose those to a guest, so Dreer runs them with QEMU TCG and a CPU rasterizer. Expect low speed.
- **Older guests have weak graphics.** Guests before Android 4 have little or no GLES 2 support, so graphics are software-rendered.
- **Root and ROM tooling depend on the image.** KernelSU needs a kernel with KernelSU support. Magisk works by patching the boot image.

## Roadmap

1. Core interfaces and stubs (`:core`). Done in this scaffold.
2. Image catalog and per-version defaults, settled once the Android version numbering is decided.
3. QEMU TCG launch for Android 1 through 4 on ARM64 hosts.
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
