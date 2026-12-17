package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.BedrockAiAssistantService
import com.example.data.ai.GeneratedAddonListing
import com.example.data.model.AddonCategory
import com.example.data.model.PackageFormat
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val AI_VM_TAG = "BedrockAiViewModel"

data class AiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String
)

sealed interface AiChatStreamState {
    data object Idle : AiChatStreamState
    data object Loading : AiChatStreamState
    data class Streaming(val partialText: String) : AiChatStreamState
    data class Error(val message: String) : AiChatStreamState
}

data class BedrockAiChatUiState(
    val messages: List<AiChatMessage> = emptyList(),
    val streamState: AiChatStreamState = AiChatStreamState.Idle
) {
    val isBusy: Boolean
        get() = streamState is AiChatStreamState.Loading || streamState is AiChatStreamState.Streaming
}

sealed interface AddonAiDraftUiState {
    data object Idle : AddonAiDraftUiState
    data object Loading : AddonAiDraftUiState
    data class Success(val draft: GeneratedAddonListing) : AddonAiDraftUiState
    data class Error(val message: String) : AddonAiDraftUiState
}

class BedrockAiViewModel(
    private val aiService: BedrockAiAssistantService = BedrockAiAssistantService()
) : ViewModel() {

    private val conversationHistory = mutableListOf<Content>()
    private var nextMessageId = 1L

    private val _chatState = MutableStateFlow(BedrockAiChatUiState())
    val chatState: StateFlow<BedrockAiChatUiState> = _chatState.asStateFlow()

    private val _listingDraftState = MutableStateFlow<AddonAiDraftUiState>(AddonAiDraftUiState.Idle)
    val listingDraftState: StateFlow<AddonAiDraftUiState> = _listingDraftState.asStateFlow()

    fun sendChatPrompt(rawPrompt: String, catalogSummary: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _chatState.value.isBusy) return

        val userMsg = AiChatMessage(id = nextMessageId++, isUser = true, text = prompt)
        _chatState.value = _chatState.value.copy(
            messages = _chatState.value.messages + userMsg,
            streamState = AiChatStreamState.Loading
        )

        viewModelScope.launch {
            try {
                val reply = aiService.streamChatReply(
                    history = conversationHistory.toList(),
                    userPrompt = prompt,
                    catalogContext = catalogSummary,
                    onChunk = { accumulated ->
                        _chatState.value = _chatState.value.copy(
                            streamState = AiChatStreamState.Streaming(accumulated)
                        )
                    }
                )

                if (reply.isNotBlank()) {
                    conversationHistory.add(content("user") { text(prompt) })
                    conversationHistory.add(content("model") { text(reply) })
                    val modelMsg = AiChatMessage(id = nextMessageId++, isUser = false, text = reply)
                    _chatState.value = _chatState.value.copy(
                        messages = _chatState.value.messages + modelMsg,
                        streamState = AiChatStreamState.Idle
                    )
                } else {
                    _chatState.value = _chatState.value.copy(
                        streamState = AiChatStreamState.Error("Gemini devolvió una respuesta vacía. Intenta de nuevo.")
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_VM_TAG, "Gemini chat timed out after fallback", e)
                _chatState.value = _chatState.value.copy(
                    streamState = AiChatStreamState.Error(
                        "La consulta tardó demasiado. Intenta nuevamente en unos segundos."
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Gemini chat request failed", e)
                _chatState.value = _chatState.value.copy(
                    streamState = AiChatStreamState.Error(
                        e.localizedMessage ?: "No se pudo conectar con Gemini."
                    )
                )
            }
        }
    }

    fun clearChatHistory() {
        if (_chatState.value.isBusy) return
        conversationHistory.clear()
        _chatState.value = BedrockAiChatUiState()
    }

    fun dismissChatError() {
        if (_chatState.value.streamState is AiChatStreamState.Error) {
            _chatState.value = _chatState.value.copy(streamState = AiChatStreamState.Idle)
        }
    }

    fun generateAddonListingDraft(
        seedTitle: String,
        fileName: String?,
        currentDescription: String,
        category: AddonCategory,
        format: PackageFormat,
        bedrockVersion: String
    ) {
        if (_listingDraftState.value is AddonAiDraftUiState.Loading) return

        _listingDraftState.value = AddonAiDraftUiState.Loading
        viewModelScope.launch {
            try {
                val generated = aiService.generateAddonListing(
                    seedTitle = seedTitle,
                    fileName = fileName,
                    currentDescription = currentDescription,
                    category = category,
                    format = format,
                    bedrockVersion = bedrockVersion
                )
                _listingDraftState.value = AddonAiDraftUiState.Success(generated)
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_VM_TAG, "Gemini addon listing generation timed out", e)
                _listingDraftState.value = AddonAiDraftUiState.Error(
                    "La generación con IA tardó demasiado. Intenta de nuevo."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Gemini addon listing generation failed", e)
                _listingDraftState.value = AddonAiDraftUiState.Error(
                    e.localizedMessage ?: "No se pudo generar la descripción con Gemini."
                )
            }
        }
    }

    fun consumeListingDraft() {
        _listingDraftState.value = AddonAiDraftUiState.Idle
    }
}
