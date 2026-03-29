package com.phuocpham.pdspyseaitalkshow.ui.screen.feed

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.ui.component.EpisodeCard
import com.phuocpham.pdspyseaitalkshow.viewmodel.FeedViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    onEpisodeClick: (String) -> Unit,
    viewModel: FeedViewModel = hiltViewModel()
) {
    val feedState by viewModel.feed.collectAsState()
    val likedEpisodes by viewModel.likedEpisodes.collectAsState()
    val clipboard = LocalClipboardManager.current
    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            snackbarMessage = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🌍 Cộng đồng", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { viewModel.loadFeed(refresh = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val state = feedState) {
                is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                is UiState.Error -> {
                    Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { viewModel.loadFeed() }) { Text("Thử lại") }
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("📭", style = MaterialTheme.typography.displayLarge)
                            Spacer(Modifier.height(8.dp))
                            Text("Chưa có bài đăng công khai nào", style = MaterialTheme.typography.titleMedium)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.data, key = { it.id }) { episode ->
                                EpisodeCard(
                                    episode = episode,
                                    isLiked = episode.id in likedEpisodes,
                                    showSocialActions = true,
                                    onLike = { viewModel.toggleLike(episode.id) },
                                    onComment = { onEpisodeClick(episode.id) },
                                    onShare = {
                                        clipboard.setText(AnnotatedString("Xem talk show \"${episode.topic}\" trên Pdspyse AI Talk Show!"))
                                        snackbarMessage = "Đã sao chép liên kết!"
                                    },
                                    onClick = { onEpisodeClick(episode.id) }
                                )
                            }
                        }
                    }
                }
                else -> {}
            }
        }
    }
}
