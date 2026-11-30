package com.cohelper.core.json

import kotlinx.serialization.json.Json

/**
 * The one Json instance for every contract type (requests, responses, fixtures, slots).
 *
 * - `classDiscriminator = "type"`: AgentAction variants are named by their "type" field.
 * - `explicitNulls` and `encodeDefaults`: every property is written, nulls included, as the schemas require.
 * - `ignoreUnknownKeys`: a newer server may add fields without breaking an older app.
 */
val ContractJson: Json = Json {
    classDiscriminator = "type"
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = true
}
