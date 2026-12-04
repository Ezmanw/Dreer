# Dreer Architecture

Dreer has three layers. Each one depends only on the layer below it.

```
+--------------------------------------------+
| app (:app)                                 |  Android UI, VM list, config screens,
|   Compose UI, ViewModels, storage          |  calls core through interfaces
+--------------------------------------------+
                    |  Kotlin calls
+--------------------------------------------+
| core (:core)                               |  Pure Kotlin: config, backend selection,
|   VmConfig, BackendSelector, GpuMode,      |  GPU and sensor policy, ROM builder
|   SensorBridge, RomBuilder, ImageCatalog   |  interfaces, image catalog
+--------------------------------------------+
                    |  Kotlin interfaces implemented over JNI
+--------------------------------------------+
| native VMM (planned)                       |  QEMU, crosvm/AVF, virglrenderer,
|   C/C++ built through CMake                |  gfxstream, host sensor and camera probes
+--------------------------------------------+
```

## Layers

### app

The `:app` module is the Android application. It owns UI, persistence of VM definitions and the lifecycle of running VMs. It creates `VmConfig` objects and asks `:core` to start them. It does not choose backends or GPU modes itself.

### core

`:core` is a Kotlin Android library (`dev.dreer.core`, minSdk 29). It holds the policy and the contracts:

| Type | Role |
| --- | --- |
| `VmConfig` | Guest definition. Validates Android version range and resource sizes. |
| `AccelMode` | `KVM`, `AVF`, `TCG`. |
| `HypervisorBackend`, `VmHandle` | Contract for a VMM and a running guest. |
| `HostCapabilities` | Reports which accelerators the host offers. |
| `BackendSelector` | Picks backend and accelerator for a guest. |
| `QemuBackend`, `CrosvmAvfBackend` | Backend stubs. Native launch comes later. |
| `GpuMode`, `GpuModeSelector` | GPU path chosen from the guest Android version. |
| `SensorKind`, `SensorSample`, `SensorBridge` | Host sensor forwarding contract. |
| `RomBuilder`, `RomBuildRequest`, `RomBuildResult` | ROM import, GApps, root injection. |
| `ImageCatalog`, `GuestImage` | Lists Android 2 through 17. |

`:core` has no native code. Every hardware-facing piece is an interface with a stub, so the app can be developed and tested before the VMM exists.

### native VMM (planned)

The native layer will provide the real backends behind the `:core` interfaces. It will be built with CMake and reached from Kotlin over JNI. Planned components:

- QEMU for TCG and KVM guests.
- crosvm on AVF for ARM64 guests on supported hosts.
- virglrenderer, gfxstream and Venus for guest graphics.
- Host probes for KVM, AVF, Vulkan and GL, and for sensors and the camera.

## Start path

1. The app builds a `VmConfig`. `VmConfig`'s `init` block rejects invalid sizes and Android versions.
2. `GpuModeSelector` gives the default `gpuMode` when the config does not set one.
3. `BackendSelector.select(config)` returns a `BackendSelection` (backend plus accelerator).
4. `HypervisorBackend.start(config)` returns a `VmHandle`.
5. `SensorBridge.attach(vm, config.sensorPassthrough)` forwards the requested host sensors.

## Backend selection

Rules are applied in order. The source is `BackendSelector`.

| Guest | Host has | Backend | Accel |
| --- | --- | --- | --- |
| API 1 to 4 | anything | QEMU | TCG |
| ARM64, API 8 and up | AVF | crosvm/AVF | AVF |
| ARM64, API 8 and up | KVM (no AVF) | QEMU | KVM |
| Everything else | anything | QEMU | TCG |

Why Android 2 to 4 are always TCG: those guests expect ARMv5 or ARMv6 CPUs. A KVM or AVF guest runs on the host core, so it cannot present that CPU. Many current ARM64 cores also lack AArch32 at EL0, so hardware virtualization cannot run these images. TCG is slow but correct.

## GPU selection

`GpuModeSelector` picks the path by guest Android version:

| Guest | GPU mode |
| --- | --- |
| API 1 to 4 | SOFTWARE |
| API 5 to 9 | VIRGL |
| API 10 to 13 | GFXSTREAM |
| API 14 and up | VIRTIO_VENUS |

The table is provisional. See the open questions below.

## Open questions

1. **Android version numbering.** The spec sets the `VmConfig.apiLevel` range to 2 to 17. Real AOSP API levels differ from Android version numbers after Android 4.2 (for example, Android 5.0 is API 21, and Android 16 is API 36). The current code treats `apiLevel` as the Android version number, and the selector thresholds follow that. Decide whether `apiLevel` should hold the real AOSP API level, and if so, change the range and thresholds together.
2. **Android 17 identity.** The catalog lists "Android 17" with no codename. Confirm the release details before adding a codename.
3. **compileSdk.** `core/build.gradle.kts` sets `compileSdk = 35` as a placeholder. Align it with the root build.
4. **Version catalog.** `core/build.gradle.kts` uses `libs.plugins.android.library` and `libs.plugins.kotlin.android`. The root `gradle/libs.versions.toml` must define `android-library` and `kotlin-android`, and `settings.gradle.kts` must include `:core`. Those files are owned outside this module.
5. **GPU and accelerator thresholds.** These are placeholders. Replace them with measured results once a VMM runs.

## Next steps

- Native probe for KVM, AVF, Vulkan and GL that implements `HostCapabilities`.
- First real `QemuBackend.start` for a TCG guest.
- Sensor bridge implementation for the accelerometer and gyroscope.
