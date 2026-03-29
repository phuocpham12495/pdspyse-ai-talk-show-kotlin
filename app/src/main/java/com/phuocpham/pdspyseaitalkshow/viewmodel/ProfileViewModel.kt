package com.phuocpham.pdspyseaitalkshow.viewmodel

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.data.model.UserProfile
import com.phuocpham.pdspyseaitalkshow.data.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val _profile = MutableStateFlow<UiState<UserProfile>>(UiState.Idle)
    val profile: StateFlow<UiState<UserProfile>> = _profile.asStateFlow()

    private val _updateState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val updateState: StateFlow<UiState<Unit>> = _updateState.asStateFlow()

    init {
        loadProfile()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _profile.value = UiState.Loading
            val result = profileRepository.getProfile()
            _profile.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Tải hồ sơ thất bại") }
            )
        }
    }

    fun updateProfile(dateOfBirth: String?) {
        viewModelScope.launch {
            _updateState.value = UiState.Loading
            val result = profileRepository.updateProfile(dateOfBirth)
            _updateState.value = result.fold(
                onSuccess = {
                    loadProfile()
                    UiState.Success(Unit)
                },
                onFailure = { UiState.Error(it.message ?: "Cập nhật hồ sơ thất bại") }
            )
        }
    }

    fun uploadAvatar(uri: Uri, contentResolver: ContentResolver) {
        viewModelScope.launch {
            _updateState.value = UiState.Loading
            try {
                val mimeType = contentResolver.getType(uri) ?: "image/jpeg"
                val inputStream = contentResolver.openInputStream(uri) ?: return@launch
                val uploadResult = profileRepository.uploadAvatar(inputStream, mimeType)
                uploadResult.onSuccess { url ->
                    profileRepository.updateAvatarUrl(url)
                    loadProfile()
                    _updateState.value = UiState.Success(Unit)
                }.onFailure {
                    _updateState.value = UiState.Error(it.message ?: "Upload ảnh thất bại")
                }
            } catch (e: Exception) {
                _updateState.value = UiState.Error(e.message ?: "Upload ảnh thất bại")
            }
        }
    }

    fun clearUpdateState() {
        _updateState.value = UiState.Idle
    }
}
