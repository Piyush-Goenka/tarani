package com.cohelper.family

import com.cohelper.core.model.ActionRow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.security.MessageDigest

/**
 * A Kotlin port of contracts/ts/hash.ts, so the family app checks the log's hash chain exactly as
 * log-action (CH-34) builds it and the web dashboard (CH-40) checks it. The format is frozen.
 *
 * The hashed text must match JavaScript byte for byte, so strings and numbers are written as
 * JSON.stringify writes them (1500, never 1500.0, and the same escapes), and object keys sort at every
 * depth by UTF-16 code units, as `Object.keys(o).sort()` does. The oracles are
 * contracts/fixtures/hash-vectors.json and family-feed.response.demo.json (ChainCheckTest).
 */
object ChainCheck {
    /** prev_hash of the row with seq 1: "0" repeated 64 times. */
    const val GENESIS_HASH: String = "0000000000000000000000000000000000000000000000000000000000000000"

    /** JSON text with object keys sorted at every depth and no whitespace (hash.ts stableStringify). */
    fun stableStringify(value: JsonElement): String = StringBuilder().also { appendStable(it, value) }.toString()

    /**
     * The exact text hashed for a row: a JSON array of family_id, seq, event_id, task_id ("" for null),
     * kind, risk, summary_en, summary_parent ("" for null), parent_language, the stableStringified payload
     * (embedded as a string, so it is escaped twice), client_ts and server_ts.
     */
    fun canonicalRow(familyId: String, row: ActionRow): String {
        val strings = listOf(
            row.event_id, row.task_id ?: "", row.kind.code, row.risk.code, row.summary_en,
            row.summary_parent ?: "", row.parent_language.code, stableStringify(row.payload), row.client_ts, row.server_ts,
        )
        val out = StringBuilder("[")
        appendJsString(out, familyId)
        out.append(',').append(row.seq) // a whole number: JavaScript writes it without a fraction
        for (text in strings) {
            out.append(',')
            appendJsString(out, text)
        }
        return out.append(']').toString()
    }

    /** Lowercase hex SHA-256 of the UTF-8 bytes of prev + "|" + canonicalRow. */
    fun chainHash(prev: String, familyId: String, row: ActionRow): String {
        val digest = MessageDigest.getInstance("SHA-256").digest((prev + "|" + canonicalRow(familyId, row)).toByteArray(Charsets.UTF_8))
        val hex = CharArray(digest.size * 2)
        digest.forEachIndexed { i, byte ->
            val v = byte.toInt() and 0xff
            hex[2 * i] = HEX[v ushr 4]
            hex[2 * i + 1] = HEX[v and 0x0f]
        }
        return String(hex)
    }

    /**
     * hash.ts verifyChain over [rows], ascending by seq. A row is bad when its hash is not chainHash of it,
     * when its prev_hash is not the previous row's hash, or when it has seq 1 and a prev_hash other than
     * [GENESIS_HASH]. The first row may start mid-chain (a later feed page). Returns the seq of the first
     * bad row, or null when the chain is intact (an empty list is intact).
     */
    fun firstBrokenSeq(familyId: String, rows: List<ActionRow>): Int? {
        rows.forEachIndexed { i, row ->
            val linked = i == 0 || row.prev_hash == rows[i - 1].hash
            val rooted = row.seq != 1 || row.prev_hash == GENESIS_HASH
            if (!linked || !rooted || chainHash(row.prev_hash, familyId, row) != row.hash) return row.seq
        }
        return null
    }

    private val HEX = "0123456789abcdef".toCharArray()

    private fun appendStable(out: StringBuilder, value: JsonElement) {
        when (value) {
            is JsonNull -> out.append("null")
            is JsonPrimitive -> appendPrimitive(out, value)
            is JsonArray -> {
                out.append('[')
                value.forEachIndexed { i, item ->
                    if (i > 0) out.append(',')
                    appendStable(out, item)
                }
                out.append(']')
            }
            is JsonObject -> {
                out.append('{')
                // String order is UTF-16 code unit order, the same as JavaScript's default sort().
                value.keys.sorted().forEachIndexed { i, key ->
                    if (i > 0) out.append(',')
                    appendJsString(out, key)
                    out.append(':')
                    appendStable(out, value.getValue(key))
                }
                out.append('}')
            }
        }
    }

