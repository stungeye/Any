package com.stungeye.any.ui.model

import androidx.annotation.StringRes
import com.stungeye.any.R
import com.stungeye.llm.Effort

val Effort.label: Int
    @StringRes
    get() =
        when (this) {
            Effort.MODEL_DEFAULT -> R.string.effort_model_default
            Effort.NONE -> R.string.effort_none
            Effort.MINIMAL -> R.string.effort_minimal
            Effort.LOW -> R.string.effort_low
            Effort.MEDIUM -> R.string.effort_medium
            Effort.HIGH -> R.string.effort_high
            Effort.XHIGH -> R.string.effort_xhigh
            Effort.MAX -> R.string.effort_max
        }
