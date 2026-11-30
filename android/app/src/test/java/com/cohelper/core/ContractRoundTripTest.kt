package com.cohelper.core

import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.AgentStepRequest
import com.cohelper.core.model.AgentStepResponse
import com.cohelper.core.model.Category
import com.cohelper.core.model.ErrorBody
import com.cohelper.core.model.FamilyFeedResponse
import com.cohelper.core.model.FamilyJoinRequest
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.model.FamilyTokenRequest
import com.cohelper.core.model.FamilyTokenResponse
import com.cohelper.core.model.FormSlots
import com.cohelper.core.model.GrocerySlots
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogActionResponse
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.PairRequest
import com.cohelper.core.model.PairResponse
import com.cohelper.core.model.ReminderAckSlots
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.RouteSlots
import com.cohelper.core.model.ScamSlots
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.SttRequest
import com.cohelper.core.model.SttResponse
import com.cohelper.core.model.TtsRequest
import com.cohelper.core.model.TtsResponse
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.model.encodeSlots
import com.cohelper.fakes.ContractFiles
import com.cohelper.fakes.readContract
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Every fixture in contracts/fixtures decodes into its Kotlin model and re-encodes to the same JSON.
 *
 * Fixtures are discovered from the directory and mapped by their `<schema>.<kind>` prefix, so a
 * fixture added later is covered automatically, and one with no mapping fails [everyFixtureIsMapped].
 */
class ContractRoundTripTest {

    /** `<schema>.<kind>` to the serializer of the Kotlin type that mirrors it. */
    private val serializers: Map<String, KSerializer<*>> = mapOf(
        "stt.request" to SttRequest.serializer(),
        "stt.response" to SttResponse.serializer(),
        "tts.request" to TtsRequest.serializer(),
        "tts.response" to TtsResponse.serializer(),
        "understand.request" to UnderstandRequest.serializer(),
        "understand.response" to UnderstandResponse.serializer(),
        "agent-step.request" to AgentStepRequest.serializer(),
        "agent-step.response" to AgentStepResponse.serializer(),
        "agent-action.action" to AgentAction.serializer(),
        "screen-snapshot.snapshot" to ScreenSnapshot.serializer(),
        "screen-snapshot.node" to ScreenNode.serializer(),
        "log-event.request" to LogEvent.serializer(),
        "log-event.response" to LogActionResponse.serializer(),
        "pair.request" to PairRequest.serializer(),
        "pair.response" to PairResponse.serializer(),
        "family-feed.response" to FamilyFeedResponse.serializer(),
        "family-join.request" to FamilyJoinRequest.serializer(),
        "family-join.response" to FamilyJoinResponse.serializer(),
        "family-token.request" to FamilyTokenRequest.serializer(),
        "family-token.response" to FamilyTokenResponse.serializer(),
        "error.response" to ErrorBody.serializer(),
    )

    /** Fixtures with no Kotlin mirror on purpose, each with its reason. */
    private val skipped: Map<String, String> = mapOf(
        "hash-vectors.json" to "hash chain test vectors, not a contract type",
        "daily-digest.request.default.json" to "server-only cron endpoint; the app never calls it",
        "daily-digest.response.default.json" to "server-only cron endpoint; the app never calls it",
    )

    private fun fixtures(): List<String> = ContractFiles.fixtureNames().filter { it !in skipped }

    private fun serializerFor(file: String): KSerializer<*>? =
        serializers[file.split('.').take(2).joinToString(".")]

    @Test
    fun fixturesExist() {
        assertTrue(fixtures().isNotEmpty(), "No fixtures found in ${ContractFiles.root}/fixtures")
    }

    @Test
    fun everyFixtureIsMapped() {
        val unmapped = fixtures().filter { serializerFor(it) == null }
        assertTrue(
            unmapped.isEmpty(),
            "Fixtures with no Kotlin serializer: $unmapped. Map each one in ContractRoundTripTest.serializers, " +
                "or add it to skipped with the reason.",
        )
    }

    @Test
    fun everyFixtureRoundTrips() {
        val failures = mutableListOf<String>()
        var checked = 0
        for (file in fixtures()) {
            @Suppress("UNCHECKED_CAST")
            val serializer = serializerFor(file) as KSerializer<Any?>? ?: continue // reported by everyFixtureIsMapped
            val original = Json.parseToJsonElement(readContract("fixtures/$file"))
            try {
                val decoded = ContractJson.decodeFromJsonElement(serializer, original)
                val encoded = ContractJson.encodeToJsonElement(serializer, decoded)
                firstDifference(original, encoded)?.let { failures += "$file: $it" }
            } catch (e: SerializationException) {
                failures += "$file: does not decode: ${e.message}"
            } catch (e: IllegalArgumentException) {
                failures += "$file: does not decode: ${e.message}"
            }
            checked++
        }
        assertTrue(checked > 0, "No mapped fixtures were checked")
        assertTrue(failures.isEmpty(), "Round-trip failures:\n" + failures.joinToString("\n"))
    }

