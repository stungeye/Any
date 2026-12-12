package com.stungeye.llm

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers

/** The one way in. Create one per process, because it caches what it reads. */
public class Llm(context: Context) {
    private val vault = EncryptedKeyFiles(File(context.noBackupFilesDir, "llm"), KeystoreCipher())
    private val fileSettings = FileLlmSettings(File(context.filesDir, "llm"), vault, Dispatchers.IO)

    public val settings: LlmSettings = fileSettings

    public val keys: ApiKeys = StoredApiKeys(fileSettings, vault)

    /** The caller's own, such as a token for another service. */
    public val secrets: Secrets =
        StoredSecrets(
            EncryptedKeyFiles(
                File(context.noBackupFilesDir, "llm-secrets"),
                KeystoreCipher(),
                aliasPrefix = "com.stungeye.llm.secret.",
            ),
            Dispatchers.IO,
        )

    public val client: LlmClient =
        HttpLlmClient(fileSettings, vault, llmHttpClient(), Dispatchers.IO)
}
