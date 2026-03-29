package com.phuocpham.pdspyseaitalkshow.ui.screen.personas

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.phuocpham.pdspyseaitalkshow.data.model.PERSONA_KEYWORD_OPTIONS
import com.phuocpham.pdspyseaitalkshow.data.model.Persona
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.viewmodel.PersonaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonaBuilderScreen(
    personaId: String?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: PersonaViewModel = hiltViewModel()
) {
    val personasState by viewModel.personas.collectAsState()
    val actionState by viewModel.actionState.collectAsState()

    val existingPersona: Persona? = remember(personaId, personasState) {
        if (personaId != null && personasState is UiState.Success) {
            (personasState as UiState.Success).data.find { it.id == personaId }
        } else null
    }

    var name by remember(existingPersona) { mutableStateOf(existingPersona?.name ?: "") }
    var description by remember(existingPersona) {
        mutableStateOf(existingPersona?.personalityTraits?.description ?: "")
    }
    var selectedKeywords by remember(existingPersona) {
        mutableStateOf(existingPersona?.personalityTraits?.keywords?.toSet() ?: emptySet())
    }

    val context = LocalContext.current

    LaunchedEffect(actionState) {
        if (actionState is UiState.Success) {
            val msg = if (personaId == null) "Tạo nhân vật thành công!" else "Cập nhật nhân vật thành công!"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearActionState()
            onSaved()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (personaId == null) "Tạo nhân vật" else "Chỉnh sửa nhân vật",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, null)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (actionState is UiState.Error) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        (actionState as UiState.Error).message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Tên nhân vật") },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                singleLine = true
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Mô tả nhân vật") },
                placeholder = { Text("Ví dụ: Một nhà khoa học thích tranh luận và trích dẫn số liệu") },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                maxLines = 4
            )

            Column {
                Text("Từ khóa tính cách", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                PERSONA_KEYWORD_OPTIONS.chunked(4).forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        row.forEach { keyword ->
                            FilterChip(
                                selected = keyword in selectedKeywords,
                                onClick = {
                                    selectedKeywords = if (keyword in selectedKeywords)
                                        selectedKeywords - keyword else selectedKeywords + keyword
                                },
                                label = { Text(keyword, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (personaId == null) {
                        viewModel.createPersona(name, description, selectedKeywords.toList())
                    } else {
                        viewModel.updatePersona(personaId, name, description, selectedKeywords.toList())
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = name.isNotBlank() && actionState !is UiState.Loading,
                shape = MaterialTheme.shapes.medium
            ) {
                if (actionState is UiState.Loading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (personaId == null) "Tạo nhân vật" else "Lưu thay đổi")
                }
            }
        }
    }
}
