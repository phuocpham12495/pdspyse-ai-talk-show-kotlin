package com.phuocpham.pdspyseaitalkshow.ui.screen.generator

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.phuocpham.pdspyseaitalkshow.data.model.*
import com.phuocpham.pdspyseaitalkshow.ui.component.TalkShowOutput
import com.phuocpham.pdspyseaitalkshow.viewmodel.GeneratorViewModel
import com.phuocpham.pdspyseaitalkshow.viewmodel.PersonaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneratorScreen(
    viewModel: GeneratorViewModel = hiltViewModel(),
    personaViewModel: PersonaViewModel = hiltViewModel()
) {
    val topic by viewModel.topic.collectAsState()
    val selectedTone by viewModel.selectedTone.collectAsState()
    val selectedLength by viewModel.selectedLength.collectAsState()
    val selectedPersonas by viewModel.selectedPersonas.collectAsState()
    val generateState by viewModel.generateState.collectAsState()
    val saveState by viewModel.saveState.collectAsState()
    val personas by personaViewModel.personas.collectAsState()

    var showSaveDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(saveState) {
        if (saveState is UiState.Success) {
            showSaveDialog = false
            Toast.makeText(context, "Đã lưu talk show thành công!", Toast.LENGTH_SHORT).show()
            viewModel.clearSaveState()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Text("🎙️ Tạo Talk Show", fontWeight = FontWeight.Bold)
            })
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
            // Topic input
            OutlinedTextField(
                value = topic,
                onValueChange = { viewModel.topic.value = it },
                label = { Text("Chủ đề") },
                placeholder = { Text("Ví dụ: Tương lai của AI trong giáo dục") },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                maxLines = 3
            )

            // Tone selector
            Column {
                Text("Phong cách", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToneLevel.entries.forEach { tone ->
                        FilterChip(
                            selected = selectedTone == tone,
                            onClick = { viewModel.selectedTone.value = tone },
                            label = { Text(tone.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            // Length selector
            Column {
                Text("Độ dài", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConversationLength.entries.forEach { length ->
                        FilterChip(
                            selected = selectedLength == length,
                            onClick = { viewModel.selectedLength.value = length },
                            label = { Text(length.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            // Persona selector
            Column {
                Text("Nhân vật tham gia", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                when (val state = personas) {
                    is UiState.Success -> {
                        state.data.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { persona ->
                                    val isSelected = selectedPersonas.contains(persona)
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            viewModel.selectedPersonas.value =
                                                if (isSelected) selectedPersonas - persona
                                                else selectedPersonas + persona
                                        },
                                        label = { Text(persona.name, style = MaterialTheme.typography.labelMedium) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    else -> {}
                }
            }

            // Error
            if (generateState is UiState.Error) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        text = (generateState as UiState.Error).message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.reset() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Đặt lại")
                }
                Button(
                    onClick = { viewModel.generate() },
                    modifier = Modifier.weight(2f),
                    enabled = generateState !is UiState.Loading
                ) {
                    if (generateState is UiState.Loading) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Đang tạo...")
                    } else {
                        Text("✨ Tạo nội dung")
                    }
                }
            }

            // Output
            if (generateState is UiState.Success) {
                val content = (generateState as UiState.Success<GeneratedContent>).data
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = { showSaveDialog = true }) {
                        Text("💾 Lưu tập")
                    }
                }
                TalkShowOutput(content = content)
            }
        }
    }

    val saveError = (saveState as? UiState.Error)?.message

    // Save dialog
    if (showSaveDialog) {
        SaveEpisodeDialog(
            onDismiss = { showSaveDialog = false; viewModel.clearSaveState() },
            onSave = { mood, tags, isPublic ->
                viewModel.saveEpisode(mood, tags, isPublic)
            },
            isSaving = saveState is UiState.Loading,
            saveError = saveError
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveEpisodeDialog(
    onDismiss: () -> Unit,
    onSave: (mood: String, tags: List<String>, isPublic: Boolean) -> Unit,
    isSaving: Boolean,
    saveError: String? = null
) {
    var selectedMood by remember { mutableStateOf(Mood.CASUAL) }
    var selectedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isPublic by remember { mutableStateOf(false) }

    var moodExpanded by remember { mutableStateOf(false) }
    var tagsExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lưu Talk Show") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Mood dropdown
                Column {
                    Text("Tâm trạng", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    ExposedDropdownMenuBox(
                        expanded = moodExpanded,
                        onExpandedChange = { moodExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedMood.label,
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            shape = MaterialTheme.shapes.medium
                        )
                        ExposedDropdownMenu(
                            expanded = moodExpanded,
                            onDismissRequest = { moodExpanded = false }
                        ) {
                            Mood.entries.forEach { mood ->
                                DropdownMenuItem(
                                    text = { Text(mood.label) },
                                    onClick = {
                                        selectedMood = mood
                                        moodExpanded = false
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                )
                            }
                        }
                    }
                }

                // Tags multi-select dropdown
                Column {
                    Text("Tags", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    ExposedDropdownMenuBox(
                        expanded = tagsExpanded,
                        onExpandedChange = { tagsExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = if (selectedTags.isEmpty()) "Chọn tags..." else selectedTags.joinToString(", "),
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            shape = MaterialTheme.shapes.medium
                        )
                        ExposedDropdownMenu(
                            expanded = tagsExpanded,
                            onDismissRequest = { tagsExpanded = false }
                        ) {
                            PREDEFINED_TAGS.forEach { tag ->
                                val isSelected = tag in selectedTags
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = null
                                            )
                                            Text(tag)
                                        }
                                    },
                                    onClick = {
                                        selectedTags = if (isSelected) selectedTags - tag else selectedTags + tag
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                )
                            }
                        }
                    }
                }

                // Public toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Công khai", modifier = Modifier.weight(1f))
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }

                // Error message
                if (saveError != null) {
                    Text(
                        text = saveError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedMood.value, selectedTags.toList(), isPublic) },
                enabled = !isSaving
            ) {
                if (isSaving) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
