package com.stungeye.llm

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers

/** The one way in. Create one per process, because it caches what it reads. */
public class Llm(context: Context) {
    public val settings: LlmSettings =
        FileLlmSettings(File(context.filesDir, "llm"), Dispatchers.IO)
}
