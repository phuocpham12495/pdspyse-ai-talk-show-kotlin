package com.phuocpham.pdspyseaitalkshow.ui.screen.episodes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.phuocpham.pdspyseaitalkshow.data.model.Mood
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.ui.component.EpisodeCard
import com.phuocpham.pdspyseaitalkshow.viewmodel.EpisodeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeListScreen(
    onEpisodeClick: (String) -> Unit,
    viewModel: EpisodeViewModel = hiltViewModel()
) {
    val episodesState by viewModel.episodes.collectAsState()
    val filterMood by viewModel.filterMood.collectAsState()
    var showFilterSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("📺 Tập của tôi", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        Icon(Icons.Default.FilterList, contentDescription = "Lọc")
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val state = episodesState) {
                is UiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is UiState.Error -> {
                    Text(
                        state.message,
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                is UiState.Success -> {
                    val filtered = viewModel.filteredEpisodes()
                    if (filtered.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("📭", style = MaterialTheme.typography.displayLarge)
                            Spacer(Modifier.height(8.dp))
                            Text("Chưa có tập nào", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Hãy tạo talk show đầu tiên!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.id }) { episode ->
                                var showDeleteDialog by remember { mutableStateOf(false) }
                                EpisodeCard(
                                    episode = episode,
                                    onDelete = { showDeleteDialog = true },
                                    onClick = { onEpisodeClick(episode.id) }
                                )
                                if (showDeleteDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showDeleteDialog = false },
                                        title = { Text("Xóa tập?") },
                                        text = { Text("Hành động này không thể hoàn tác.") },
                                        confirmButton = {
                                            Button(
                                                onClick = {
                                                    viewModel.deleteEpisode(episode.id)
                                                    showDeleteDialog = false
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.error
                                                )
                                            ) { Text("Xóa") }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showDeleteDialog = false }) { Text("Hủy") }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {}
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(modifier = Modifier.padding(16.dp).padding(bottom = 32.dp)) {
                Text("Lọc theo tâm trạng", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = filterMood == null,
                        onClick = { viewModel.filterMood.value = null },
                        label = { Text("Tất cả") }
                    )
                    Mood.entries.forEach { mood ->
                        FilterChip(
                            selected = filterMood == mood.value,
                            onClick = { viewModel.filterMood.value = if (filterMood == mood.value) null else mood.value },
                            label = { Text(mood.label) }
                        )
                    }
                }
            }
        }
    }
}
