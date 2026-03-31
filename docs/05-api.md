# Tài Liệu API & Endpoints

**Vai trò:** Người Viết Kỹ Thuật
**Định dạng:** OpenAPI-style reference + Kotlin SDK examples
**Dấu thời gian:** 2026-03-30

---

## Tổng quan

Ứng dụng sử dụng 2 nguồn API:

| Nguồn | Mô tả | Cách gọi |
|-------|-------|---------|
| **Supabase REST API** | Auth, CRUD tất cả bảng, Storage | Supabase Kotlin SDK v3.1.4 |
| **Gemini REST API** | Tạo nội dung talk show AI | `HttpURLConnection` trực tiếp |

> Lưu ý: Supabase Edge Function (`functions-kt`) **không được sử dụng** trong codebase hiện tại. Gemini được gọi trực tiếp từ client.

**Supabase Base URL:** `https://tvearuykhzwtbpzzomvr.supabase.co`
**Gemini Base URL:** `https://generativelanguage.googleapis.com/v1beta`

---

## Authentication Headers

Mọi request Supabase tự động có headers từ SDK:
```
Authorization: Bearer <JWT_ACCESS_TOKEN>
apikey: <SUPABASE_ANON_KEY>
Content-Type: application/json
```

JWT token được quản lý tự động bởi `Auth` plugin của Supabase SDK sau khi đăng nhập.

---

## 1. Auth API

### POST /auth/v1/token?grant_type=password
**Mục đích:** Đăng nhập email/password

**Kotlin (SDK):**
```kotlin
// AuthRepository.signIn()
client.auth.signInWith(Email) {
    this.email = email
    this.password = password
}
// Lấy user hiện tại sau khi đăng nhập
val user = client.auth.currentUserOrNull()
```

**Response (tự động quản lý bởi SDK):**
```json
{
  "access_token": "eyJ...",
  "refresh_token": "...",
  "expires_in": 3600,
  "user": {
    "id": "uuid",
    "email": "user@example.com",
    "created_at": "2026-01-01T00:00:00Z"
  }
}
```

**Mã lỗi:**
| Code | Mô tả | Xử lý trong app |
|------|-------|-----------------|
| 200 | Thành công | `UiState.Success` → navigate to Generator |
| 400 | Invalid credentials | `UiState.Error("Email hoặc mật khẩu không đúng")` |
| 422 | Validation error (email format) | `UiState.Error(message)` |

---

### POST /auth/v1/signup
**Mục đích:** Đăng ký tài khoản mới

**Kotlin (SDK):**
```kotlin
// AuthRepository.signUp()
client.auth.signUpWith(Email) {
    this.email = email
    this.password = password
}
```

**Hành vi sau đăng ký:**
- Supabase trigger `on_auth_user_created` tự động tạo 1 profile + 5 personas mặc định
- App hiển thị thông báo thành công, điều hướng đến `LoginScreen`

---

### POST /auth/v1/logout
**Kotlin (SDK):**
```kotlin
// AuthRepository.signOut()
client.auth.signOut()
```

---

## 2. Profiles API

### GET /rest/v1/profiles?user_id=eq.{userId}
**Mục đích:** Lấy profile của người dùng hiện tại

**Kotlin:**
```kotlin
// ProfileRepository.getProfile()
client.postgrest["profiles"]
    .select { filter { eq("user_id", userId) } }
    .decodeSingle<UserProfile>()
```

**Response schema:**
```json
{
  "id": "uuid",
  "user_id": "uuid",
  "avatar_url": "https://tvearuykhzwtbpzzomvr.supabase.co/storage/v1/object/public/avatars/uuid/avatar.jpg",
  "display_name": "Nguyễn Văn A",
  "date_of_birth": "1990-01-01",
  "app_settings": {
    "notifications": true,
    "theme": "light",
    "language": "vi"
  },
  "created_at": "2026-01-01T00:00:00Z",
  "updated_at": "2026-01-01T00:00:00Z"
}
```

**Kotlin model:**
```kotlin
@Serializable
data class UserProfile(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("avatar_url") val avatarUrl: String?,
    @SerialName("display_name") val displayName: String?,
    @SerialName("date_of_birth") val dateOfBirth: String?,
    @SerialName("app_settings") val appSettings: AppSettings?
)
```

**Lưu ý UI:** `ProfileScreen` không hiển thị `id` trong AccountInfoCard. Chỉ email, display_name, date_of_birth được hiển thị.

---

