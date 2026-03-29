package com.phuocpham.pdspyseaitalkshow.ui.screen.episodes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.phuocpham.pdspyseaitalkshow.data.model.UiState
import com.phuocpham.pdspyseaitalkshow.ui.component.CommentSection
import com.phuocpham.pdspyseaitalkshow.ui.component.TalkShowOutput
import com.phuocpham.pdspyseaitalkshow.viewmodel.AuthViewModel
import com.phuocpham.pdspyseaitalkshow.viewmodel.EpisodeViewModel
import com.phuocpham.pdspyseaitalkshow.viewmodel.FeedViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeDetailScreen(
    episodeId: String,
    onBack: () -> Unit,
    episodeViewModel: EpisodeViewModel = hiltViewModel(),
    feedViewModel: FeedViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    LaunchedEffect(episodeId) {
        episodeViewModel.loadEpisodeById(episodeId)
        feedViewModel.loadComments(episodeId)
    }

    val episodeState by episodeViewModel.currentEpisode.collectAsState()
    val commentsState by feedViewModel.comments.collectAsState()
    val currentUser = authViewModel.currentUser

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chi tiết tập", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        }
    ) { padding ->
        when (val state = episodeState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Text(state.message, modifier = Modifier.align(Alignment.Center))
                }
            }
            is UiState.Success -> {
                val episode = state.data
                val isOwner = currentUser?.id == episode.userId

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header info
                    Text(
                        text = episode.topic,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        episode.mood?.let { SuggestionChip(onClick = {}, label = { Text(it) }) }
                        episode.tags.take(4).forEach { tag ->
                            SuggestionChip(onClick = {}, label = { Text("#${tag.name}") })
                        }
                    }

                    // Public toggle (owner only)
                    if (isOwner) {
                        Card {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Hiển thị công khai", fontWeight = FontWeight.Medium)
                                    Text(
                                        if (episode.isPublic) "Mọi người có thể xem" else "Chỉ bạn có thể xem",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = episode.isPublic,
                                    onCheckedChange = { isPublic ->
                                        episodeViewModel.togglePublic(episode.id, isPublic)
                                    }
                                )
                            }
                        }
                    }

                    // Talk show content
                    TalkShowOutput(content = episode.generatedContent)

                    // Comments (only for public episodes)
                    if (episode.isPublic) {
                        HorizontalDivider()
                        val comments = (commentsState as? UiState.Success)?.data ?: emptyList()
                        currentUser?.id?.let { userId ->
                            CommentSection(
                                comments = comments,
                                currentUserId = userId,
                                onAddComment = { content ->
                                    feedViewModel.addComment(episodeId, content)
                                },
                                onDeleteComment = { commentId ->
                                    feedViewModel.deleteComment(commentId, episodeId)
                                }
                            )
                        }
                    }
                }
            }
            else -> {}
        }
    }
}
