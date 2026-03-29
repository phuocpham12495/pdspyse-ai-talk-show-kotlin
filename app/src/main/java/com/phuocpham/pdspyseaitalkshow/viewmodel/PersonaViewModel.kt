package com.phuocpham.pdspyseaitalkshow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phuocpham.pdspyseaitalkshow.data.model.Persona
import com.phuocpham.pdspyseaitalkshow.data.model.PersonalityTraits
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.data.repository.PersonaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PersonaViewModel @Inject constructor(
    private val personaRepository: PersonaRepository
) : ViewModel() {

    private val _personas = MutableStateFlow<UiState<List<Persona>>>(UiState.Idle)
    val personas: StateFlow<UiState<List<Persona>>> = _personas.asStateFlow()

    private val _actionState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val actionState: StateFlow<UiState<Unit>> = _actionState.asStateFlow()

    init {
        loadPersonas()
    }

    fun loadPersonas() {
        viewModelScope.launch {
            _personas.value = UiState.Loading
            val result = personaRepository.getPersonas()
            _personas.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Tải nhân vật thất bại") }
            )
        }
    }

    fun createPersona(name: String, description: String, keywords: List<String>) {
        viewModelScope.launch {
            _actionState.value = UiState.Loading
            val traits = PersonalityTraits(description = description, keywords = keywords)
            val result = personaRepository.createPersona(name, traits)
            _actionState.value = result.fold(
                onSuccess = {
                    loadPersonas()
                    UiState.Success(Unit)
                },
                onFailure = { UiState.Error(it.message ?: "Tạo nhân vật thất bại") }
            )
        }
    }

    fun updatePersona(id: String, name: String, description: String, keywords: List<String>) {
        viewModelScope.launch {
            _actionState.value = UiState.Loading
            val traits = PersonalityTraits(description = description, keywords = keywords)
            val result = personaRepository.updatePersona(id, name, traits)
            _actionState.value = result.fold(
                onSuccess = {
                    loadPersonas()
                    UiState.Success(Unit)
                },
                onFailure = { UiState.Error(it.message ?: "Cập nhật nhân vật thất bại") }
            )
        }
    }

    fun deletePersona(id: String) {
        viewModelScope.launch {
            personaRepository.deletePersona(id)
            loadPersonas()
        }
    }

    fun clearActionState() {
        _actionState.value = UiState.Idle
    }
}
