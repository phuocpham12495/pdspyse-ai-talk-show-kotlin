package com.phuocpham.pdspyseaitalkshow.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ─────────────────────────────────────────────
// Enums
// ─────────────────────────────────────────────

enum class ToneLevel(val value: String, val label: String) {
    LIGHT("light", "Nhẹ nhàng"),
    BALANCED("balanced", "Cân bằng"),
    DEEP_DEBATE("deep debate", "Tranh luận sâu")
}

enum class ConversationLength(val value: String, val label: String) {
    SHORT("short", "Ngắn"),
    MEDIUM("medium", "Vừa"),
    LONG("long", "Dài")
}

enum class Mood(val value: String, val label: String) {
    FUNNY("funny", "Hài hước"),
    SERIOUS("serious", "Nghiêm túc"),
    CONTROVERSIAL("controversial", "Tranh cãi"),
    THOUGHT_PROVOKING("thought-provoking", "Suy nghĩ sâu"),
    CASUAL("casual", "Thông thường")
}

// ─────────────────────────────────────────────
// User / Profile
// ─────────────────────────────────────────────

@Serializable
data class UserProfile(
    val id: String = "",
    val email: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
    @SerialName("app_settings") val appSettings: AppSettings? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class AppSettings(
    val notifications: Boolean = true,
    val theme: String = "light",
    val language: String = "vi"
)

// ─────────────────────────────────────────────
// Persona
// ─────────────────────────────────────────────

@Serializable
data class PersonalityTraits(
    val tone: String = "",
    val style: String = "",
    val description: String = "",
    val keywords: List<String> = emptyList()
)

@Serializable
data class Persona(
    val id: String = "",
    @SerialName("user_id") val userId: String? = null,
    val name: String = "",
    @SerialName("personality_traits") val personalityTraits: PersonalityTraits = PersonalityTraits(),
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null
) {
    val color: Long
        get() = PERSONA_COLORS[name] ?: 0xFF6C5CE7
}

val PERSONA_COLORS = mapOf(
    "Comedian" to 0xFFFFCA28L,
    "Expert" to 0xFF42A5F5L,
    "Host" to 0xFF66BB6AL,
    "Moderator" to 0xFF26C6DAL,
    "Villain" to 0xFFEF5350L
)

val PERSONA_KEYWORD_OPTIONS = listOf(
    "hài hước", "độc ác", "thiên tài", "hỗn loạn", "điềm tĩnh",
    "mỉa mai", "thông minh", "logic", "hung hăng", "triết học"
)

// ─────────────────────────────────────────────
// Episode / Content
// ─────────────────────────────────────────────

@Serializable
data class DialogueLine(
    val speaker: String,
    val text: String
)

@Serializable
data class GeneratedContent(
    val intro: String = "",
    val discussion: List<DialogueLine> = emptyList(),
    val highlights: List<String> = emptyList(),
    val summary: String = ""
)

@Serializable
data class Tag(
    val id: String = "",
    val name: String = ""
)

@Serializable
data class Episode(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    val topic: String = "",
    @SerialName("tone_level") val toneLevel: String = ToneLevel.BALANCED.value,
    @SerialName("conversation_length") val conversationLength: String = ConversationLength.MEDIUM.value,
    @SerialName("generated_content") val generatedContent: GeneratedContent = GeneratedContent(),
    val mood: String? = null,
    @SerialName("is_public") val isPublic: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    // Joined fields
    val tags: List<Tag> = emptyList(),
    val author: UserProfile? = null,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val isLikedByMe: Boolean = false
)

// ─────────────────────────────────────────────
// Comments & Likes
// ─────────────────────────────────────────────

@Serializable
data class Comment(
    val id: String = "",
    @SerialName("episode_id") val episodeId: String = "",
    @SerialName("user_id") val userId: String = "",
    val content: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    val author: UserProfile? = null
)

@Serializable
data class Like(
    val id: String = "",
    @SerialName("episode_id") val episodeId: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("created_at") val createdAt: String? = null
)

// ─────────────────────────────────────────────
// Internal join helpers
// ─────────────────────────────────────────────

@Serializable
data class EpisodeTagRow(
    @SerialName("episode_id") val episodeId: String,
    @SerialName("tag_id") val tagId: String
)

// ─────────────────────────────────────────────
// Request/Response
// ─────────────────────────────────────────────

@Serializable
data class GenerateTalkShowRequest(
    val topic: String,
    @SerialName("tone_level") val toneLevel: String,
    @SerialName("conversation_length") val conversationLength: String,
    val personas: List<PersonaRequest>
)

@Serializable
data class PersonaRequest(
    val name: String,
    val description: String,
    val keywords: List<String>
)

@Serializable
data class SaveEpisodeRequest(
    val topic: String,
    @SerialName("tone_level") val toneLevel: String,
    @SerialName("conversation_length") val conversationLength: String,
    @SerialName("generated_content") val generatedContent: GeneratedContent,
    val mood: String,
    val tags: List<String>,
    @SerialName("is_public") val isPublic: Boolean = false
)

// ─────────────────────────────────────────────
// UI State helpers
// ─────────────────────────────────────────────

sealed class UiState<out T> {
    object Idle : UiState<Nothing>()
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

val PREDEFINED_TAGS = listOf(
    "công nghệ", "tình yêu", "chính trị", "khoa học", "văn hóa",
    "thể thao", "âm nhạc", "phim ảnh", "ẩm thực", "du lịch",
    "kinh doanh", "giáo dục", "sức khỏe", "nghệ thuật", "lịch sử"
)
