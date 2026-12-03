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

RDEPENDS:${PN} = "initramfs-module-udev util-linux-libblkid ${VIRTUAL-RUNTIME_base-utils}"

do_compile() {
    install -d ${B}
    sed -e 's/@EARLYESP_PARTLABEL@/off/g' ${S}/earlyesp > ${B}/earlyesp
}

do_install() {
    install -D -m 0755 ${B}/earlyesp ${D}/init.d/00-earlyesp
}

FILES:${PN} = "/init.d/00-earlyesp"
