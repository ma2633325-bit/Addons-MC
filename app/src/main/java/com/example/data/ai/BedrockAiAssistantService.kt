package com.example.data.ai

import android.util.Log
import com.example.data.model.AddonCategory
import com.example.data.model.PackageFormat
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "BedrockAiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedAddonListing(
    val title: String,
    val tagline: String,
    val description: String,
    val recommendedVersion: String
)

/**
 * Gemini API service powered by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Uses `gemini-4-hydrogen` (ThinkingLevel.LOW) with automatic split-timeout failover
 * to `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL) on transient errors or timeouts.
 */
class BedrockAiAssistantService {

    private val assistantSystemInstruction: Content by lazy {
        content {
            text(
                """
                Eres el Asistente IA experto de BedrockHub, especializado exclusivamente en addons,
                mods, packs de comportamiento (Behavior Packs), packs de recursos/texturas (Resource Packs),
                shaders y mundos (.mcpack, .mcaddon y .mcworld) para Minecraft Bedrock Edition en Android.
                Responde siempre en español claro, útil y conciso.
                Ayuda a los jugadores a:
                - Recomendar ideas o tipos de addons según su estilo de juego (supervivencia, criaturas, muebles, shaders, mundos).
                - Solucionar errores al importar o activar addons en Minecraft Bedrock (activar funciones experimentales,
                  activar tanto el Pack de Comportamiento como el Pack de Recursos, orden de carga, conflictos de UUID o versión).
                - Ayudar a creadores a redactar buenas fichas, guías de activación y conceptos de addons para Bedrock.
                No inventes enlaces externos de descarga.
                """.trimIndent()
            )
        }
    }

    private val listingSystemInstruction: Content by lazy {
        content {
            text(
                """
                Eres un redactor experto en fichas de addons y mods para Minecraft Bedrock Edition en español.
                Genera textos atractivos, claros y realistas para publicar en la comunidad de BedrockHub,
                respetando estrictamente el esquema JSON solicitado.
                """.trimIndent()
            )
        }
    }

    private val listingSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Título llamativo del addon Bedrock (máx. 60 caracteres)"),
                "tagline" to Schema.string(description = "Resumen corto de una línea (máx. 120 caracteres)"),
                "description" to Schema.string(
                    description = "Descripción clara en español con características principales y pasos rápidos para activarlo en Minecraft Bedrock (máx. 900 caracteres)"
                ),
                "recommendedVersion" to Schema.string(description = "Versión recomendada de Minecraft Bedrock, ej. 1.21.50+")
            )
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = assistantSystemInstruction
        )

    private fun createListingModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = listingSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = listingSystemInstruction
        )

    private val primaryChatModel by lazy {
        createChatModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    private val primaryListingModel by lazy {
        createListingModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackListingModel by lazy {
        createListingModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Multi-turn streaming chat with Minecraft Bedrock context and split-timeout failover.
     */
    suspend fun streamChatReply(
        history: List<Content>,
        userPrompt: String,
        catalogContext: String,
        onChunk: (accumulatedText: String) -> Unit
    ): String {
        val enrichedPrompt = if (history.isEmpty() && catalogContext.isNotBlank()) {
            "Contexto actual de addons disponibles en BedrockHub: $catalogContext\n\nPregunta del usuario: $userPrompt"
        } else {
            userPrompt
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    /**
     * Structured JSON generator for creator addon listings using Schema.obj + generateContentStream.
     */
    suspend fun generateAddonListing(
        seedTitle: String,
        fileName: String?,
        currentDescription: String,
        category: AddonCategory,
        format: PackageFormat,
        bedrockVersion: String
    ): GeneratedAddonListing {
        val prompt = buildString {
            appendLine("Genera una ficha profesional en español para publicar este addon de Minecraft Bedrock:")
            appendLine("- Título inicial o tema: ${seedTitle.ifBlank { fileName ?: "Addon personalizado para Minecraft Bedrock" }}")
            if (!fileName.isNullOrBlank()) appendLine("- Nombre de archivo: $fileName")
            appendLine("- Formato Bedrock: ${format.extension} (${format.badgeLabel})")
            appendLine("- Categoría: ${category.label}")
            appendLine("- Versión Bedrock indicada: ${bedrockVersion.ifBlank { "1.21.50+" }}")
            if (currentDescription.isNotBlank()) {
                appendLine("- Notas actuales del creador: $currentDescription")
            }
            appendLine("Devuelve título claro, resumen breve, descripción completa con pasos de activación en Bedrock y versión recomendada.")
        }

        val rawJson = runWithFallback(primaryListingModel, fallbackListingModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini no devolvió contenido para la ficha.")
        }

        val json = JSONObject(rawJson)
        return GeneratedAddonListing(
            title = json.optString("title", seedTitle).trim().take(80),
            tagline = json.optString("tagline", "").trim().take(140),
            description = json.optString("description", currentDescription).trim().take(1500),
            recommendedVersion = json.optString("recommendedVersion", bedrockVersion.ifBlank { "1.21.50+" })
                .trim()
                .take(24)
        )
    }
}
