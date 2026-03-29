package com.phuocpham.pdspyseaitalkshow.data.repository

import com.phuocpham.pdspyseaitalkshow.data.model.Comment
import com.phuocpham.pdspyseaitalkshow.data.model.Episode
import com.phuocpham.pdspyseaitalkshow.data.model.EpisodeTagRow
import com.phuocpham.pdspyseaitalkshow.data.model.Like
import com.phuocpham.pdspyseaitalkshow.data.model.Tag
import com.phuocpham.pdspyseaitalkshow.data.model.UserProfile
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

class FeedRepository @Inject constructor(
    private val client: SupabaseClient
) {
    private val userId get() = client.auth.currentUserOrNull()?.id ?: error("Not authenticated")

    suspend fun getPublicFeed(page: Int = 0, pageSize: Int = 10): Result<List<Episode>> = runCatching {
        val episodes = client.postgrest["episodes"]
            .select {
                filter { eq("is_public", true) }
                order("created_at", Order.DESCENDING)
                range(from = (page * pageSize).toLong(), to = ((page + 1) * pageSize - 1).toLong())
            }
            .decodeList<Episode>()

        if (episodes.isEmpty()) return@runCatching episodes

        val episodeIds = episodes.map { it.id }
        val userIds = episodes.map { it.userId }.distinct()

        // Tags
        val episodeTags = client.postgrest["episode_tags"]
            .select { filter { isIn("episode_id", episodeIds) } }
            .decodeList<EpisodeTagRow>()
        val tagIds = episodeTags.map { it.tagId }.distinct()
        val tagMap: Map<String, Tag> = if (tagIds.isNotEmpty()) {
            client.postgrest["tags"]
                .select { filter { isIn("id", tagIds) } }
                .decodeList<Tag>()
                .associateBy { it.id }
        } else emptyMap()
        val tagsByEpisode = episodeTags.groupBy { it.episodeId }
            .mapValues { (_, rows) -> rows.mapNotNull { tagMap[it.tagId] } }

        // Likes
        val allLikes = client.postgrest["likes"]
            .select { filter { isIn("episode_id", episodeIds) } }
            .decodeList<Like>()
        val likeCountByEpisode = allLikes.groupBy { it.episodeId }.mapValues { it.value.size }
        val myLikedEpisodes = allLikes.filter { it.userId == userId }.map { it.episodeId }.toSet()

        // Comment counts
        val allComments = client.postgrest["comments"]
            .select { filter { isIn("episode_id", episodeIds) } }
            .decodeList<Comment>()
        val commentCountByEpisode = allComments.groupBy { it.episodeId }.mapValues { it.value.size }

        // Authors
        val authorMap: Map<String, UserProfile> = client.postgrest["users"]
            .select { filter { isIn("id", userIds) } }
            .decodeList<UserProfile>()
            .associateBy { it.id }

        episodes.map { ep ->
            ep.copy(
                tags = tagsByEpisode[ep.id] ?: emptyList(),
                likeCount = likeCountByEpisode[ep.id] ?: 0,
                commentCount = commentCountByEpisode[ep.id] ?: 0,
                isLikedByMe = ep.id in myLikedEpisodes,
                author = authorMap[ep.userId]
            )
        }
    }

    suspend fun toggleLike(episodeId: String): Result<Boolean> = runCatching {
        val existing = try {
            client.postgrest["likes"]
                .select { filter { eq("episode_id", episodeId); eq("user_id", userId) } }
                .decodeSingleOrNull<Like>()
        } catch (e: Exception) { null }

        if (existing != null) {
            client.postgrest["likes"].delete {
                filter { eq("id", existing.id) }
            }
            false
        } else {
            val data = buildJsonObject {
                put("episode_id", episodeId)
                put("user_id", userId)
            }
            client.postgrest["likes"].insert(data)
            true
        }
    }

    suspend fun getLikeCount(episodeId: String): Result<Long> = runCatching {
        client.postgrest["likes"]
            .select { filter { eq("episode_id", episodeId) } }
            .decodeList<Like>()
            .size.toLong()
    }

    suspend fun isLikedByMe(episodeId: String): Result<Boolean> = runCatching {
        val result = client.postgrest["likes"]
            .select { filter { eq("episode_id", episodeId); eq("user_id", userId) } }
            .decodeList<Like>()
        result.isNotEmpty()
    }

    suspend fun getComments(episodeId: String): Result<List<Comment>> = runCatching {
        val comments = client.postgrest["comments"]
            .select {
                filter { eq("episode_id", episodeId) }
                order("created_at", Order.ASCENDING)
            }
            .decodeList<Comment>()
        val userIds = comments.map { it.userId }.distinct()
        val authorMap: Map<String, UserProfile> = if (userIds.isNotEmpty()) {
            client.postgrest["users"]
                .select { filter { isIn("id", userIds) } }
                .decodeList<UserProfile>()
                .associateBy { it.id }
        } else emptyMap()
        comments.map { it.copy(author = authorMap[it.userId]) }
    }

    suspend fun addComment(episodeId: String, content: String): Result<Unit> = runCatching {
        val data = buildJsonObject {
            put("episode_id", episodeId)
            put("user_id", userId)
            put("content", content)
        }
        client.postgrest["comments"].insert(data)
    }

    suspend fun deleteComment(commentId: String): Result<Unit> = runCatching {
        client.postgrest["comments"].delete {
            filter {
                eq("id", commentId)
                eq("user_id", userId)
            }
        }
    }
}
