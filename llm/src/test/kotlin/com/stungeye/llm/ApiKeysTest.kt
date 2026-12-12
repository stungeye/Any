package com.stungeye.llm

import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.WildcardType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * No method of the public interfaces returns a provider's key. [Secrets] returns the caller's own
 * secrets, and LlmTest proves on a device that it cannot read a key. A new public class, companion,
 * top-level function, or callback is not covered.
 */
class ApiKeysTest {

    @Test
    fun `the methods of ApiKeys are exactly save, delete, and has, and none returns a key`() {
        val expected = listOf("delete: kotlin.Unit", "has: java.lang.Boolean", "save: kotlin.Unit")

        val methods = ApiKeys::class.java.methods
        assertEquals(expected, methods.map { "${kotlinName(it)}: ${kotlinResult(it)}" }.sorted())
    }

    @Test
    fun `Llm offers only the client, settings, keys, and secrets interfaces`() {
        val offered = Llm::class.java.declaredMethods.filter { Modifier.isPublic(it.modifiers) }

        assertEquals(
            listOf(
                "getClient" to LlmClient::class.java,
                "getKeys" to ApiKeys::class.java,
                "getSecrets" to Secrets::class.java,
                "getSettings" to LlmSettings::class.java,
            ),
            offered.map { it.name to it.returnType }.sortedBy { it.first },
        )
    }

    @Test
    fun `LlmSettings returns only snapshots`() {
        val (getters, changes) =
            LlmSettings::class.java.methods.partition { it.parameterCount == 0 }

        assertEquals(
            listOf("kotlinx.coroutines.flow.Flow<com.stungeye.llm.SettingsSnapshot>"),
            getters.map { it.genericReturnType.typeName },
        )
        assertEquals(setOf("kotlin.Unit"), changes.map { kotlinResult(it) }.toSet())
    }

    @Test
    fun `LlmClient returns only events`() {
        assertEquals(
            listOf("stream: kotlinx.coroutines.flow.Flow<com.stungeye.llm.LlmEvent>"),
            LlmClient::class.java.methods.map { "${it.name}: ${it.genericReturnType.typeName}" },
        )
    }

    /** Kotlin adds a suffix to the name, because the parameter is a value class. */
    private fun kotlinName(method: Method) = method.name.substringBefore('-')

    /** A suspend function returns its result through its last parameter, a Continuation. */
    private fun kotlinResult(method: Method): String {
        val continuation = method.genericParameterTypes.last() as ParameterizedType
        val result = continuation.actualTypeArguments.single() as WildcardType
        return result.lowerBounds.single().typeName
    }
}
