package com.stungeye.llm

internal fun testProvider(
    id: String = "p1",
    name: String = "Gemini",
    type: ProviderType = ProviderType.OPENAI_COMPATIBLE,
    baseUrl: String = "https://example.com/v1",
): Provider = Provider(ProviderId(id), name, type, baseUrl)

internal fun testModel(
    id: String = "m1",
    providerId: String = "p1",
    providerModelId: String = "gemini-flash",
    name: String = "Fast",
    effort: Effort = Effort.MODEL_DEFAULT,
    tokenLimit: Int = SavedModel.DEFAULT_TOKEN_LIMIT,
): SavedModel =
    SavedModel(SavedModelId(id), ProviderId(providerId), providerModelId, name, effort, tokenLimit)
