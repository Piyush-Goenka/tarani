package com.cohelper.fakes

import com.cohelper.core.json.ContractJson
import java.io.File

/**
 * The repo's frozen contracts/ folder, for tests that read fixtures, the allowlist or screens.
 *
 * Unit tests run with android/app as their working directory, so this is ../../contracts. The
 * optional `cohelper.contractsDir` system property overrides it for an unusual runner.
 */
object ContractFiles {
    val root: File by lazy {
        val candidates = listOfNotNull(
            System.getProperty("cohelper.contractsDir")?.let(::File),
            File("../../contracts"),
            File("../contracts"),
        )
        candidates.firstOrNull { File(it, "allowlist.json").isFile }?.canonicalFile
            ?: error("contracts/ not found; looked in ${candidates.map { it.absolutePath }}")
    }

    fun file(path: String): File = File(root, path)

    fun read(path: String): String = file(path).readText()

    /** File names of the top-level fixtures (contracts/fixtures/\*.json), sorted. */
    fun fixtureNames(): List<String> =
        File(root, "fixtures").listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.map { it.name }?.sorted().orEmpty()
}

/** A file under contracts/, such as "fixtures/stt.request.hindi.json" or "allowlist.json". */
fun readContract(path: String): String = ContractFiles.read(path)

/** The raw text of a fixture, by name with or without ".json": "understand.response.ride-hi". */
fun fixtureText(name: String): String = ContractFiles.read("fixtures/${name.removeSuffix(".json")}.json")

/** A fixture decoded with [ContractJson]: `fixture<UnderstandResponse>("understand.response.ride-hi")`. */
inline fun <reified T> fixture(name: String): T = ContractJson.decodeFromString(fixtureText(name))
