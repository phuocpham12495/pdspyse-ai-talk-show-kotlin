package com.phuocpham.pdspyseaitalkshow.data.repository

import com.phuocpham.pdspyseaitalkshow.data.model.Episode
import com.phuocpham.pdspyseaitalkshow.data.model.EpisodeTagRow
import com.phuocpham.pdspyseaitalkshow.data.model.GeneratedContent
import com.phuocpham.pdspyseaitalkshow.data.model.Tag
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import javax.inject.Inject

class EpisodeRepository @Inject constructor(
    private val client: SupabaseClient
) {
    private val userId get() = client.auth.currentUserOrNull()?.id ?: error("Not authenticated")

    suspend fun getMyEpisodes(): Result<List<Episode>> = runCatching {
        val episodes = client.postgrest["episodes"]
            .select {
                filter { eq("user_id", userId) }
                order("created_at", Order.DESCENDING)
            }
            .decodeList<Episode>()
        val tagsByEpisode = fetchTagsForEpisodes(episodes.map { it.id })
        episodes.map { it.copy(tags = tagsByEpisode[it.id] ?: emptyList()) }
    }

    suspend fun getEpisodeById(id: String): Result<Episode> = runCatching {
        val episode = client.postgrest["episodes"]
            .select { filter { eq("id", id) } }
            .decodeSingle<Episode>()
        val tagsByEpisode = fetchTagsForEpisodes(listOf(id))
        episode.copy(tags = tagsByEpisode[id] ?: emptyList())
    }

    private suspend fun fetchTagsForEpisodes(episodeIds: List<String>): Map<String, List<Tag>> {
        if (episodeIds.isEmpty()) return emptyMap()
        val episodeTags = client.postgrest["episode_tags"]
            .select { filter { isIn("episode_id", episodeIds) } }
            .decodeList<EpisodeTagRow>()
        val tagIds = episodeTags.map { it.tagId }.distinct()
        if (tagIds.isEmpty()) return emptyMap()
        val tags = client.postgrest["tags"]
            .select { filter { isIn("id", tagIds) } }
            .decodeList<Tag>()
        val tagMap = tags.associateBy { it.id }
        return episodeTags.groupBy { it.episodeId }
            .mapValues { (_, rows) -> rows.mapNotNull { tagMap[it.tagId] } }
    }

    suspend fun saveEpisode(
        topic: String,
        toneLevel: String,
        conversationLength: String,
        generatedContent: GeneratedContent,
        mood: String,
        tagNames: List<String>,
        isPublic: Boolean
    ): Result<Episode> = runCatching {
        // Insert episode
        val episodeData = buildJsonObject {
            put("user_id", userId)
            put("topic", topic)
            put("tone_level", toneLevel)
            put("conversation_length", conversationLength)
            put("generated_content", Json.encodeToJsonElement(generatedContent))
            put("mood", mood)
            put("is_public", isPublic)
        }
        client.postgrest["episodes"].insert(episodeData)
        val episode = client.postgrest["episodes"]
            .select {
                filter { eq("user_id", userId) }
                order("created_at", Order.DESCENDING)
                limit(1)
            }
            .decodeList<Episode>()
            .first()

        // Handle tags
        for (tagName in tagNames) {
            val existing = client.postgrest["tags"]
                .select { filter { eq("name", tagName) } }
                .decodeList<Tag>()
                .firstOrNull()
            val tag = existing ?: run {
                val tagData = buildJsonObject { put("name", tagName) }
                client.postgrest["tags"].insert(tagData)
                client.postgrest["tags"]
                    .select { filter { eq("name", tagName) } }
                    .decodeList<Tag>()
                    .first()
            }
            val episodeTagData = buildJsonObject {
                put("episode_id", episode.id)
                put("tag_id", tag.id)
            }
            client.postgrest["episode_tags"].insert(episodeTagData)
        }
        episode
    }

    suspend fun togglePublic(id: String, isPublic: Boolean): Result<Unit> = runCatching {
        val updates = buildJsonObject { put("is_public", isPublic) }
        client.postgrest["episodes"].update(updates) {
            filter {
                eq("id", id)
                eq("user_id", userId)
            }
        }
    }

    suspend fun deleteEpisode(id: String): Result<Unit> = runCatching {
        client.postgrest["episodes"].delete {
            filter {
                eq("id", id)
                eq("user_id", userId)
            }
        }
    }
}
