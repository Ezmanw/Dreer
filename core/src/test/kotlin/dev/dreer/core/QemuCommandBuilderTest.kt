package dev.dreer.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class QemuCommandBuilderTest {
    private val paths = VmPaths(File("/tmp/vm"))
    private fun cfg(api: Int, arch: Arch) = VmConfig("t", api, arch, 2, 2048, 8)

    @Test fun kvmArm64UsesHostCpu() {
        val a = QemuCommandBuilder.build(cfg(14, Arch.ARM64), AccelMode.KVM, paths)
        assertTrue("host" in a && "kvm" in a)
        assertTrue(a.any { it.contains("venus=on") })
    }

    @Test fun oldestSupportedIsSoftwareOnly() {
        val a = QemuCommandBuilder.build(cfg(2, Arch.ARM), AccelMode.KVM, paths)
        assertFalse("kvm" in a)
        assertTrue("versatilepb" in a)
    }
}
