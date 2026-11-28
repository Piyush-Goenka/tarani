package com.cohelper.a11y.exec

import com.cohelper.core.model.ScreenNode

/**
 * What identifies a snapshot node on the live screen: its strings as the snapshot holds them ("" when
 * absent; text already cut and blanked by the serializer) and its bounds, [left, top, right, bottom].
 */
data class NodeFingerprint(
    val resId: String,
    val text: String,
    val desc: String,
    val cls: String,
    val bounds: List<Int>,
)

fun ScreenNode.fingerprint(): NodeFingerprint = NodeFingerprint(res_id, text, desc, cls, bounds)
