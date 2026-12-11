package io.github.nodyssey.guard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The shipped app has one Chinese catalog; removed English/Traditional catalogs must stay gone. */
class StringCatalogParityTest {
    @Test
    fun `only default and non-language resource directories remain`() {
        val root = repositoryRoot()
        val required = listOf(
            "app/src/main/res/values",
            "app/src/main/res/values-night",
            "ui/src/commonMain/composeResources/values",
            "designsys/src/commonMain/composeResources/values",
        )
        val removed = listOf(
            "app/src/main/res/values-en",
            "app/src/main/res/values-zh-rTW",
            "ui/src/commonMain/composeResources/values-en",
            "ui/src/commonMain/composeResources/values-zh-rTW",
            "designsys/src/commonMain/composeResources/values-en",
            "designsys/src/commonMain/composeResources/values-zh-rTW",
        )
        val missing = required.filterNot { File(root, it).isDirectory }
        val present = removed.filter { File(root, it).exists() }
        assertTrue("Required default/non-language resource directories missing: $missing", missing.isEmpty())
        assertTrue("Removed language catalogs must not return: $present", present.isEmpty())
    }

    private fun repositoryRoot(): File {
        var directory = File(System.getProperty("user.dir")).absoluteFile
        while (directory != directory.parentFile && !File(directory, "settings.gradle.kts").exists()) {
            directory = directory.parentFile
        }
        check(File(directory, "settings.gradle.kts").exists()) { "could not locate repository root" }
        return directory
    }
}
