package com.cohelper.fakes

import com.cohelper.core.ports.IdSource

/** Returns "id-1", "id-2", ... in order. Real event ids are UUIDs; tests only need them distinct. */
class FakeIdSource(private val prefix: String = "id-") : IdSource {
    private var n = 0
    val issued = mutableListOf<String>()

    override fun next(): String = "$prefix${++n}".also { issued += it }
}
