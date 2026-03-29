package com.phuocpham.pdspyseaitalkshow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phuocpham.pdspyseaitalkshow.data.model.Comment
import com.phuocpham.pdspyseaitalkshow.data.model.Episode
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.data.repository.FeedRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val feedRepository: FeedRepository
) : ViewModel() {

    private val _feed = MutableStateFlow<UiState<List<Episode>>>(UiState.Idle)
    val feed: StateFlow<UiState<List<Episode>>> = _feed.asStateFlow()

    private val _comments = MutableStateFlow<UiState<List<Comment>>>(UiState.Idle)
    val comments: StateFlow<UiState<List<Comment>>> = _comments.asStateFlow()

    private val _likedEpisodes = MutableStateFlow<Set<String>>(emptySet())
    val likedEpisodes: StateFlow<Set<String>> = _likedEpisodes.asStateFlow()

    private var currentPage = 0

    init {
        loadFeed()
    }

    fun loadFeed(refresh: Boolean = false) {
        viewModelScope.launch {
            if (refresh) currentPage = 0
            _feed.value = UiState.Loading
            val result = feedRepository.getPublicFeed(currentPage)
            _feed.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Tải bảng tin thất bại") }
            )
        }
    }

    fun toggleLike(episodeId: String) {
        viewModelScope.launch {
            val result = feedRepository.toggleLike(episodeId)
            result.onSuccess { isLiked ->
                _likedEpisodes.update { current ->
                    if (isLiked) current + episodeId else current - episodeId
                }
                _feed.update { state ->
                    if (state is UiState.Success) {
                        UiState.Success(state.data.map { ep ->
                            if (ep.id == episodeId) {
                                ep.copy(
                                    likeCount = if (isLiked) ep.likeCount + 1 else maxOf(0, ep.likeCount - 1),
                                    isLikedByMe = isLiked
                                )
                            } else ep
                        })
                    } else state
                }
            }
        }
    }

    fun loadComments(episodeId: String) {
        viewModelScope.launch {
            _comments.value = UiState.Loading
            val result = feedRepository.getComments(episodeId)
            _comments.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Tải bình luận thất bại") }
            )
        }
    }

    fun addComment(episodeId: String, content: String) {
        viewModelScope.launch {
            feedRepository.addComment(episodeId, content)
            loadComments(episodeId)
        }
    }

    fun deleteComment(commentId: String, episodeId: String) {
        viewModelScope.launch {
            feedRepository.deleteComment(commentId)
            loadComments(episodeId)
        }
    }
}