### PATCH /rest/v1/profiles?user_id=eq.{userId}
**Mục đích:** Cập nhật thông tin profile

**Kotlin:**
```kotlin
// ProfileRepository.updateProfile()
client.postgrest["profiles"]
    .update({
        set("display_name", displayName)
        set("date_of_birth", dateOfBirth)
    }) { filter { eq("user_id", userId) } }
```

**Request body:**
```json
{
  "display_name": "Tên mới",
  "date_of_birth": "1990-05-15"
}
```

> `date_of_birth` được chọn qua `DatePickerDialog` (Material3) trong `ProfileScreen` — không nhập tay.

---

## 3. Personas API

### GET /rest/v1/personas?or=(user_id.eq.{userId},is_default.eq.true)
**Mục đích:** Lấy danh sách nhân vật (của user + default toàn cục)

**Kotlin:**
```kotlin
// PersonaRepository.getPersonas()
client.postgrest["personas"]
    .select { filter { or { eq("user_id", userId); eq("is_default", true) } } }
    .decodeList<Persona>()
```

**Response schema (một item):**
```json
{
  "id": "uuid",
  "user_id": "uuid",
  "name": "Comedian",
  "personality_traits": {
    "tone": "humorous",
    "style": "comedic",
    "description": "Diễn viên hài thích kể chuyện cười",
    "keywords": ["hài hước", "thông minh", "sáng tạo"]
  },
  "is_default": true,
  "created_at": "2026-01-01T00:00:00Z"
}
```

**Kotlin model:**
```kotlin
@Serializable
data class Persona(
    val id: String,
    @SerialName("user_id") val userId: String?,
    val name: String,
    @SerialName("personality_traits") val personalityTraits: PersonalityTraits,
    @SerialName("is_default") val isDefault: Boolean,
    @SerialName("created_at") val createdAt: String?
)

@Serializable
data class PersonalityTraits(
    val tone: String? = null,
    val style: String? = null,
    val description: String? = null,
    val keywords: List<String> = emptyList()
)
```

---

### POST /rest/v1/personas
**Mục đích:** Tạo nhân vật mới

**Kotlin (insert-then-fetch pattern):**
```kotlin
// PersonaRepository.createPersona()
// 1. Insert
client.postgrest["personas"].insert(
    mapOf(
        "user_id" to userId,
        "name" to name,
        "personality_traits" to traits,
        "is_default" to false
    )
)
// 2. Fetch lại bản ghi mới nhất
val created = client.postgrest["personas"]
    .select { filter { eq("user_id", userId); order("created_at", Order.DESCENDING); limit(1) } }
    .decodeSingle<Persona>()
return Result.success(created)
```

> Không dùng `decodeSingle` trực tiếp sau `insert` — xem ADR-003 để biết lý do.

---

### PATCH /rest/v1/personas?id=eq.{id}&user_id=eq.{userId}
**Mục đích:** Cập nhật nhân vật (chỉ nhân vật của user, không thể sửa default)

---

### DELETE /rest/v1/personas?id=eq.{id}&user_id=eq.{userId}&is_default=eq.false
**Mục đích:** Xóa nhân vật tùy chỉnh (lọc `is_default=false` để bảo vệ nhân vật mặc định)

---

## 4. Episodes API

### GET /rest/v1/episodes?user_id=eq.{userId}&order=created_at.desc
**Mục đích:** Lấy danh sách tập của user, mới nhất trước

**Kotlin:**
```kotlin
// EpisodeRepository.getEpisodes()
client.postgrest["episodes"]
    .select { filter { eq("user_id", userId) }; order("created_at", Order.DESCENDING) }
    .decodeList<Episode>()
```

**Response schema (một item):**
```json
{
  "id": "uuid",
  "user_id": "uuid",
  "topic": "Tương lai AI trong giáo dục",
  "tone_level": "balanced",
  "conversation_length": "medium",
  "generated_content": {
    "intro": "Chào mừng đến với buổi talk show...",
    "discussion": [
      {"speaker": "Host", "text": "Hôm nay chúng ta sẽ..."},
      {"speaker": "Expert", "text": "Theo nghiên cứu mới nhất..."}
    ],
    "highlights": ["Điểm thú vị 1", "Điểm thú vị 2"],
    "summary": "Tóm lại buổi hôm nay..."
  },
  "mood": "serious",
  "is_public": false,
  "created_at": "2026-01-01T00:00:00Z",
  "updated_at": "2026-01-01T00:00:00Z"
}
```

