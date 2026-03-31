package com.phuocpham.pdspyseaitalkshow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phuocpham.pdspyseaitalkshow.data.model.Episode
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.data.repository.EpisodeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EpisodeViewModel @Inject constructor(
    private val episodeRepository: EpisodeRepository
) : ViewModel() {

    private val _episodes = MutableStateFlow<UiState<List<Episode>>>(UiState.Idle)
    val episodes: StateFlow<UiState<List<Episode>>> = _episodes.asStateFlow()

    private val _currentEpisode = MutableStateFlow<UiState<Episode>>(UiState.Idle)
    val currentEpisode: StateFlow<UiState<Episode>> = _currentEpisode.asStateFlow()

    val filterMood = MutableStateFlow<String?>(null)
    val filterTags = MutableStateFlow<List<String>>(emptyList())
    val sortField = MutableStateFlow("created_at")
    val sortAscending = MutableStateFlow(false)

    init {
        loadEpisodes()
    }

    fun loadEpisodes() {
        viewModelScope.launch {
            _episodes.value = UiState.Loading
            val result = episodeRepository.getMyEpisodes()
            _episodes.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Tải tập thất bại") }
            )
        }
    }

    fun loadEpisodeById(id: String) {
        viewModelScope.launch {
            _currentEpisode.value = UiState.Loading
            val result = episodeRepository.getEpisodeById(id)
            _currentEpisode.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Tải tập thất bại") }
            )
        }
    }

    fun togglePublic(id: String, isPublic: Boolean) {
        viewModelScope.launch {
            episodeRepository.togglePublic(id, isPublic)
            // Update currentEpisode immediately so the detail screen reflects the change
            val current = _currentEpisode.value
            if (current is UiState.Success && current.data.id == id) {
                _currentEpisode.value = UiState.Success(current.data.copy(isPublic = isPublic))
            }
            loadEpisodes()
        }
    }

    fun deleteEpisode(id: String) {
        viewModelScope.launch {
            episodeRepository.deleteEpisode(id)
            loadEpisodes()
        }
    }

    fun filteredEpisodes(): List<Episode> {
        val allEpisodes = (_episodes.value as? UiState.Success)?.data ?: return emptyList()
        var filtered = allEpisodes
        val mood = filterMood.value
        if (mood != null) filtered = filtered.filter { it.mood == mood }
        val tags = filterTags.value
        if (tags.isNotEmpty()) filtered = filtered.filter { ep ->
            ep.tags.any { it.name in tags }
        }
        filtered = if (sortField.value == "topic") {
            if (sortAscending.value) filtered.sortedBy { it.topic }
            else filtered.sortedByDescending { it.topic }
        } else {
            if (sortAscending.value) filtered.sortedBy { it.createdAt }
            else filtered.sortedByDescending { it.createdAt }
        }
        return filtered
    }
}
