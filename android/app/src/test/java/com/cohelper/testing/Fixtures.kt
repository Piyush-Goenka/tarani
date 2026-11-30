package com.cohelper.testing

import com.cohelper.a11y.screen.ScreenSerializer
import com.cohelper.a11y.screen.XmlNodeView
import com.cohelper.a11y.screen.walk
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.fakes.ContractFiles
import java.io.File

/**
 * The fixture screens in contracts/fixtures/screens/: hand-written uiautomator dumps in synthetic/ (CH-01)
 * and scrubbed dumps from the team's phones in real/ (CH-04). A path names a dump under that folder,
 * with or without ".xml", such as "synthetic/uber-ride-select".
 */
object Fixtures {

    /** captured_at of every fixture snapshot (FakeClock's start time). */
    const val CAPTURED_AT = "2026-11-28T10:00:00+05:30"

    /** contracts/fixtures/screens/, found the way [ContractFiles] finds contracts/. */
    val screensDir: File get() = ContractFiles.file("fixtures/screens")

    /** The raw XML of a dump, e.g. `xml("synthetic/uber-ride-select")`. */
    fun xml(path: String): String {
        val file = File(screensDir, "${path.removeSuffix(".xml")}.xml")
        require(file.isFile) { "no screen fixture at ${file.path}" }
        return file.readText()
    }

    /**
     * The dump as the phone would send it: [XmlNodeView] and then [ScreenSerializer] with the default cap.
     * The package comes from the dump's first node that names one, the width and height from the
     * furthest node edges (1080 x 2400 for the synthetic screens), and captured_at is [CAPTURED_AT].
     */
    fun snapshot(path: String): ScreenSnapshot {
        val root = XmlNodeView.parse(xml(path))
        val all = root.walk()
        val pkg = all.firstNotNullOfOrNull { node -> node.packageName?.takeIf { it.isNotBlank() } }.orEmpty()
        val width = all.maxOf { it.bounds[2] }.coerceAtLeast(1)
        val height = all.maxOf { it.bounds[3] }.coerceAtLeast(1)
        return ScreenSerializer.serialize(root, pkg, width, height, CAPTURED_AT)
    }

    /** `real/<name>` when the team has captured that screen, otherwise `synthetic/<name>`. */
    fun preferReal(name: String): ScreenSnapshot = snapshot(preferredPath(name))

    /** The path [preferReal] loads: "real/<name>" when [dir]/real/<name>.xml exists, else "synthetic/<name>". */
    fun preferredPath(name: String, dir: File = screensDir): String =
        if (File(dir, "real/$name.xml").isFile) "real/$name" else "synthetic/$name"

    /** The dump names in one folder ("synthetic" or "real"), sorted, without ".xml"; empty when it does not exist. */
    fun names(folder: String): List<String> =
        File(screensDir, folder).listFiles { f -> f.isFile && f.name.endsWith(".xml") }
            ?.map { it.name.removeSuffix(".xml") }?.sorted().orEmpty()
}
