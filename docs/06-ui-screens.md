# Tài Liệu UI Screens & Components

**Vai trò:** Mentor Lập Trình Viên Cao Cấp
**Dấu thời gian:** 2026-03-31

---

## Điểm vào (Entry Point)

```
TalkShowApplication → MainActivity → PdspyseAITalkShowTheme → AppNavigation
```

`AppNavigation` kiểm tra `isLoggedIn` từ `AuthViewModel`:
- `true` → `startDestination = Screen.Generator.route`
- `false` → `startDestination = Screen.Login.route`

---

## 1. LoginScreen & RegisterScreen

**Route:** `/login`, `/register`
**ViewModel:** `AuthViewModel`

**Luồng xác thực:**
```
Nhập email + password
    → viewModel.signIn(email, password)
    → authRepository.signIn()
    → client.auth.signInWith(Email)
    → UiState.Success → navigate to Generator
    ↓ UiState.Error → hiển thị error card
```

**UI Components:**
- `OutlinedTextField` (email, password)
- `IconButton` (toggle show/hide password)
- `Button` (submit, disabled khi Loading)
- `CircularProgressIndicator` (loading state)
- Error card (CardDefaults.errorContainer)

---

## 2. GeneratorScreen

**Route:** `/generator`
**ViewModels:** `GeneratorViewModel`, `PersonaViewModel`

**Luồng tạo nội dung:**
```
Người dùng nhập topic + chọn tone + length + personas
    → Button "✨ Tạo nội dung"
    → viewModel.generate()
    → generatorRepository.generateTalkShow()
    → Gemini REST API (HttpURLConnection)
    → UiState.Success<GeneratedContent>
    → TalkShowOutput hiển thị kết quả
    → Button "💾 Lưu tập" → SaveEpisodeDialog
    → viewModel.saveEpisode(mood, tags, isPublic)
    → Khi lưu thành công: Toast.makeText (non-blocking)
```

**Key Components:**
```kotlin
// Tone selector
ToneLevel.entries.forEach { tone ->
    FilterChip(
        selected = selectedTone == tone,
        onClick = { viewModel.selectedTone.value = tone },
        label = { Text(tone.label) }
    )
}

// Persona multi-select
FilterChip(
    selected = selectedPersonas.contains(persona),
    onClick = {
        viewModel.selectedPersonas.value =
            if (isSelected) selectedPersonas - persona
            else selectedPersonas + persona
    }
)
```

**SaveEpisodeDialog — cấu trúc chi tiết:**
```
AlertDialog
├── MoodSelector: ExposedDropdownMenuBox (single select — rõ ràng hơn FilterChip)
├── TagSelector: danh sách Checkbox + Text (multi-select)
├── PublicToggle: Switch
├── ErrorText: hiển thị lỗi ngay trong dialog nếu save thất bại
└── Buttons: Hủy / Lưu
```

**State Management:**
```
topic: MutableStateFlow<String>
selectedTone: MutableStateFlow<ToneLevel>         // default BALANCED
selectedLength: MutableStateFlow<ConversationLength>  // default MEDIUM
selectedPersonas: MutableStateFlow<List<Persona>>
generateState: StateFlow<UiState<GeneratedContent>>
saveState: StateFlow<UiState<Unit>>
```

---

## 3. TalkShowOutput (Shared Component)

**File:** `ui/component/TalkShowOutput.kt`
**Sử dụng tại:** GeneratorScreen, EpisodeDetailScreen

**Cấu trúc hiển thị:**
```
GeneratedContent
├── IntroCard (gradient primaryContainer → secondaryContainer)
│   └── Text(content.intro)
├── DiscussionCard
│   └── ForEach(content.discussion) { line ->
│       Row (alternating left/right layout)
│           CircleAvatar (first letter, persona color)
│           Column
│               Text(speaker, color = personaColor)
│               Surface (bubble, personaColor.copy(alpha=0.12f))
│                   Text(line.text)
│   }
├── HighlightsCard (nếu không rỗng)
│   └── ForEach(content.highlights) { Row with Star icon }
└── SummaryCard (tertiaryContainer)
    └── Text(content.summary)
```

