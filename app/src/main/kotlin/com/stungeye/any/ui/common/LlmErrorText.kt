package com.stungeye.any.ui.common

import androidx.annotation.StringRes
import com.stungeye.any.R
import com.stungeye.llm.LlmError

/** What to tell the user when a call to a model fails with this error. */
val LlmError.message: Int
    @StringRes
    get() =
        when (this) {
            LlmError.NO_KEY -> R.string.llm_error_no_key
            LlmError.BAD_KEY -> R.string.llm_error_bad_key
            LlmError.RATE_LIMIT -> R.string.llm_error_rate_limit
            LlmError.OFFLINE -> R.string.llm_error_offline
            LlmError.TIMEOUT -> R.string.llm_error_timeout
            LlmError.REJECTED -> R.string.llm_error_rejected
            LlmError.OUT_OF_TOKENS -> R.string.llm_error_out_of_tokens
            LlmError.OTHER -> R.string.llm_error_other
        }
