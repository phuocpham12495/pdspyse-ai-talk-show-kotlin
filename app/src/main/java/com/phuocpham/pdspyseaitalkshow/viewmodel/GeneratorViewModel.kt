package com.phuocpham.pdspyseaitalkshow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phuocpham.pdspyseaitalkshow.data.model.ConversationLength
import com.phuocpham.pdspyseaitalkshow.data.model.GeneratedContent
import com.phuocpham.pdspyseaitalkshow.data.model.Persona
import com.phuocpham.pdspyseaitalkshow.data.model.ToneLevel
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.data.repository.EpisodeRepository
import com.phuocpham.pdspyseaitalkshow.data.repository.GeneratorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GeneratorViewModel @Inject constructor(
    private val generatorRepository: GeneratorRepository,
    private val episodeRepository: EpisodeRepository
) : ViewModel() {

    val topic = MutableStateFlow("")
    val selectedTone = MutableStateFlow(ToneLevel.BALANCED)
    val selectedLength = MutableStateFlow(ConversationLength.MEDIUM)
    val selectedPersonas = MutableStateFlow<List<Persona>>(emptyList())

    private val _generateState = MutableStateFlow<UiState<GeneratedContent>>(UiState.Idle)
    val generateState: StateFlow<UiState<GeneratedContent>> = _generateState.asStateFlow()

    private val _saveState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val saveState: StateFlow<UiState<Unit>> = _saveState.asStateFlow()

    fun generate() {
        val currentTopic = topic.value.trim()
        val currentPersonas = selectedPersonas.value
        if (currentTopic.isBlank()) {
            _generateState.value = UiState.Error("Vui lòng nhập chủ đề")
            return
        }
        if (currentPersonas.isEmpty()) {
            _generateState.value = UiState.Error("Vui lòng chọn ít nhất một nhân vật")
            return
        }
        viewModelScope.launch {
            _generateState.value = UiState.Loading
            val result = generatorRepository.generateTalkShow(
                topic = currentTopic,
                toneLevel = selectedTone.value.value,
                conversationLength = selectedLength.value.value,
                personas = currentPersonas
            )
            _generateState.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Tạo nội dung thất bại") }
            )
        }
    }

    fun saveEpisode(mood: String, tags: List<String>, isPublic: Boolean) {
        val content = (_generateState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _saveState.value = UiState.Loading
            val result = episodeRepository.saveEpisode(
                topic = topic.value,
                toneLevel = selectedTone.value.value,
                conversationLength = selectedLength.value.value,
                generatedContent = content,
                mood = mood,
                tagNames = tags,
                isPublic = isPublic
            )
            _saveState.value = result.fold(
                onSuccess = { UiState.Success(Unit) },
                onFailure = { UiState.Error(it.message ?: "Lưu thất bại") }
            )
        }
    }

    fun reset() {
        topic.value = ""
        selectedPersonas.value = emptyList()
        _generateState.value = UiState.Idle
        _saveState.value = UiState.Idle
    }

    fun clearSaveState() {
        _saveState.value = UiState.Idle
    }
}
