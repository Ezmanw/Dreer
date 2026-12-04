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
sudo apt-get install -y -qq android-sdk-libsparse-utils gdisk lz4 cpio erofs-utils e2fsprogs >/dev/null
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
BASE_CMD="$VCMD $BC console=ttyAMA0 androidboot.slot_suffix=_a androidboot.force_normal_boot=1 androidboot.fstab_suffix=cf.ext4.cts androidboot.verifiedbootstate=orange androidboot.vbmeta.device_state=unlocked androidboot.selinux=permissive androidboot.boot_devices=4010000000.pcie androidboot.serialno=DREER0001 androidboot.hardware.gralloc=minigbm androidboot.hardware.hwcomposer=drm androidboot.hardware.hwcomposer.mode=client androidboot.hardware.hwcomposer.display_finder_mode=drm androidboot.hardware.egl=angle androidboot.hardware.vulkan=pastel androidboot.opengles.version=196609 androidboot.lcd_density=320 androidboot.hardware.guest_hwui_renderer=skiagl androidboot.hardware.angle_feature_overrides_enabled=preferLinearFilterForYUV androidboot.hw_timeout_multiplier=20"

# Disk. super.img is an Android sparse image; the disk needs it raw.
simg2img super.img super.raw

# apexd aborts when /vendor/apex holds two variants of one module (for example gatekeeper
# "cf_remote" vs "nonsecure") unless the bootloader names the one to use. Read the super
# partition's logical-partition table, extract vendor_a, find modules with several variants
# and pick the non-secure one, as Cuttlefish's launcher does.
python3 - <<'PY' > apex_args.txt
import struct, subprocess, os, re, collections
f = open("super.raw", "rb")
f.seek(4096); geo = f.read(4096)
assert struct.unpack_from("<I", geo, 0)[0] == 0x616c4467, "bad LP geometry"
f.seek(12288); hdr = f.read(256)
assert struct.unpack_from("<I", hdr, 0)[0] == 0x414c5030, "bad LP header"
header_size = struct.unpack_from("<I", hdr, 8)[0]
poff, pn, psz, eoff, en, esz = struct.unpack_from("<6I", hdr, 0x50)
tables = 12288 + header_size
f.seek(tables + poff); parts = f.read(pn * psz)
f.seek(tables + eoff); exts = f.read(en * esz)
out = None
for i in range(pn):
    name = parts[i*psz:i*psz+36].split(b"\0")[0].decode()
    _, first, num, _ = struct.unpack_from("<4I", parts, i*psz + 36)
    if name != "vendor_a": continue
    out = open("vendor.img", "wb")
    for e in range(first, first + num):
        sectors, ttype, tdata, src = struct.unpack_from("<QIQI", exts, e*esz)
        f.seek(tdata * 512); left = sectors * 512
        while left:
            chunk = f.read(min(left, 1 << 20)); out.write(chunk); left -= len(chunk)
    out.close()
assert out, "vendor_a not found"
subprocess.run(["fsck.erofs", "--extract=vendor_x", "vendor.img"], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
import zipfile
groups = collections.defaultdict(list)
for x in sorted(os.listdir("vendor_x/apex")):
    if not x.endswith(".apex"): continue
    with zipfile.ZipFile("vendor_x/apex/" + x) as z:
        m = z.read("apex_manifest.pb")
    assert m[0] == 0x0a
    groups[m[2:2 + m[1]].decode()].append(x[:-5])
for module, names in sorted(groups.items()):
    if len(names) < 2: continue
    pick = next((n for n in names if "nonsecure" in n and "trusty" not in n), next((n for n in names if "nonsecure" in n), names[0]))
    print(f"androidboot.vendor.apex.{module}={pick}", end=" ")
PY
echo "apex args: $(cat apex_args.txt)"
echo "$BASE_CMD $(cat apex_args.txt)" > "$OUT/cmdline.txt"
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
mkfs.ext4 -q -F metadata.img 64M 2>/dev/null || { truncate -s 64M metadata.img; mkfs.ext4 -q -F metadata.img; }
addpart metadata 64 metadata.img
addpart userdata 4096
sgdisk -p "$DISK"

# Ship compressed; the app expands it keeping zero blocks sparse.
gzip -1 -c "$DISK" > "$OUT/disk.img.gz"
rm -f "$DISK" super.raw
ls -la "$OUT"; cat "$OUT/cmdline.txt"
