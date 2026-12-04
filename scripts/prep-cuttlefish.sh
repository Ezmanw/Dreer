#!/usr/bin/env bash
# Turn a Cuttlefish ARM64 image zip into a bundle QEMU can boot directly:
#   kernel, ramdisk.img, cmdline.txt, disk.img.gz (GPT disk with Android's by-name partitions).
# Runs in CI (see .github/workflows/prep-cuttlefish.yml). Layout notes: docs/IMAGES.md.
# Usage: scripts/prep-cuttlefish.sh <build id> <output dir>
set -euo pipefail
BID="${1:?build id}"; OUT="$(realpath -m "${2:?output dir}")"
WORK="${WORK:-/mnt/cf-work}"
sudo mkdir -p "$WORK" && sudo chown "$USER" "$WORK"; mkdir -p "$OUT"
cd "$WORK"

sudo apt-get update -qq
sudo apt-get install -y -qq android-sdk-libsparse-utils gdisk lz4 cpio >/dev/null
curl -sSL 'https://android.googlesource.com/platform/system/tools/mkbootimg/+/refs/heads/main/unpack_bootimg.py?format=TEXT' | base64 -d > unpack_bootimg.py

PAGE="https://ci.android.com/builds/submitted/$BID/aosp_cf_arm64_only_phone-userdebug/latest/aosp_cf_arm64_only_phone-img-$BID.zip"
curl -sSL -o page.html "$PAGE"
URL=$(python3 -c 'import re,json;print(json.loads("\""+re.search(r"\"artifactUrl\":\"([^\"]+)\"",open("page.html").read()).group(1)+"\""))')
curl -sSL -o img.zip "$URL"
mkdir -p img && cd img && unzip -oq ../img.zip && rm -f ../img.zip

for f in boot init_boot vendor_boot; do python3 ../unpack_bootimg.py --boot_img $f.img --out out_$f >/dev/null; done

# Kernel and ramdisk. Vendor ramdisk first, then the generic init_boot ramdisk, as a bootloader would.
cp out_boot/kernel "$OUT/kernel"
cat out_vendor_boot/vendor_ramdisk00 out_init_boot/ramdisk > "$OUT/ramdisk.img"

# Command line: vendor_boot cmdline (minus the bootconfig marker), bootconfig entries as plain
# params, plus what a bootloader would pass for an unlocked A/B device.
VCMD=$(python3 ../unpack_bootimg.py --boot_img vendor_boot.img --out /tmp/vb --format=mkbootimg | sed -E "s/.*--vendor_cmdline '([^']*)'.*/\1/" | sed 's/ bootconfig//')
BC=$(grep -v '^kernel\.' out_vendor_boot/bootconfig | tr '\n' ' ')
echo "$VCMD $BC console=ttyAMA0 androidboot.slot_suffix=_a androidboot.force_normal_boot=1 androidboot.fstab_suffix=cf.ext4.cts androidboot.verifiedbootstate=orange androidboot.vbmeta.device_state=unlocked androidboot.selinux=permissive androidboot.boot_devices=pci0000:00/0000:00:03.0 androidboot.serialno=DREER0001" > "$OUT/cmdline.txt"

# Disk. super.img is an Android sparse image; the disk needs it raw.
simg2img super.img super.raw
DISK="$WORK/disk.img"; rm -f "$DISK"
truncate -s 14G "$DISK"
sgdisk -og "$DISK" >/dev/null
IDX=0; NEXT=1
addpart() { # name size_mib [source file]
  IDX=$((IDX+1))
  sgdisk -n "$IDX:${NEXT}M:+${2}M" -c "$IDX:$1" "$DISK" >/dev/null
  if [ -n "${3:-}" ]; then dd if="$3" of="$DISK" bs=1M seek="$NEXT" conv=notrunc,sparse status=none; fi
  NEXT=$((NEXT+$2))
}
SUPER_MIB=$(( ($(stat -c %s super.raw) + 1048575) / 1048576 ))
addpart super "$SUPER_MIB" super.raw
addpart boot_a 64 boot.img
addpart init_boot_a 8 init_boot.img
addpart vendor_boot_a 64 vendor_boot.img
addpart vbmeta_a 1 vbmeta.img
addpart vbmeta_system_a 1 vbmeta_system.img
addpart vbmeta_vendor_dlkm_a 1 vbmeta_vendor_dlkm.img
addpart vbmeta_system_dlkm_a 1 vbmeta_system_dlkm.img
addpart misc 2
addpart metadata 64
addpart userdata 4096
sgdisk -p "$DISK"

# Ship compressed; the app expands it keeping zero blocks sparse.
gzip -1 -c "$DISK" > "$OUT/disk.img.gz"
rm -f "$DISK" super.raw
ls -la "$OUT"; cat "$OUT/cmdline.txt"