    @Test
    fun everyAgentActionTypeIsCovered() {
        // The sealed serializer's "value" element lists one descriptor per variant, named by its type.
        val variants = AgentAction.serializer().descriptor.getElementDescriptor(1)
            .elementDescriptors.map { it.serialName }.toSet()
        val covered = fixtures().filter { it.startsWith("agent-action.action.") }
            .map { ContractJson.decodeFromString(AgentAction.serializer(), readContract("fixtures/$it")) }
            .map { ContractJson.encodeToJsonElement(AgentAction.serializer(), it).jsonObject["type"]!!.jsonPrimitive.content }
            .toSet()
        assertEquals(12, variants.size, "AgentAction variants: $variants")
        assertEquals(variants.sorted(), covered.sorted())
    }

    @Test
    fun uberConfirmDecodesToConfirmConsequential() {
        val r = ContractJson.decodeFromString<AgentStepResponse>(readContract("fixtures/agent-step.response.uber-confirm.json"))
        assertEquals(Category.RIDE_REQUEST, (r.action as AgentAction.ConfirmConsequential).category)
    }

    @Test
    fun rideSlotsDecode() {
        val text = readContract("fixtures/understand.response.ride-hi.json")
        val slots = ContractJson.decodeFromString<UnderstandResponse>(text).slots.decodeSlots<RideSlots>()
        val raw = Json.parseToJsonElement(text).jsonObject["slots"]!!.jsonObject["ride_type"]!!.jsonPrimitive.content
        assertEquals(raw, slots.ride_type)
    }

    @Test
    fun everyUnderstandResponseHasTypedSlots() {
        val files = fixtures().filter { it.startsWith("understand.response.") }
        assertTrue(files.isNotEmpty())
        for (file in files) {
            val r = ContractJson.decodeFromString<UnderstandResponse>(readContract("fixtures/$file"))
            when (r.intent) {
                Intent.RIDE -> r.slots.decodeSlots<RideSlots>()
                Intent.GROCERY -> r.slots.decodeSlots<GrocerySlots>()
                Intent.ROUTE -> r.slots.decodeSlots<RouteSlots>()
                Intent.FORM -> r.slots.decodeSlots<FormSlots>()
                Intent.SCAM_CHECK -> r.slots.decodeSlots<ScamSlots>()
                Intent.REMINDER_ACK -> r.slots.decodeSlots<ReminderAckSlots>()
                Intent.STOP, Intent.SMALLTALK, Intent.REFUSE_PAYMENT, Intent.UNKNOWN ->
                    assertTrue(r.slots.isEmpty(), "$file: ${r.intent} must carry {}")
            }
        }
    }

    @Test
    fun slotsEncodeBackToTheSameJson() {
        val r = ContractJson.decodeFromString<UnderstandResponse>(readContract("fixtures/understand.response.grocery-bn.json"))
        assertEquals(r.slots, encodeSlots(r.slots.decodeSlots<GrocerySlots>()))
    }

    @Test
    fun providerCodesNormalize() {
        assertEquals(Lang.HI, Lang.fromProviderCode("hin")); assertEquals(Lang.HI, Lang.fromProviderCode("hi-IN"))
        assertEquals(Lang.OR, Lang.fromProviderCode("od-IN")); assertEquals(Lang.PA, Lang.fromProviderCode("pa-Guru"))
        assertNull(Lang.fromProviderCode("urd")); assertNull(Lang.fromProviderCode(null))
    }

    /** The path and values of the first difference between two JSON trees, or null when they are equal. */
    private fun firstDifference(a: JsonElement, b: JsonElement, path: String = "$"): String? {
        if (a == b) return null
        if (a is JsonObject && b is JsonObject) {
            for (key in (a.keys + b.keys).sorted()) {
                val av = a[key]; val bv = b[key]
                if (av == null) return "$path.$key: added on encode as $bv"
                if (bv == null) return "$path.$key: dropped on decode (was $av)"
                firstDifference(av, bv, "$path.$key")?.let { return it }
            }
        }
        if (a is JsonArray && b is JsonArray && a.size == b.size) {
            a.indices.forEach { i -> firstDifference(a[i], b[i], "$path[$i]")?.let { return it } }
        }
        return "$path: fixture has $a, re-encoded as $b"
    }
}
