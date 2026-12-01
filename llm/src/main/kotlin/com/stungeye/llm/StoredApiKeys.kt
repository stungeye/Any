package com.stungeye.llm

/** Ties each key to its provider's saved host. */
internal class StoredApiKeys(
    private val settings: FileLlmSettings,
    private val vault: KeyVault,
) : ApiKeys {

    override suspend fun save(providerId: ProviderId, key: String) {
        require(key.isNotBlank()) { "The key is blank." }
        settings.withProvider(providerId) { provider ->
            val host = requireNotNull(provider?.host) { "The key's provider is not saved." }
            vault.write(providerId, host, key)
        }
    }

    override suspend fun delete(providerId: ProviderId) =
        settings.withProvider(providerId) { vault.delete(providerId) }

    override suspend fun has(providerId: ProviderId): Boolean =
        settings.withProvider(providerId) { provider ->
            val host = provider?.host
            host != null && vault.read(providerId, host) != null
        }
}
