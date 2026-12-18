package app.pi.runtime.termux

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class StudioToolchainTest {
    @Test fun installCompatibilityBeforeReplacingOpenSsl() {
        val cmd = TermuxProvisioner.buildOfflineDebInstallCommand(listOf(
            File("openssl_4.deb"), File("openssl3_3.deb"), File("nodejs-lts_24.deb")))
        val commands = cmd.split(" && ")
        assertEquals(3, commands.size)
        assertTrue("openssl3_3.deb" in commands.first())
        assertTrue("openssl_4.deb" in commands[1])
        assertTrue("nodejs-lts_24.deb" in commands[1])
        assertTrue(commands.last().endsWith("--configure -a"))
    }
}
