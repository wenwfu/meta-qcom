SUMMARY = "Prepare an EFI System Partition for systemd in initramfs"
DESCRIPTION = "Optional initramfs-framework module that processes the image's \
EFI System Partition with udev and tags it for the real-root systemd manager."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI = "file://earlyesp"
S = "${UNPACKDIR}"
B = "${WORKDIR}/build"

inherit features_check

REQUIRED_DISTRO_FEATURES = "systemd"
REQUIRED_MACHINE_FEATURES = "efi"

PACKAGE_ARCH = "${MACHINE_ARCH}"
QCOM_PARTITION_CONF ?= "qcom-partition-conf"

RDEPENDS:${PN} = "initramfs-module-udev util-linux-libblkid ${VIRTUAL-RUNTIME_base-utils}"

do_compile[depends] += "${QCOM_PARTITION_CONF}:do_deploy"

python do_compile() {
    import pathlib
    import re
    import struct
    import uuid

    subdir = d.getVar("QCOM_PARTITION_FILES_SUBDIR") or d.getVar("QCOM_BOOT_FILES_SUBDIR")
    if not subdir:
        bb.fatal("No partition directory configured for the early ESP module")
    partition_dir = pathlib.Path(d.getVar("DEPLOY_DIR_IMAGE")) / subdir
    gpts = sorted(partition_dir.glob("gpt_main*.bin"))
    if not gpts:
        bb.fatal("No primary GPT files found in %s" % partition_dir)

    esp_type = uuid.UUID("c12a7328-f81f-11d2-ba4b-00a0c93ec93b")
    esp_labels = []
    for gpt in gpts:
        data = gpt.read_bytes()
        sector_size = next((size for size in (512, 4096)
                            if data[size:size + 8] == b"EFI PART"), None)
        if sector_size is None or len(data) < sector_size + 92:
            bb.fatal("Invalid GPT header in %s" % gpt)
        entry_lba, entry_count, entry_size = struct.unpack_from("<QII", data, sector_size + 72)
        entries_start = entry_lba * sector_size
        entries_end = entries_start + entry_count * entry_size
        if entry_size < 128 or entries_start < 2 * sector_size or entries_end > len(data):
            bb.fatal("Invalid GPT partition entries in %s" % gpt)
        for offset in range(entries_start, entries_end, entry_size):
            if uuid.UUID(bytes_le=data[offset:offset + 16]) != esp_type:
                continue
            try:
                partlabel = data[offset + 56:offset + 128].decode("utf-16le").split("\0", 1)[0]
            except UnicodeDecodeError:
                bb.fatal("Invalid ESP partition label in %s" % gpt)
            if partlabel == "off" or not re.fullmatch(r"[A-Za-z0-9_.-]{1,36}", partlabel):
                bb.fatal("Unsupported ESP partition label %r in %s" % (partlabel, gpt))
            esp_labels.append(partlabel)

    if len(esp_labels) != 1:
        bb.fatal("Expected one ESP in %s, found %d" % (partition_dir, len(esp_labels)))
    template = (pathlib.Path(d.getVar("S")) / "earlyesp").read_text()
    output = pathlib.Path(d.getVar("B")) / "earlyesp"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(template.replace("@EARLYESP_PARTLABEL@", esp_labels[0]))
    bb.note("Embedded ESP PARTLABEL %s from %s" % (esp_labels[0], partition_dir))
}

do_install() {
    install -D -m 0755 ${B}/earlyesp ${D}/init.d/00-earlyesp
}

FILES:${PN} = "/init.d/00-earlyesp"