**Màu nhân vật:**
```kotlin
val PERSONA_COLORS = mapOf(
    "Comedian" to 0xFFFFCA28L,   // Vàng
    "Expert" to 0xFF42A5F5L,     // Xanh dương
    "Host" to 0xFF66BB6AL,       // Xanh lá
    "Moderator" to 0xFF26C6DAL,  // Cyan
    "Villain" to 0xFFEF5350L     // Đỏ
    // Custom: PersonaCustom = 0xFFAB47BC (Tím)
)
```

---

## 4. EpisodeListScreen

**Route:** `/episodes`
**ViewModel:** `EpisodeViewModel` (scoped to route `Episodes` — dùng chung với EpisodeDetailScreen)

**Features:**
- `LazyColumn` hiển thị danh sách với `EpisodeCard`
- FilterBottomSheet: lọc theo mood
- Empty state khi không có tập nào
- Nút xóa (delete icon đỏ) trên mỗi `EpisodeCard` — kích hoạt confirmation dialog trước khi xóa

**Filtering logic (trong ViewModel):**
```kotlin
fun filteredEpisodes(): List<Episode> {
    var filtered = allEpisodes
    filterMood.value?.let { mood -> filtered = filtered.filter { it.mood == mood } }
    filterTags.value.takeIf { it.isNotEmpty() }?.let { tags ->
        filtered = filtered.filter { ep -> ep.tags.any { it.name in tags } }
    }
    return if (sortAscending.value) filtered.sortedBy { ... }
           else filtered.sortedByDescending { ... }
}
```

**Luồng xóa tập (delete flow):**
```
Người dùng nhấn nút delete icon (đỏ) trên EpisodeCard
    → EpisodeCard gọi onDelete callback
    → EpisodeListScreen hiển thị AlertDialog xác nhận
    → Người dùng xác nhận → viewModel.deleteEpisode(id)
    → DELETE /rest/v1/episodes → reload danh sách
```

---

## 5. EpisodeDetailScreen

**Route:** `/episode/{id}`
**ViewModels:** `EpisodeViewModel` (scoped to "Episodes" route — dùng chung với EpisodeListScreen), `FeedViewModel`, `AuthViewModel`

**Sections:**
1. Header: topic, tags, mood chips
2. Public toggle (chỉ hiện với owner) — cập nhật `_currentEpisode` ngay lập tức (optimistic)
3. `TalkShowOutput` — full content
4. `CommentSection` (chỉ hiện với public episodes) — mỗi `CommentItem` hiển thị `author.email`

**Toggle public (optimistic update):**
```kotlin
Switch(
    checked = episode.isPublic,
    onCheckedChange = { isPublic ->
        // _currentEpisode cập nhật ngay, không đợi server
        episodeViewModel.togglePublic(episode.id, isPublic)
    }
)
```

**Back navigation:**
```kotlin
// onBack từ EpisodeDetail gọi loadEpisodes() trước popBackStack
// để EpisodeListScreen phản ánh bất kỳ thay đổi nào từ detail screen
onBack = {
    episodeViewModel.loadEpisodes()
    navController.popBackStack()
}
```

---

## 6. PersonaListScreen

**Route:** `/personas`
**ViewModel:** `PersonaViewModel`

**Layout:** `LazyVerticalGrid(columns = GridCells.Fixed(2))`

**PersonaCard:**
- Màu nền: `personaColor.copy(alpha = 0.12f)`
- Default persona: hiển thị Star icon, ẩn nút Edit/Delete
- Custom persona: nút Edit + Delete với confirmation dialog

---

## 7. PersonaBuilderScreen

**Route:** `/persona_builder?id={id?}`
**ViewModel:** `PersonaViewModel` (scoped to "Personas" route — dùng chung với PersonaListScreen)

**Chế độ:**
- `personaId == null` → tạo mới
- `personaId != null` → chỉnh sửa (tải data từ personas state)

