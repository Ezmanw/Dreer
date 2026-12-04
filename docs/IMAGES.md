# Guest images

Status: Android 17 is wired into the app via a prepared bundle (release `images-android17`); a first boot has not been confirmed. Findings from inspecting Google's Cuttlefish ARM64 build (`aosp_cf_arm64_only_phone-userdebug`, build 17087704 on `aosp-android-latest-release`, which reports Android 17.0.0). Read-only: nothing here has booted yet.

## Getting the zip without a browser

`https://ci.android.com/builds/submitted/<build id>/<target>/latest/<file>` returns an HTML viewer page, not the file. The page embeds the real signed `storage.googleapis.com` link in a `"artifactUrl"` JSON field. Extract it and download that. The latest build id comes from following the redirect of
`https://ci.android.com/builds/latest/branches/aosp-android-latest-release/targets/aosp_cf_arm64_only_phone-userdebug/view/BUILD_INFO`.
These links are signed and expire, so the zip should be re-hosted (for example as a GitHub release asset) rather than linked directly.

## Zip contents (about 1.3 GB, 2.1 GB unpacked)

`boot.img` (raw arm64 `Image` kernel), `init_boot.img` (lz4 cpio ramdisk), `vendor_boot.img` (vendor ramdisk, DTB, cmdline and bootconfig), `super.img` (Android sparse image holding system, vendor and other logical partitions), `userdata.img`, `vbmeta*.img`, `pvmfw.img`.

- Kernel cmdline from vendor_boot: `printk.devkmsg=on audit=1 panic=-1 8250.nr_uarts=1 binder.impl=rust cma=0 firmware_class.path=/first_stage_ramdisk/system/etc/firmware/ loop.max_part=7 init=/init bootconfig`
- Bootconfig: `androidboot.hardware=cutf_cvm` and a vsock tuning option.
- The first-stage fstab expects `/dev/block/by-name/` entries with slot suffixes (`boot`, `init_boot`, `vendor_boot`, `metadata`, `misc`, `userdata`, and `vbmeta*`), plus logical partitions inside `super`, all verified with AVB.

## What a QEMU boot needs (not done)

1. Kernel: use `boot.img`'s kernel as-is.
2. Ramdisk: concatenate the `init_boot` and vendor ramdisks.
3. Convert `super.img` from sparse to raw (`simg2img`).
4. Build a GPT disk with the named partitions above, slot suffix `_a`, and pass `androidboot.slot_suffix=_a` plus unlocked verified-boot flags.
5. Move the bootconfig entries onto the kernel command line.
6. Expect Cuttlefish-specific hardware (virtio-gpu with its GPU stack, vsock services) to need matching QEMU devices. Others have reported needing source patches to boot these under plain QEMU.

Testing this on the CI runner is impractical: emulating an ARM64 Android 17 boot on an x86 runner in software is far too slow for iteration, so it needs a real ARM64 device or machine.