**Kotlin models:**
```kotlin
@Serializable
data class Episode(
    val id: String,
    @SerialName("user_id") val userId: String,
    val topic: String,
    @SerialName("tone_level") val toneLevel: String,
    @SerialName("conversation_length") val conversationLength: String,
    @SerialName("generated_content") val generatedContent: GeneratedContent,
    val mood: String?,
    @SerialName("is_public") val isPublic: Boolean,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String?
)

@Serializable
data class GeneratedContent(
    val intro: String,
    val discussion: List<DialogueLine>,
    val highlights: List<String>,
    val summary: String
)

@Serializable
data class DialogueLine(
    val speaker: String,
    val text: String
)
```

---

### POST /rest/v1/episodes
**Mục đích:** Lưu tập mới sau khi AI tạo nội dung

**Kotlin (insert-then-fetch pattern):**
```kotlin
// EpisodeRepository.saveEpisode()
// 1. Insert episode
client.postgrest["episodes"].insert(
    mapOf(
        "user_id" to userId,
        "topic" to topic,
        "tone_level" to toneLevel,
        "conversation_length" to conversationLength,
        "generated_content" to generatedContent,
        "mood" to mood,
        "is_public" to isPublic
    )
)
// 2. Fetch lại để lấy id và các defaults từ server
val saved = client.postgrest["episodes"]
    .select { filter { eq("user_id", userId); order("created_at", Order.DESCENDING); limit(1) } }
    .decodeSingle<Episode>()
// 3. Tiếp tục xử lý tags với saved.id
```

**Enums hợp lệ:**
```kotlin
enum class ToneLevel(val label: String, val value: String) {
    LIGHT("Nhẹ nhàng", "light"),
    BALANCED("Cân bằng", "balanced"),
    DEEP_DEBATE("Tranh luận sâu", "deep debate")
}

enum class ConversationLength(val label: String, val value: String) {
    SHORT("Ngắn", "short"),
    MEDIUM("Vừa", "medium"),
    LONG("Dài", "long")
}

enum class Mood(val label: String, val value: String) {
    FUNNY("Hài hước", "funny"),
    SERIOUS("Nghiêm túc", "serious"),
    CONTROVERSIAL("Tranh cãi", "controversial"),
    THOUGHT_PROVOKING("Suy nghĩ", "thought-provoking"),
    CASUAL("Thoải mái", "casual")
}
```

> Mood được chọn qua `ExposedDropdownMenuBox` (single select) trong `SaveEpisodeDialog`.
> Tags được chọn qua danh sách checkboxes (multi-select) trong cùng dialog.
> Lỗi save được hiển thị trực tiếp trong dialog (không navigate đi).

---

### PATCH /rest/v1/episodes?id=eq.{id}&user_id=eq.{userId}
**Mục đích:** Toggle public/private

**Request:**
```json
{ "is_public": true }
```

> `EpisodeDetailScreen` cập nhật `_currentEpisode` ngay lập tức (optimistic) trước khi server xác nhận.

---

### DELETE /rest/v1/episodes?id=eq.{id}&user_id=eq.{userId}
**Mục đích:** Xóa tập (cascade xóa likes, comments, episode_tags)

> `EpisodeListScreen` hiển thị confirmation dialog trước khi thực hiện xóa.

---

## 5. Feed API (Public Episodes)

### GET /rest/v1/episodes?is_public=eq.true&order=created_at.desc&limit=20
**Mục đích:** Lấy tập công khai cho Feed

**Kotlin:**
```kotlin
// FeedRepository.getPublicEpisodes()
client.postgrest["episodes"]
    .select { filter { eq("is_public", true) }; order("created_at", Order.DESCENDING); limit(20) }
    .decodeList<Episode>()
```

---

## 6. Likes API

### GET /rest/v1/likes?episode_id=eq.{episodeId}&user_id=eq.{userId}
**Mục đích:** Kiểm tra user đã like tập chưa

### GET /rest/v1/likes?episode_id=eq.{episodeId}&select=count
**Mục đích:** Đếm số lượt like

### POST /rest/v1/likes
**Request:**
```json
{ "episode_id": "uuid", "user_id": "uuid" }
```

### DELETE /rest/v1/likes?id=eq.{likeId}
**Mục đích:** Unlike

