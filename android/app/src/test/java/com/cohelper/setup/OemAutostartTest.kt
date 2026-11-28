package com.cohelper.setup

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OemAutostartTest {

    @Test
    fun xiaomiIncludesAutostart() = assertTrue(OemAutostart.components("Xiaomi").any { it.first == "com.miui.securitycenter" })

    @Test
    fun unknownOemIsEmpty() = assertTrue(OemAutostart.components("Nothing").isEmpty())

    @Test
    fun miuiBrandsShareOneScreenWhateverTheCase() {
        val miui = listOf("com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity")
        for (maker in listOf("Xiaomi", "XIAOMI", "Redmi", "POCO", " poco ")) {
            assertEquals(miui, OemAutostart.components(maker), maker)
            assertEquals(OemAutostart.Oem.XIAOMI, OemAutostart.oemOf(maker), maker)
        }
    }

    @Test
    fun oppoRealmeAndVivo() {
        val coloros = listOf("com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity")
        assertEquals(coloros, OemAutostart.components("OPPO"))
        assertEquals(coloros, OemAutostart.components("realme"))
        assertEquals(
            listOf("com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            OemAutostart.components("vivo"),
        )
        assertEquals(OemAutostart.Oem.OPPO, OemAutostart.oemOf("realme"))
        assertEquals(OemAutostart.Oem.VIVO, OemAutostart.oemOf("Vivo"))
        assertEquals(OemAutostart.Oem.OTHER, OemAutostart.oemOf("samsung"))
        assertTrue(OemAutostart.components("").isEmpty())
    }

    // On Android 11+ a package missing from <queries> is invisible, so its screen could not be opened.
    @Test
    fun everyAutostartPackageIsInTheManifestQueries() {
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
            .first { it.isFile }.readText()
        val queried = Regex("""<package\s+android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toSet()
        val needed = listOf("Xiaomi", "Oppo", "Vivo").flatMap { OemAutostart.components(it) }.map { it.first }.toSet()
        assertTrue(needed.isNotEmpty())
        assertTrue(queried.containsAll(needed), "missing from <queries>: ${needed - queried}")
    }
}
