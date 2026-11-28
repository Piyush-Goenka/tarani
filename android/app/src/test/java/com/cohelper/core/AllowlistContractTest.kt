package com.cohelper.core

import com.cohelper.core.allowlist.Allowlist
import com.cohelper.fakes.readContract
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Kotlin Allowlist mirrors contracts/allowlist.json exactly. */
class AllowlistContractTest {

    private val contract = Json.parseToJsonElement(readContract("allowlist.json")).jsonObject

    private fun contractPackages(): Set<String> =
        contract["packages"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet()

    private fun contractUrlPrefixes(): List<String> =
        contract["url_prefixes"]!!.jsonArray.map { it.jsonPrimitive.content }

    @Test
    fun mirrorsContract() = assertEquals(contractPackages(), Allowlist.packages)

    @Test
    fun mirrorsUrlPrefixes() = assertEquals(contractUrlPrefixes(), Allowlist.urlPrefixes)

    @Test
    fun urls() {
        assertTrue(Allowlist.urlAllowed("uber://?action=setPickup")); assertFalse(Allowlist.urlAllowed("https://paytm.com/pay"))
        assertTrue(Allowlist.urlAllowed("tel:1930")); assertFalse(Allowlist.urlAllowed("tel:9999999999"))
    }

    @Test
    fun packages() {
        assertTrue(Allowlist.packageAllowed("com.ubercab"))
        assertFalse(Allowlist.packageAllowed("com.whatsapp"))
        assertFalse(Allowlist.packageAllowed("com.phonepe.app"))
    }

    @Test
    fun telNumbersMatchExactly() {
        // A prefix match would let "tel:1930" dial any longer number that starts with 1930.
        assertFalse(Allowlist.urlAllowed("tel:19301234"))
        assertTrue(Allowlist.urlAllowed("tel:14567"))
    }

    @Test
    fun lookalikeHostsAreRefused() {
        assertTrue(Allowlist.urlAllowed("https://m.uber.com/looking"))
        assertFalse(Allowlist.urlAllowed("https://m.uber.com.example.com/looking"))
        assertTrue(Allowlist.urlAllowed("https://docs.google.com/forms/d/e/example/viewform"))
        assertFalse(Allowlist.urlAllowed("https://docs.google.com/spreadsheets/d/example"))
    }
}