**Toggle like pattern (FeedRepository):**
```kotlin
fun toggleLike(episodeId: String): Result<Boolean> {
    val userId = client.auth.currentUserOrNull()?.id ?: return Result.failure(Exception("Chưa đăng nhập"))
    val existing = client.postgrest["likes"]
        .select { filter { eq("episode_id", episodeId); eq("user_id", userId) } }
        .decodeList<Like>()
    return if (existing.isEmpty()) {
        client.postgrest["likes"].insert(mapOf("episode_id" to episodeId, "user_id" to userId))
        Result.success(true)  // liked
    } else {
        client.postgrest["likes"].delete { filter { eq("id", existing.first().id) } }
        Result.success(false) // unliked
    }
}
```

> `FeedViewModel.toggleLike()` cập nhật cả `likeCount` và `isLikedByMe` trong `_feed` state ngay lập tức (optimistic update) — xem chi tiết trong `02-kien-truc.md` ADR-006.

---

## 7. Comments API

### GET /rest/v1/comments?episode_id=eq.{episodeId}&order=created_at.asc
**Mục đích:** Lấy danh sách bình luận, cũ nhất trước; enrich author email từ bảng `users`

**Kotlin — FeedRepository.getComments():**
```kotlin
// Fetch comments, sau đó enrich email
val comments = client.postgrest["comments"]
    .select { filter { eq("episode_id", episodeId) }; order("created_at", Order.ASCENDING) }
    .decodeList<Comment>()

// Enrich từng comment với email của tác giả
val enriched = comments.map { comment ->
    val authorEmail = fetchUserEmail(comment.userId)  // query users/profiles
    comment.copy(authorEmail = authorEmail)
}
return Result.success(enriched)
```

**Kotlin model (cập nhật):**
```kotlin
@Serializable
data class Comment(
    val id: String,
    @SerialName("episode_id") val episodeId: String,
    @SerialName("user_id") val userId: String,
    val content: String,
    @SerialName("created_at") val createdAt: String,
    val authorEmail: String? = null  // enrich thêm, không lưu trong DB
)
```

> `authorEmail` được hiển thị trong `CommentItem` — không có trong bảng `comments` của database, được enrich tại runtime.

### POST /rest/v1/comments
```json
{
  "episode_id": "uuid",
  "user_id": "uuid",
  "content": "Hay quá, rất bổ ích!"
}
```

**Kotlin — FeedRepository.addComment():**
```kotlin
// Trả về Result<Unit> — không dùng decodeSingle sau insert
suspend fun addComment(episodeId: String, content: String): Result<Unit> {
    val userId = client.auth.currentUserOrNull()?.id ?: return Result.failure(Exception("Chưa đăng nhập"))
    return runCatching {
        client.postgrest["comments"].insert(
            mapOf("episode_id" to episodeId, "user_id" to userId, "content" to content)
        )
        Unit
    }
}
```

> `addComment()` trả về `Result<Unit>` (không `decodeSingle`) — sau khi thêm comment, caller gọi lại `getComments()` để reload list.

### DELETE /rest/v1/comments?id=eq.{id}&user_id=eq.{userId}

---

## 8. Gemini REST API — Tạo nội dung Talk Show

### POST /v1beta/models/gemini-2.5-flash:generateContent

**Full URL:**
```
https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key={GEMINI_API_KEY}
```

**Mục đích:** Tạo kịch bản talk show tiếng Việt dựa trên chủ đề và nhân vật

**Request (Gemini API format):**
```json
{
  "contents": [
    {
      "parts": [
        {
          "text": "Tạo một buổi talk show tiếng Việt về chủ đề: 'Tương lai AI trong giáo dục'\n\nPhong cách: Cân bằng (balanced)\nĐộ dài: Vừa (medium) — khoảng 6-8 lượt trao đổi\n\nNhân vật:\n- Host: Người dẫn chương trình thân thiện [keywords: thân thiện, dẫn dắt]\n- Expert: Chuyên gia AI [keywords: logic, chuyên sâu]\n\nTrả về JSON với format:\n{\"intro\": \"...\", \"discussion\": [{\"speaker\": \"...\", \"text\": \"...\"}], \"highlights\": [...], \"summary\": \"...\"}"
        }
      ]
    }
  ]
}
```

**Response (Gemini API format):**
```json
{
  "candidates": [
    {
      "content": {
        "parts": [
          {
            "text": "{\"intro\": \"Chào mừng quý vị...\", \"discussion\": [...], \"highlights\": [...], \"summary\": \"...\"}"
          }
        ],
        "role": "model"
      }
    }
  ]
}
```

