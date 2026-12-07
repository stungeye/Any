package com.stungeye.any.testing

import com.stungeye.any.apps.App
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppInfo
import com.stungeye.any.apps.TokenCounts
import kotlin.time.Instant

fun testApp(
    id: String = "a1",
    name: String = "Tally",
    description: String = "Count things with one tap.",
    sourceUrl: String? = null,
    html: String = "<main><button>0</button></main>",
    spec: String? = null,
    tokens: TokenCounts? = null,
) =
    App(
        AppInfo(
            formatVersion = 1,
            name = name,
            description = description,
            id = AppId(id),
            created = Instant.parse("2026-12-01T10:00:00Z"),
            updated = Instant.parse("2026-12-02T11:30:00Z"),
            shellVersion = 1,
            sourceUrl = sourceUrl,
            tokens = tokens,
        ),
        html,
        spec,
    )
