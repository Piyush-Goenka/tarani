package com.cohelper.family

import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.ActionRow
import com.cohelper.core.model.FamilyFeedResponse
import com.cohelper.fakes.fixture
import com.cohelper.fakes.fixtureText
import com.cohelper.fakes.readContract
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Kotlin port of contracts/ts/hash.ts against its oracles: hash-vectors.json (canonical text and
 * hash per row) and the 13 chained events of family-feed.response.demo.json.
 */
class ChainCheckTest {

    private val demo: FamilyFeedResponse = fixture("family-feed.response.demo")

    private fun vectors(): List<JsonObject> =
        Json.parseToJsonElement(readContract("fixtures/hash-vectors.json")).jsonObject.getValue("vectors").jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    /** A vector's row plus its chain fields, decoded the way the app decodes a feed row. */
    private fun rowOf(vector: JsonObject): ActionRow {
        val row = vector.getValue("row").jsonObject
        val withChain = JsonObject(row + mapOf("prev_hash" to vector.getValue("prev_hash"), "hash" to vector.getValue("hash")))
        return ContractJson.decodeFromJsonElement(ActionRow.serializer(), withChain)
    }

    private fun stable(json: String): String = ChainCheck.stableStringify(Json.parseToJsonElement(json))

    @Test
    fun chainMatchesHashVectors() {
        val vectors = vectors()
        assertEquals(3, vectors.size)
        val familyId = vectors.first().getValue("row").jsonObject.text("family_id")
        for (vector in vectors) {
            val row = rowOf(vector)
            assertEquals(vector.text("canonical"), ChainCheck.canonicalRow(familyId, row), "canonical text of seq ${row.seq}")
            assertEquals(vector.text("hash"), ChainCheck.chainHash(vector.text("prev_hash"), familyId, row), "hash of seq ${row.seq}")
        }
        assertNull(ChainCheck.firstBrokenSeq(familyId, vectors.map(::rowOf)))
    }

    @Test
    fun genesisIsSixtyFourZeros() = assertEquals("0".repeat(64), ChainCheck.GENESIS_HASH)

    @Test
    fun demoFeedChainIsIntact() {
        assertEquals(13, demo.events.size)
        assertNull(ChainCheck.firstBrokenSeq(demo.family.id, demo.events))
    }

    @Test
    fun editedRowIsDetected() {
        val edited = demo.events.map { if (it.seq == 4) it.copy(summary_en = "Medicine taken: Sugar ki dawai") else it }
        assertEquals(4, ChainCheck.firstBrokenSeq(demo.family.id, edited))

        val a = demo.events[2]
        val b = demo.events[7]
        val swapped = demo.events.map {
            when (it.seq) {
                a.seq -> it.copy(prev_hash = b.prev_hash)
                b.seq -> it.copy(prev_hash = a.prev_hash)
                else -> it
            }
        }
        assertNotNull(ChainCheck.firstBrokenSeq(demo.family.id, swapped))
    }

    @Test
    fun deletedMovedOrRepricedEventsAndAnotherFamilyAreDetected() {
        val id = demo.family.id
        // Row 6 no longer links to the row before it once row 5 is gone.
        assertEquals(6, ChainCheck.firstBrokenSeq(id, demo.events.filter { it.seq != 5 }))
        val repriced = demo.events.map { if (it.seq == 11) it.copy(payload = JsonObject(it.payload + ("amount_inr" to JsonPrimitive(12)))) else it }
        assertEquals(11, ChainCheck.firstBrokenSeq(id, repriced))
        val moved = demo.events.map { if (it.seq == 13) it.copy(task_id = "t1") else it }
        assertEquals(13, ChainCheck.firstBrokenSeq(id, moved))
        val retimed = demo.events.map { if (it.seq == 2) it.copy(client_ts = "2026-11-28T08:01:41.508+05:30") else it }
        assertEquals(2, ChainCheck.firstBrokenSeq(id, retimed))
        assertEquals(1, ChainCheck.firstBrokenSeq("another-family", demo.events))
    }

    @Test
    fun aPageMayStartMidChainButSeqOneMustStartAtGenesis() {
        val id = demo.family.id
        assertNull(ChainCheck.firstBrokenSeq(id, demo.events.drop(5)))
        assertNull(ChainCheck.firstBrokenSeq(id, emptyList()))
        val first = demo.events.first()
        val otherPrev = "f".repeat(64)
        val forged = first.copy(prev_hash = otherPrev, hash = ChainCheck.chainHash(otherPrev, id, first))
        assertEquals(1, ChainCheck.firstBrokenSeq(id, listOf(forged)))
    }

    @Test
    fun stableStringifySortsKeysAtEveryDepthAndKeepsArrayOrder() {
        assertEquals("""{"a":1500,"b":[3,1,{"x":1,"y":2}],"c":{"y":null,"z":true}}""", stable("""{"c":{"z":true,"y":null},"b":[3,1,{"y":2,"x":1}],"a":1500.0}"""))
        // UTF-16 code unit order, as JavaScript's sort(): "B" < "a" < "é", and a surrogate pair before U+FF01.
        assertEquals("{\"B\":1,\"a\":2,\"é\":3}", stable("{\"é\":3,\"a\":2,\"B\":1}"))
        assertEquals("{\"😀\":2,\"！\":1}", stable("""{"！":1,"😀":2}"""))
        assertEquals("{}", stable("{}"))
    }

    @Test
    fun numbersComeOutAsJavaScriptWritesThem() {
        assertEquals(
            "[0.1,1000,0,0.000001,1e-7,1e+21,100000000000000000000,123456789012345680,1.5,-2.5e-8,5e-324,1.7976931348623157e+308,95]",
            stable("[0.10, 1E3, -0, 0.000001, 1e-7, 1e21, 1e20, 123456789012345678, 1.50, -2.5e-8, 4.9e-324, 1.7976931348623157e308, 95]"),
        )
        assertEquals("[null]", stable("[1e400]"))
    }

    @Test
    fun stringsAreEscapedAsJavaScriptEscapesThem() {
        // Quote, backslash and the short escapes; other control characters as lowercase \u00xx; "/" and
        // U+2028 stay as they are; a lone surrogate is escaped and a pair is kept.
        assertEquals(
            "[\"a\\\"b\\\\c\\n\\r\\t\\b\\f\\u0001\\u001f/ é₹\"]",
            stable("""["a\"b\\c\n\r\t\b\f\u0001\u001F/ é₹"]"""),
        )
        assertEquals("""["\ud800x","\udc00"]""", stable("""["\ud800x","\uDC00"]"""))
        assertEquals("[\"😀\"]", stable("""["😀"]"""))
    }

    @Test
    fun bundledDemoFeedMatchesTheContract() {
        assertEquals(Json.parseToJsonElement(fixtureText("family-feed.response.demo")), Json.parseToJsonElement(DemoFeed.JSON))
        val report = DemoFeed.report()
        assertTrue(report.contains("13 events"), report)
        assertTrue(report.contains("nothing was changed"), report)
        assertTrue(report.contains("changed after it was written (event 4)"), report)
    }
}