**Fields:**
- `name`: OutlinedTextField
- `description`: OutlinedTextField (maxLines = 4)
- `keywords`: FilterChip grid từ `PERSONA_KEYWORD_OPTIONS`

**Thông báo và điều hướng sau khi lưu:**
- Dùng `Toast.makeText` (non-blocking) thay vì Snackbar để thông báo thành công
- Điều hướng ngay về `PersonaListScreen` sau khi lưu thành công — không đợi Toast biến mất

---

## 8. FeedScreen

**Route:** `/feed`
**ViewModel:** `FeedViewModel`

**Features:**
- `LazyColumn` với `EpisodeCard(showSocialActions = true)`
- Like toggle (optimistic: update UI immediately)
- Share: copy text to clipboard → Snackbar confirmation
- Comment: navigate to EpisodeDetail

**Like flow (optimistic update):**
```kotlin
// FeedScreen
onLike = { viewModel.toggleLike(episode.id) }

// FeedViewModel — cập nhật likeCount + isLikedByMe ngay, không đợi server
fun toggleLike(episodeId: String) {
    viewModelScope.launch {
        // 1. Cập nhật UI ngay (optimistic)
        _feed.update { list ->
            list.map { ep ->
                if (ep.id == episodeId) {
                    val nowLiked = !ep.isLikedByMe
                    ep.copy(
                        isLikedByMe = nowLiked,
                        likeCount = if (nowLiked) ep.likeCount + 1 else ep.likeCount - 1
                    )
                } else ep
            }
        }
        // 2. Gọi server; rollback nếu lỗi
        feedRepository.toggleLike(episodeId)
            .onFailure { /* rollback _feed state */ }
    }
}
```

---

## 9. ProfileScreen

**Route:** `/profile`
**ViewModels:** `ProfileViewModel`, `AuthViewModel`

**Thay đổi UI (2026-03-31):**
- `date_of_birth` được chọn qua `DatePickerDialog` của Material3 (không nhập tay bằng text field)
- `AccountInfoCard` không còn hiển thị trường `id` — chỉ hiển thị email, display_name, date_of_birth

**Avatar upload flow:**
```kotlin
val imagePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
) { uri: Uri? ->
    uri?.let { profileViewModel.uploadAvatar(it, context.contentResolver) }
}
// → ProfileRepository.uploadAvatar() → Supabase Storage
// → ProfileRepository.updateAvatarUrl() → profiles table
```

---

## Luồng quản lý state tổng thể

```
User Action (click/input)
    ↓
Composable Screen (collectAsState)
    ↓
ViewModel (MutableStateFlow → emit new UiState)
    ↓
Repository (suspend fun → Result<T>)
    ↓
Supabase SDK (coroutine)
    ↓
Result.fold(onSuccess, onFailure)
    ↓
UiState.Success / UiState.Error
    ↓
Screen re-composition (declarative)
```

---

## Navigation Graph

```kotlin
NavHost(startDestination = ...) {
    composable("login")    { LoginScreen(...) }
    composable("register") { RegisterScreen(...) }
    composable("generator"){ GeneratorScreen() }

    // EpisodeViewModel scoped to "Episodes" route — dùng chung list + detail
    navigation(startDestination = "episode_list", route = "Episodes") {
        composable("episode_list") { EpisodeListScreen(...) }
        composable("episode/{id}") {
            EpisodeDetailScreen(
                onBack = {
                    episodeViewModel.loadEpisodes()   // refresh list trước khi back
                    navController.popBackStack()
                }
            )
        }
    }

    // PersonaViewModel scoped to "Personas" route — dùng chung list + builder
    navigation(startDestination = "persona_list", route = "Personas") {
        composable("persona_list") { PersonaListScreen(...) }
        composable("persona_builder?id={id}") { PersonaBuilderScreen(...) }
    }

    composable("feed")     { FeedScreen(...) }
    composable("profile")  { ProfileScreen(...) }
}
```

**Bottom Navigation** chỉ hiển thị khi route là một trong 5 main screens:
Generator, Episodes, Personas, Feed, Profile.
