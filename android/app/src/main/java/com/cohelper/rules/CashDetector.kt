package com.cohelper.rules

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot

/** Whether the screen pays by cash: Cash for rides, Cash on Delivery for orders (plan > Global Constraints > Money). */
object CashDetector {

    /** A node that names cash as the payment method. */
    val CASH = Regex("(?i)^(cash|cash on delivery|pay on delivery|cod|नकद)$")

    /** A node that names any other payment method. */
    val OTHER_METHOD = Regex("(?i)^(upi|card|wallet|paytm|phonepe|gpay|google pay)$")

    /**
     * True when a cash node is selected or checked, or when cash nodes exist and no node names any
     * other method (the screen shows only the chosen method, as Uber's payment row does).
     */
    fun cashSelected(s: ScreenSnapshot): Boolean {
        val cash = s.nodes.filter { names(CASH, it) }
        if (cash.any { it.selected || it.checked == true }) return true
        return cash.isNotEmpty() && s.nodes.none { names(OTHER_METHOD, it) }
    }

    private fun names(pattern: Regex, node: ScreenNode): Boolean =
        pattern.containsMatchIn(node.text.trim()) || pattern.containsMatchIn(node.desc.trim())
}
