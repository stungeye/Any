package com.stungeye.any

import android.app.Application
import com.stungeye.llm.Llm

class AnyApplication : Application() {
    /** The only one in the process, because it caches what it reads. */
    val llm: Llm by lazy { Llm(this) }
}
