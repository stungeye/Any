package com.stungeye.any

import android.app.Application
import com.stungeye.any.apps.AppStore
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.apps.FileAppStore
import com.stungeye.any.apps.SampleApps
import com.stungeye.any.runtime.AppDataWiper
import com.stungeye.llm.Llm
import java.io.File

class AnyApplication : Application() {
    /** The only one in the process, because it caches what it reads. */
    val llm: Llm by lazy { Llm(this) }

    val apps: AppStore by lazy { FileAppStore(File(filesDir, "apps")) }

    val assetReader = AssetReader { path ->
        assets.open(path).bufferedReader().use { it.readText() }
    }

    val sampleApps: SampleApps by lazy {
        SampleApps(
            store = apps,
            assets = assetReader,
            copiedMarker = File(filesDir, "samples-copied"),
        )
    }

    val appDataWiper: AppDataWiper by lazy { AppDataWiper(this, assetReader) }
}