    private fun appendPrimitive(out: StringBuilder, value: JsonPrimitive) {
        val content = value.content
        when {
            value.isString -> appendJsString(out, content)
            content == "true" || content == "false" || content == "null" -> out.append(content)
            else -> out.append(jsNumber(content))
        }
    }

    /** JSON.stringify of a JavaScript string: the short escapes, \u00xx below a space, and lone surrogates escaped. */
    private fun appendJsString(out: StringBuilder, text: String) {
        out.append('"')
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\b' -> out.append("\\b")
                c == '\u000C' -> out.append("\\f")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' -> out.append("\\u00").append(HEX[c.code ushr 4]).append(HEX[c.code and 0x0f])
                c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> {
                    out.append(c).append(text[i + 1])
                    i++
                }
                c.isSurrogate() -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> out.append(c)
            }
            i++
        }
        out.append('"')
    }

    private val SMALL_INTEGER = Regex("-?(0|[1-9][0-9]{0,14})")

    /**
     * A JSON number literal as JavaScript writes it after JSON.parse: whole numbers below 10^21 in full,
     * the shortest digits that read back as the same double, exponents as "1e+21" and "1e-7", -0 as 0,
     * and a literal too large for a double as null.
     */
    internal fun jsNumber(literal: String): String {
        // Up to 15 digits every whole number is a double exactly, and JavaScript writes it as it stands.
        if (SMALL_INTEGER.matches(literal)) return if (literal == "-0") "0" else literal
        val number = literal.toDoubleOrNull() ?: return literal
        return jsNumber(number)
    }

    /** ECMAScript Number::toString(x) in base 10, for a JSON value. */
    internal fun jsNumber(x: Double): String {
        if (x.isNaN() || x.isInfinite()) return "null"
        if (x == 0.0) return "0"
        val magnitude = Math.abs(x)
        val stripped = shortestDecimal(magnitude).stripTrailingZeros()
        val digits = stripped.unscaledValue().toString()
        val k = digits.length
        val n = k - stripped.scale()
        val text = when {
            n in k..21 -> digits + "0".repeat(n - k)
            n in 1..21 -> digits.substring(0, n) + "." + digits.substring(n)
            n in -5..0 -> "0." + "0".repeat(-n) + digits
            else -> {
                val exponent = n - 1
                val sign = if (exponent > 0) "+" else "-"
                val mantissa = if (k == 1) digits else digits.substring(0, 1) + "." + digits.substring(1)
                mantissa + "e" + sign + Math.abs(exponent)
            }
        }
        return if (x < 0) "-$text" else text
    }

    /**
     * The decimal with the fewest significant digits that reads back as [magnitude] (positive and finite);
     * of those, the closest to it, with ties going to an even last digit, as the ECMAScript spec says.
     */
    private fun shortestDecimal(magnitude: Double): BigDecimal {
        val exact = BigDecimal(magnitude)
        for (precision in 1..17) {
            val nearest = exact.round(MathContext(precision, RoundingMode.HALF_EVEN))
            val unit = nearest.ulp()
            // At a power of two the double's rounding interval is lopsided, so the neighbour on the wider
            // side can read back as the number when the nearest decimal does not.
            val fits = listOf(nearest, nearest.subtract(unit), nearest.add(unit))
                .filter { it.signum() > 0 && it.toString().toDouble() == magnitude }
            val best = fits.minWithOrNull(compareBy<BigDecimal> { it.subtract(exact).abs() }.thenBy { it.unscaledValue().testBit(0) })
            if (best != null) return best
        }
        return exact.round(MathContext(17, RoundingMode.HALF_EVEN))
    }
}
