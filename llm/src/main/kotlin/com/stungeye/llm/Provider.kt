package com.stungeye.llm

import java.net.URI
import java.util.UUID
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@JvmInline
@Serializable
public value class ProviderId(public val value: String) {
    public companion object {
        public fun random(): ProviderId = ProviderId(UUID.randomUUID().toString())
    }
}

public enum class ProviderType {
    OPENAI_COMPATIBLE,
    OPENROUTER,
    CLAUDE,
    OPENAI,
    GEMINI;

    /** The efforts a saved model of this type may have, lowest first after model default. */
    public val effortChoices: List<Effort>
        get() =
            when (this) {
                OPENAI_COMPATIBLE,
                OPENROUTER,
                OPENAI -> Effort.entries
                CLAUDE -> Effort.entries - setOf(Effort.NONE, Effort.MINIMAL)
                GEMINI -> Effort.entries - setOf(Effort.NONE, Effort.MAX)
            }
}

@Serializable
public data class Provider(
    val id: ProviderId,
    val name: String,
    val type: ProviderType,
    val baseUrl: String,
) {
    /**
     * The host as OkHttp, which makes the calls, reads it: lower case, and an IPv6 address has no
     * brackets. Null only if [problems] would reject the base URL.
     */
    internal val host: String?
        get() = baseUrl.toHttpUrlOrNull()?.host

    /** Where a call to [path], under the base URL, goes. Null if OkHttp cannot read it. */
    internal fun callUrl(path: String): HttpUrl? = "${baseUrl.trimEnd('/')}/$path".toHttpUrlOrNull()

    /** Why this provider may not be saved. Empty if it may. */
    public fun problems(): Set<ProviderProblem> =
        setOfNotNull(
            ProviderProblem.NAME_EMPTY.takeIf { name.isBlank() },
            baseUrlProblem(baseUrl),
        )
}

public enum class ProviderProblem {
    NAME_EMPTY,
    BASE_URL_EMPTY,
    BASE_URL_NOT_HTTPS,

    /** Starts with https://, but a call could not use it: no host, a bad port, or a space. */
    BASE_URL_UNUSABLE,

    /**
     * A user name, query, or fragment. They can hold secrets, and the settings file is plain text.
     */
    BASE_URL_HAS_EXTRAS,
}

private fun baseUrlProblem(baseUrl: String): ProviderProblem? {
    if (baseUrl.isBlank()) return ProviderProblem.BASE_URL_EMPTY
    if (!baseUrl.startsWith("https://", ignoreCase = true)) {
        return ProviderProblem.BASE_URL_NOT_HTTPS
    }
    val uri = runCatching { URI(baseUrl) }.getOrNull()
    val authority = uri?.rawAuthority ?: return ProviderProblem.BASE_URL_UNUSABLE
    if ('@' in authority || uri.rawQuery != null || uri.rawFragment != null) {
        return ProviderProblem.BASE_URL_HAS_EXTRAS
    }
    // URI checks the text. OkHttp, which makes the calls, decides the host and the port: it rejects
    // port 0, and reads a host with an underscore that URI does not.
    if (baseUrl.toHttpUrlOrNull() == null) return ProviderProblem.BASE_URL_UNUSABLE
    return null
}
