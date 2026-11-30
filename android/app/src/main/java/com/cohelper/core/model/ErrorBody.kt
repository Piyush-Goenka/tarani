package com.cohelper.core.model

import kotlinx.serialization.Serializable

// contracts/schemas/error.schema.json: the body of every non-2xx response from the Edge Functions.

@Serializable
data class ErrorBody(
    val error: ErrorDetail,
)

@Serializable
data class ErrorDetail(
    /** bad_request, unauthorized, not_found, provider_error, rate_limited or internal. */
    val code: String,
    val message: String,
)