**Cách GeneratorRepository extract content:**
```kotlin
// Parse response
val jsonResponse = JSONObject(responseText)
val generatedText = jsonResponse
    .getJSONArray("candidates")
    .getJSONObject(0)
    .getJSONObject("content")
    .getJSONArray("parts")
    .getJSONObject(0)
    .getString("text")

// Parse GeneratedContent từ text trả về
val content = Json.decodeFromString<GeneratedContent>(generatedText)
```

**Cấu trúc GeneratedContent được tạo ra:**
```json
{
  "intro": "Chào mừng quý vị đến với buổi talk show hôm nay về...",
  "discussion": [
    {"speaker": "Host", "text": "Thưa chuyên gia, AI đang thay đổi giáo dục như thế nào?"},
    {"speaker": "Expert", "text": "Theo nghiên cứu mới nhất từ MIT, 70% bài tập sẽ được AI hỗ trợ..."},
    {"speaker": "Host", "text": "Điều đó có đáng lo ngại không?"}
  ],
  "highlights": [
    "AI sẽ cá nhân hóa việc học cho từng học sinh",
    "Giáo viên chuyển vai trò từ người dạy sang người hướng dẫn",
    "Nguy cơ mất đi kỹ năng tư duy độc lập"
  ],
  "summary": "Buổi thảo luận hôm nay đã làm sáng tỏ hai mặt của AI trong giáo dục..."
}
```

**Mã lỗi Gemini:**
| Code | Mô tả | Xử lý trong app |
|------|-------|-----------------|
| 200 | Thành công | Parse JSON → `UiState.Success<GeneratedContent>` |
| 400 | Request không hợp lệ | `UiState.Error("Yêu cầu không hợp lệ")` |
| 401 | API key sai | `UiState.Error("API key không hợp lệ")` |
| 429 | Vượt rate limit | `UiState.Error("Quá nhiều yêu cầu, thử lại sau")` |
| 500 | Lỗi server Gemini | `UiState.Error("Lỗi máy chủ AI, thử lại sau")` |

**Connection settings:**
```kotlin
connection.connectTimeout = 30_000   // 30 giây
connection.readTimeout = 60_000      // 60 giây (Gemini có thể chậm)
```

---

## 9. Storage API — Avatar

### PUT /storage/v1/object/avatars/{userId}/avatar.jpg
**Mục đích:** Upload hoặc thay thế ảnh đại diện

**Kotlin:**
```kotlin
// ProfileRepository.uploadAvatar()
val bytes = contentResolver.openInputStream(uri)?.readBytes() ?: return Result.failure(...)
client.storage["avatars"].upload(
    path = "$userId/avatar.jpg",
    data = bytes,
    upsert = true   // ghi đè nếu đã tồn tại
)
val publicUrl = client.storage["avatars"].publicUrl("$userId/avatar.jpg")
// → cập nhật profiles.avatar_url với publicUrl
```

**Public URL format:**
```
https://tvearuykhzwtbpzzomvr.supabase.co/storage/v1/object/public/avatars/{userId}/avatar.jpg
```

**Lưu ý:**
- Bucket `avatars` được cấu hình là public (không cần auth để đọc)
- Upload yêu cầu auth JWT (RLS policy: user chỉ upload vào folder của mình)
- Sau khi upload, cần gọi `PATCH /profiles` để cập nhật `avatar_url`

---

## Tags API (Predefined)

Tags được định nghĩa sẵn trong code (`PREDEFINED_TAGS` trong `Models.kt`), không cần fetch từ server:

```kotlin
val PREDEFINED_TAGS = listOf(
    "công nghệ", "khoa học", "giáo dục", "kinh tế", "xã hội",
    "văn hóa", "sức khỏe", "môi trường", "chính trị", "triết học",
    "nghệ thuật", "thể thao", "du lịch", "ẩm thực", "tâm lý"
)
```

> Trong `SaveEpisodeDialog`, tags được chọn qua danh sách checkboxes multi-select (không phải FilterChip trong dialog).

Episode-tag relationships lưu trong bảng `episode_tags` (many-to-many), sử dụng insert-then-fetch cho mỗi tag:
```kotlin
// EpisodeRepository — khi save episode (insert-then-fetch cho tag)
tags.forEach { tagName ->
    // Upsert tag (tạo nếu chưa có)
    client.postgrest["tags"].upsert(mapOf("name" to tagName))
    // Fetch lại để lấy id
    val tag = client.postgrest["tags"]
        .select { filter { eq("name", tagName) } }
        .decodeSingle<Tag>()
    // Link episode-tag
    client.postgrest["episode_tags"].insert(
        mapOf("episode_id" to episodeId, "tag_id" to tag.id)
    )
}
```
