package org.cleanpipe.app.settings

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.cleanpipe.app.settings.export.BackupPrefValidation
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards [BackupPrefValidation]'s allowlist against drift: whenever a preference is
 * added to (or removed from) the resources, the generated list must follow.
 *
 * The expected set is re-derived from the same rule the generator used: every `*_key`
 * string value, plus every string whose name equals its value, in the `res/values`
 * files of the app and its library modules.
 */
class BackupPrefValidationTest {

    @Test
    fun `every resource preference key is allowed in backups`() {
        val derived = derivedResourceKeys()
        assertTrue("derived key set must not be empty", derived.isNotEmpty())

        val missing = (derived - BackupPrefValidation.EXCLUDED_KEYS) - BackupPrefValidation.allowedKeys
        assertTrue(
            "BackupPrefValidation is missing resource keys (regenerate it): ${missing.sorted()}",
            missing.isEmpty()
        )
        val leaked = BackupPrefValidation.EXCLUDED_KEYS.intersect(BackupPrefValidation.allowedKeys)
        assertTrue(
            "Excluded keys must not be allowed in backups: ${leaked.sorted()}",
            leaked.isEmpty()
        )
    }

    @Test
    fun `hardcoded default-preference keys stay allowed and typed`() {
        assertTrue("key_theme_change" in BackupPrefValidation.allowedKeys)
        assertTrue("key_main_page_change" in BackupPrefValidation.allowedKeys)
        assertTrue("last_preferences_version" in BackupPrefValidation.allowedKeys)
        assertTrue("videopage_captions_enabled" in BackupPrefValidation.allowedKeys)
        assertEqualsType("last_preferences_version", BackupPrefValidation.PrefType.INT)
        assertEqualsType("key_theme_change", BackupPrefValidation.PrefType.BOOLEAN)
    }

    private fun assertEqualsType(key: String, expected: BackupPrefValidation.PrefType) {
        assertTrue(
            "expected $key to be $expected but was ${BackupPrefValidation.typedKeys[key]}",
            BackupPrefValidation.typedKeys[key] == expected
        )
    }

    private fun derivedResourceKeys(): Set<String> {
        val keys = mutableSetOf<String>()
        for (dir in candidateValuesDirs()) {
            if (!dir.isDirectory) continue
            dir.listFiles { f -> f.extension == "xml" }?.forEach { file ->
                val document = DocumentBuilderFactory.newInstance()
                    .newDocumentBuilder().parse(file)
                val strings = document.getElementsByTagName("string")
                for (i in 0 until strings.length) {
                    val element = strings.item(i)
                    val name = element.attributes.getNamedItem("name")?.nodeValue ?: continue
                    val value = element.textContent?.trim().orEmpty()
                    if (value.isEmpty() || value.startsWith("@")) continue
                    if (name.endsWith("_key") || name == value) {
                        keys += value
                    }
                }
            }
        }
        return keys
    }

    private fun candidateValuesDirs(): List<File> {
        // Unit tests run with the app module as working directory.
        val root = File(System.getProperty("user.dir"))
        val dirs = mutableListOf(File(root, "src/main/res/values"))
        // Library modules live next to the app module in this repo.
        val repoRoot = root.parentFile
        if (repoRoot != null) {
            for (module in listOf("ui", "videopage", "home", "search", "library", "channel", "subscriptions", "upnext", "shared")) {
                dirs += File(repoRoot, "$module/src/main/res/values")
                dirs += File(repoRoot, "$module/src/androidMain/res/values")
                dirs += File(repoRoot, "$module/src/commonMain/composeResources/values")
            }
        }
        return dirs
    }
}
