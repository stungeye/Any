package com.stungeye.any

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.stungeye.any.ui.theme.AnyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        val app = application as AnyApplication
        val llm = app.llm
        setContent {
            AnyTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    MainNavigation(
                        llm.settings,
                        llm.keys,
                        llm.client,
                        app.apps,
                        app.appGrants,
                        app.sampleApps::copyOnFirstLaunch,
                        app.appDataWiper::wipe,
                        app.appImporter::import,
                        app.appSync::sync,
                        app.bridgeHttp,
                        app.networkLock,
                        app.assetReader,
                        app.generator,
                        app.sharedRepo,
                    )
                }
            }
        }
    }
}
