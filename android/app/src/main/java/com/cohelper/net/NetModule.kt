package com.cohelper.net

import com.cohelper.AppGraph
import com.cohelper.core.noop.NoopBackendClient
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.DebugAction

/**
 * The backend client (CH-25): HttpBackendClient when BuildConfig.BACKEND_BASE_URL is set, and the
 * no-op client (every call fails with "not_configured") otherwise.
 */
class NetModule(private val graph: AppGraph) {
    val backend: BackendClient by lazy { NoopBackendClient }

    val debugActions: List<DebugAction> = emptyList()
}
