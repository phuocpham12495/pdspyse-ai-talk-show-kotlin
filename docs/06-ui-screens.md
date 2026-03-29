# Tài Liệu UI Screens & Components

**Vai trò:** Mentor Lập Trình Viên Cao Cấp
**Dấu thời gian:** 2026-03-29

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
    → Supabase Edge Function → Gemini API
    → UiState.Success<GeneratedContent>
    → TalkShowOutput hiển thị kết quả
    → Button "💾 Lưu tập" → SaveEpisodeDialog
    → viewModel.saveEpisode(mood, tags, isPublic)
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
**ViewModel:** `EpisodeViewModel`

**Features:**
- `LazyColumn` hiển thị danh sách với `EpisodeCard`
- FilterBottomSheet: lọc theo mood
- Empty state khi không có tập nào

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

---

## 5. EpisodeDetailScreen

**Route:** `/episode/{id}`
**ViewModels:** `EpisodeViewModel`, `FeedViewModel`, `AuthViewModel`

**Sections:**
1. Header: topic, tags, mood chips
2. Public toggle (chỉ hiện với owner)
3. `TalkShowOutput` — full content
4. `CommentSection` (chỉ hiện với public episodes)

**Toggle public:**
```kotlin
Switch(
    checked = episode.isPublic,
    onCheckedChange = { isPublic ->
        episodeViewModel.togglePublic(episode.id, isPublic)
    }
)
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
**ViewModel:** `PersonaViewModel`

**Chế độ:**
- `personaId == null` → tạo mới
- `personaId != null` → chỉnh sửa (tải data từ personas state)

**Fields:**
- `name`: OutlinedTextField
- `description`: OutlinedTextField (maxLines = 4)
- `keywords`: FilterChip grid từ `PERSONA_KEYWORD_OPTIONS`

---

## 8. FeedScreen

**Route:** `/feed`
**ViewModel:** `FeedViewModel`

**Features:**
- `LazyColumn` với `EpisodeCard(showSocialActions = true)`
- Like toggle (optimistic: update UI immediately)
- Share: copy text to clipboard → Snackbar confirmation
- Comment: navigate to EpisodeDetail

**Like flow:**
```kotlin
// FeedScreen
onLike = { viewModel.toggleLike(episode.id) }

// FeedViewModel
fun toggleLike(episodeId: String) {
    viewModelScope.launch {
        val result = feedRepository.toggleLike(episodeId)
        result.onSuccess { isLiked ->
            _likedEpisodes.update { current ->
                if (isLiked) current + episodeId else current - episodeId
            }
        }
    }
}
```

---

## 9. ProfileScreen

**Route:** `/profile`
**ViewModels:** `ProfileViewModel`, `AuthViewModel`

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
    composable("episodes") { EpisodeListScreen(...) }
    composable("episode/{id}") { EpisodeDetailScreen(id) }
    composable("personas") { PersonaListScreen(...) }
    composable("persona_builder?id={id}") { PersonaBuilderScreen(id) }
    composable("feed")     { FeedScreen(...) }
    composable("profile")  { ProfileScreen(...) }
}
```

**Bottom Navigation** chỉ hiển thị khi route là một trong 5 main screens:
Generator, Episodes, Personas, Feed, Profile.
