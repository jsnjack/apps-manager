package io.github.jsnjack.apps

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ManifestTest {
    // Unit tests run in the module directory.
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test
    fun `declares the permission that lets updates install without a prompt`() {
        // Without it Android ignores USER_ACTION_NOT_REQUIRED, and every update asks the user.
        assertTrue(manifest.contains("\"android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION\""))
    }

    @Test
    fun `declares the permission that lets a row's menu uninstall its app`() {
        // Without it PackageInstaller.uninstall throws a SecurityException.
        assertTrue(manifest.contains("\"android.permission.REQUEST_DELETE_PACKAGES\""))
    }
}
