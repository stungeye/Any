package com.stungeye.any

import android.app.Application
import com.stungeye.any.apps.AppGrantsStore
import com.stungeye.any.apps.AppImporter
import com.stungeye.any.apps.AppInstaller
import com.stungeye.any.apps.AppStore
import com.stungeye.any.apps.AppSync
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.apps.FileAppStore
import com.stungeye.any.apps.FileSharedRepo
import com.stungeye.any.apps.GitHubRepo
import com.stungeye.any.apps.SampleApps
import com.stungeye.any.apps.SharedRepo
import com.stungeye.any.generator.Generator
import com.stungeye.any.runtime.AppDataWiper
import com.stungeye.any.runtime.BridgeHttp
import com.stungeye.any.runtime.NetworkLock
import com.stungeye.any.runtime.WebViewNetworkLock
import com.stungeye.llm.Llm
import java.io.File
import okhttp3.OkHttpClient

class AnyApplication : Application() {
    /** The only one in the process, because it caches what it reads. */
    val llm: Llm by lazy { Llm(this) }

    private val appFiles by lazy { FileAppStore(File(filesDir, "apps")) }

    val apps: AppStore
        get() = appFiles

    val appGrants: AppGrantsStore
        get() = appFiles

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

    private val appInstaller by lazy { AppInstaller(apps) }

    val appImporter: AppImporter by lazy { AppImporter(appInstaller, OkHttpClient()) }

    val sharedRepo: SharedRepo by lazy {
        FileSharedRepo(File(filesDir, "shared-repo.txt"), llm.secrets)
    }

    val appSync: AppSync by lazy { AppSync(sharedRepo, GitHubRepo(), apps, appInstaller) }

    val generator: Generator by lazy { Generator(llm.client, apps, assetReader) }

    /** One for every app, so its connections are pooled. */
    val bridgeHttp: BridgeHttp by lazy { BridgeHttp() }

    val appDataWiper: AppDataWiper by lazy { AppDataWiper(this, assetReader) }

    /** The only one in the process, because WebView's proxy is set once for the whole process. */
    val networkLock: NetworkLock = WebViewNetworkLock()
}
