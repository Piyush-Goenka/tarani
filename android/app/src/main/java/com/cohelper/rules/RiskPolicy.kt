package com.cohelper.rules

import com.cohelper.core.model.Risk
import com.cohelper.core.ports.BlockReason

/** How serious a blocked action is for the family log (plan > Decisions 9). Only HIGH sends a push alert. */
object RiskPolicy {

    fun forBlock(reason: BlockReason): Risk = when (reason) {
        BlockReason.PAYMENT_SCREEN, BlockReason.BLOCKED_APP, BlockReason.BLOCKED_URL, BlockReason.OVER_CAP -> Risk.HIGH
        BlockReason.CASH_NOT_SELECTED, BlockReason.SENSITIVE_FIELD -> Risk.LOW
        BlockReason.REHEARSAL_STOP, BlockReason.STOPPED, BlockReason.STEP_LIMIT -> Risk.NONE
    }
}
