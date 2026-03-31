# Kiểm Toán Kiến Trúc — ADR (Architecture Decision Records)

**Dấu thời gian:** 2026-03-30
**Vai trò:** Kiểm Toán Kiến Trúc + Mentor Lập Trình Viên Cao Cấp

---

## ADR-001: Kiến Trúc Tổng Thể — MVVM + Repository Pattern

**Quyết định:** Sử dụng MVVM (Model-View-ViewModel) với Repository Pattern, không thêm UseCase layer.

**Mẫu thiết kế được chọn:** MVVM + Clean Architecture (2 tầng, bỏ domain layer)

```
View (Composable Screens)
    ↓  collectAsState() — observe UiState<T>
ViewModel (@HiltViewModel, viewModelScope)
    ↓  call suspend functions → Result<T>
Repository (injected qua Hilt constructor)
    ↓  Supabase SDK / HttpURLConnection
Remote Data Source (Supabase Cloud / Gemini API)
```

**Lý do:**
- Tách biệt UI logic và business logic — dễ test từng tầng độc lập
- ViewModel survive configuration changes (screen rotation) nhờ Android ViewModel
- Repository pattern cho phép mock trong unit tests
- Bỏ UseCase layer vì app quy mô nhỏ — tránh over-engineering
- Tương tự React: Composable = Component, ViewModel = Zustand store, Repository = service layer

**Đánh đổi xem xét:**
- Testable, maintainable, theo Android Jetpack best practices
- Nhiều boilerplate hơn so với approach đơn giản (activity chứa hết logic)
- Không có UseCase layer — logic phức tạp nằm trong ViewModel hoặc Repository

---

## ADR-002: Dependency Injection — Hilt

**Quyết định:** Dagger Hilt thay vì Koin hoặc manual DI

**Dependencies thực tế (từ libs.versions.toml + app/build.gradle.kts):**
```toml
hilt = "2.56.2"
hiltNavigationCompose = "1.2.0"
ksp = "2.2.10-1.0.29"

[libraries]
hilt-android = { group = "com.google.dagger", name = "hilt-android", version.ref = "hilt" }
hilt-compiler = { group = "com.google.dagger", name = "hilt-compiler", version.ref = "hilt" }
hilt-navigation-compose = { group = "androidx.hilt", name = "hilt-navigation-compose", version.ref = "hiltNavigationCompose" }

[plugins]
hilt = { id = "com.google.dagger.hilt.android", version.ref = "hilt" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

**Annotations được sử dụng:**
```kotlin
@HiltAndroidApp  // TalkShowApplication
@AndroidEntryPoint  // MainActivity
@HiltViewModel   // Tất cả 6 ViewModels
@Module @InstallIn(SingletonComponent::class)  // AppModule
@Provides @Singleton  // SupabaseClient provider
@Inject constructor(...)  // Tất cả Repositories
```

**Lý do chọn Hilt thay vì Koin:**
- Compile-time verification — lỗi DI được phát hiện khi build
- Tích hợp tốt với Android ViewModel lifecycle
- `hiltViewModel()` trong Composable rất tiện, không cần truyền tay
- Android-idiomatic (Google recommend)

**Đánh đổi:**
- Build time chậm hơn Koin (annotation processing)
- Cần thêm nhiều annotations hơn
- KSP được dùng thay KAPT để giảm build time

---

## ADR-003: Backend — Supabase Kotlin SDK v3.1.4

**Quyết định:** Giữ nguyên Supabase từ React app, dùng Kotlin SDK thay JS SDK

**Dependencies thực tế:**
```toml
supabase = "3.1.4"
ktor = "3.1.3"

[libraries]
supabase-postgrest = { group = "io.github.jan-tennert.supabase", name = "postgrest-kt", version.ref = "supabase" }
supabase-auth = { group = "io.github.jan-tennert.supabase", name = "auth-kt", version.ref = "supabase" }
supabase-storage = { group = "io.github.jan-tennert.supabase", name = "storage-kt", version.ref = "supabase" }
ktor-client-android = { group = "io.ktor", name = "ktor-client-android", version.ref = "ktor" }
```

> Lưu ý: `functions-kt` (Edge Function) KHÔNG được dùng trong codebase hiện tại.

**Khởi tạo client (SupabaseClient.kt):**
```kotlin
val supabase = createSupabaseClient(
    supabaseUrl = "https://tvearuykhzwtbpzzomvr.supabase.co",
    supabaseKey = BuildConfig.SUPABASE_ANON_KEY
) {
    install(Auth)
    install(Postgrest)
    install(Storage)
}
```

**Các modules Supabase được sử dụng:**
| Module | Mục đích | Repository |
|--------|---------|-----------|
| `Auth` | signIn, signUp, signOut, currentUser | `AuthRepository` |
| `Postgrest` | CRUD trên tất cả bảng | Tất cả repositories |
| `Storage` | Upload/đọc avatar | `ProfileRepository` |

**Pattern insert-then-fetch (áp dụng từ 2026-03-30):**

Thay vì dùng `decodeSingle` trực tiếp sau `insert` (không tin cậy với một số phiên bản SDK), các repository hiện dùng pattern insert trước, sau đó fetch lại bản ghi vừa tạo:

```kotlin
// EpisodeRepository.saveEpisode() — insert, sau đó fetch lại
client.postgrest["episodes"].insert(episodeMap)
val saved = client.postgrest["episodes"]
    .select { filter { eq("user_id", userId); order("created_at", Order.DESCENDING); limit(1) } }
    .decodeSingle<Episode>()

// Tương tự cho PersonaRepository.createPersona() và tag insert trong saveEpisode()
```

**Lý do:**
- Tránh lỗi JSON decode không nhất quán ngay sau INSERT
- Đảm bảo dữ liệu trả về phản ánh đúng trạng thái server (bao gồm cả defaults, triggers)

**Đánh đổi:**
- SDK còn tương đối mới, có thể thay đổi API giữa các phiên bản
- `ktor-client-android` là transitive dependency cần khai báo tường minh
- Insert-then-fetch tạo thêm 1 network round-trip khi tạo bản ghi mới

---

## ADR-004: AI Generation — Gemini REST API qua HttpURLConnection

**Quyết định:** Gọi trực tiếp Gemini REST API qua `HttpURLConnection`, không dùng Gemini Kotlin SDK

**Endpoint:**
```
POST https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=API_KEY
```

**Cách triển khai trong GeneratorRepository:**
```kotlin
// Tạo request JSON thủ công
val requestBody = buildJsonObject {
    put("contents", buildJsonArray {
        add(buildJsonObject {
            put("parts", buildJsonArray {
                add(buildJsonObject { put("text", prompt) })
            })
        })
    })
}

// Gửi HTTP request
val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${BuildConfig.GEMINI_API_KEY}")
val connection = url.openConnection() as HttpURLConnection
connection.requestMethod = "POST"
connection.setRequestProperty("Content-Type", "application/json")
connection.doOutput = true
connection.outputStream.write(requestBody.toString().toByteArray())

// Parse response
val responseText = connection.inputStream.bufferedReader().readText()
// Extract generated text from nested JSON structure
```

**Lý do chọn HttpURLConnection thay vì Gemini SDK:**
- Không thêm dependency nặng (google-generativeai có nhiều transitive dependencies)
- `HttpURLConnection` sẵn có trong JDK — không tốn bandwidth khi build
- Kiểm soát hoàn toàn request/response format
- Dễ debug hơn khi cần xem raw JSON

**Bảo mật API key:**
- `GEMINI_API_KEY` lưu trong `local.properties` (không commit git)
- `app/build.gradle.kts` đọc qua `java.util.Properties` vào `BuildConfig`
- Key nhúng vào APK → khuyến nghị dùng Supabase Edge Function cho production

**Đánh đổi:**
- Không có retry logic tự động (SDK có sẵn)
- Cần tự parse JSON nested structure của Gemini response
- API key có trong APK (có thể bị extract khi decompile)

---

## ADR-005: UI Framework — Jetpack Compose + Material Design 3

**Quyết định:** Jetpack Compose với Material 3, không dùng XML layouts

**Dependencies thực tế:**
```toml
composeBom = "2025.05.00"

[libraries]
compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
compose-material3 = { group = "androidx.compose.material3", name = "material3" }
compose-material-icons-extended = { group = "androidx.compose.material", name = "material-icons-extended" }
compose-ui = { group = "androidx.compose.ui", name = "ui" }
compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
```

**Màu sắc thương hiệu (ui/theme/Color.kt):**
```kotlin
val Purple40 = Color(0xFF6C5CE7)   // Primary — giữ nguyên từ React app
val Purple80 = Color(0xFFD0BCFF)   // Primary (dark mode)
val IncomeGreen = Color(0xFF00B894)
val ExpenseRed = Color(0xFFE17055)
```

**Màu nhân vật (TalkShowOutput.kt):**
```kotlin
val PERSONA_COLORS = mapOf(
    "Comedian"  to Color(0xFFFFCA28),  // Vàng
    "Expert"    to Color(0xFF42A5F5),  // Xanh dương
    "Host"      to Color(0xFF66BB6A),  // Xanh lá
    "Moderator" to Color(0xFF26C6DA),  // Cyan
    "Villain"   to Color(0xFFEF5350)   // Đỏ
)
// Custom personas: Color(0xFFAB47BC) — Tím
```

**Lựa chọn component đáng chú ý:**
- `ExposedDropdownMenuBox` cho Mood selector trong `SaveEpisodeDialog` (single select, rõ ràng hơn FilterChip)
- `DatePickerDialog` (Material3) cho ngày sinh trong `ProfileScreen` (thay thế text input thủ công)
- `Toast.makeText` (non-blocking) thay Snackbar ở `PersonaBuilderScreen` và `GeneratorScreen` khi lưu thành công — không chặn navigation

**Lý do:**
- Declarative UI giống React — dễ chuyển đổi pattern từ web app
- Material 3 theming system mạnh mẽ, built-in dark mode
- Không cần inflate XML, không cần ViewBinding

---

## ADR-006: Quản Lý State — StateFlow + ViewModel

**Quyết định:** StateFlow trong ViewModel, collect bằng `collectAsState()` trong Composables

**Pattern chuẩn toàn dự án:**
```kotlin
// ViewModel — exposed as immutable StateFlow
private val _episodes = MutableStateFlow<UiState<List<Episode>>>(UiState.Idle)
val episodes: StateFlow<UiState<List<Episode>>> = _episodes.asStateFlow()

// Trigger action
fun loadEpisodes() {
    viewModelScope.launch {
        _episodes.value = UiState.Loading
        episodeRepository.getEpisodes()
            .onSuccess { _episodes.value = UiState.Success(it) }
            .onFailure { _episodes.value = UiState.Error(it.message ?: "Lỗi không xác định") }
    }
}

// Composable Screen — collect + when
val episodesState by viewModel.episodes.collectAsState()
when (val state = episodesState) {
    is UiState.Idle    -> { /* empty */ }
    is UiState.Loading -> CircularProgressIndicator()
    is UiState.Success -> EpisodeList(state.data)
    is UiState.Error   -> ErrorCard(state.message)
}
```

**Sealed class UiState (định nghĩa trong Models.kt):**
```kotlin
sealed class UiState<out T> {
    object Idle : UiState<Nothing>()
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}
```

**Input state — MutableStateFlow trực tiếp:**
```kotlin
// Cho input fields (không cần UiState wrapper)
val topic = MutableStateFlow("")
val selectedTone = MutableStateFlow(ToneLevel.BALANCED)
val selectedLength = MutableStateFlow(ConversationLength.MEDIUM)
val selectedPersonas = MutableStateFlow<List<Persona>>(emptyList())
```

**Optimistic updates (áp dụng từ 2026-03-30):**

`FeedViewModel.toggleLike()` cập nhật cả `likeCount` và `isLikedByMe` trong `_feed` state ngay lập tức trước khi server xác nhận:

```kotlin
// FeedViewModel — optimistic update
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
        // 2. Gọi server (background)
        feedRepository.toggleLike(episodeId)
            .onFailure {
                // Rollback nếu server lỗi
                _feed.update { list ->
                    list.map { ep ->
                        if (ep.id == episodeId) {
                            val revert = !ep.isLikedByMe
                            ep.copy(
                                isLikedByMe = revert,
                                likeCount = if (revert) ep.likeCount + 1 else ep.likeCount - 1
                            )
                        } else ep
                    }
                }
            }
    }
}
```

`EpisodeDetailScreen` cũng cập nhật `_currentEpisode` ngay khi toggle public/private (không đợi server).

**Lý do StateFlow thay vì LiveData:**
- Kotlin-first, hỗ trợ backpressure
- Tích hợp tốt với coroutines (`viewModelScope.launch`)
- `collectAsState()` chỉ re-compose khi value thay đổi
- Không cần LifecycleOwner khi collect trong ViewModel

---

## ADR-007: Image Loading — Coil

**Quyết định:** Coil 2.7.0 với `AsyncImage` Composable

**Dependency:**
```toml
coil = "2.7.0"
coil-compose = { group = "io.coil-kt", name = "coil-compose", version.ref = "coil" }
```

**Sử dụng trong ProfileScreen:**
```kotlin
AsyncImage(
    model = ImageRequest.Builder(LocalContext.current)
        .data(avatarUrl)
        .crossfade(true)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .build(),
    contentDescription = "Ảnh đại diện",
    modifier = Modifier.size(96.dp).clip(CircleShape),
    contentScale = ContentScale.Crop
)
```

**Lý do:** Kotlin-first, Compose-native API, automatic disk + memory caching, crossfade animation.

---

## ADR-008: Navigation — ViewModel Scoping theo Route

**Quyết định:** Scope `PersonaViewModel` cho route `Personas` và `EpisodeViewModel` cho route `Episodes` thay vì dùng ViewModel độc lập ở mỗi screen.

**Triển khai trong AppNavigation.kt:**
```kotlin
// PersonaViewModel dùng chung giữa PersonaListScreen và PersonaBuilderScreen
navigation(startDestination = "persona_list", route = "Personas") {
    composable("persona_list") { backStackEntry ->
        val parentEntry = remember(backStackEntry) {
            navController.getBackStackEntry("Personas")
        }
        val personaViewModel: PersonaViewModel = hiltViewModel(parentEntry)
        PersonaListScreen(viewModel = personaViewModel, ...)
    }
    composable("persona_builder?id={id}") { backStackEntry ->
        val parentEntry = remember(backStackEntry) {
            navController.getBackStackEntry("Personas")
        }
        val personaViewModel: PersonaViewModel = hiltViewModel(parentEntry)
        PersonaBuilderScreen(viewModel = personaViewModel, ...)
    }
}

// EpisodeViewModel dùng chung giữa EpisodeListScreen và EpisodeDetailScreen
// onBack từ EpisodeDetailScreen gọi loadEpisodes() trước popBackStack
navigation(startDestination = "episode_list", route = "Episodes") {
    composable("episode_list") { ... }
    composable("episode/{id}") { backStackEntry ->
        val parentEntry = remember(backStackEntry) {
            navController.getBackStackEntry("Episodes")
        }
        val episodeViewModel: EpisodeViewModel = hiltViewModel(parentEntry)
        EpisodeDetailScreen(
            ...,
            onBack = {
                episodeViewModel.loadEpisodes()
                navController.popBackStack()
            }
        )
    }
}
```

**Lý do:**
- Tránh reload dữ liệu không cần thiết khi navigate giữa các screen liên quan
- State được giữ nhất quán: cập nhật trong detail screen phản ánh ngay về list screen
- `loadEpisodes()` trước `popBackStack` đảm bảo list cập nhật sau khi user thay đổi episode

---

## Sơ đồ dependency giữa các module

```
AppModule (@InstallIn SingletonComponent)
├── @Provides @Singleton SupabaseClient
│   ├── @Inject AuthRepository
│   │   └── @HiltViewModel AuthViewModel
│   │       ← LoginScreen, RegisterScreen, ProfileScreen, EpisodeDetailScreen
│   │
│   ├── @Inject ProfileRepository
│   │   └── @HiltViewModel ProfileViewModel
│   │       ← ProfileScreen
│   │
│   ├── @Inject PersonaRepository
│   │   └── @HiltViewModel PersonaViewModel (scoped to "Personas" route)
│   │       ← PersonaListScreen, PersonaBuilderScreen, GeneratorScreen
│   │
│   ├── @Inject EpisodeRepository
│   │   ├── @HiltViewModel EpisodeViewModel (scoped to "Episodes" route)
│   │   │   ← EpisodeListScreen, EpisodeDetailScreen
│   │   └── @HiltViewModel GeneratorViewModel (cũng inject EpisodeRepository để save)
│   │       ← GeneratorScreen
│   │
│   ├── @Inject GeneratorRepository (dùng HttpURLConnection + BuildConfig.GEMINI_API_KEY)
│   │   └── @HiltViewModel GeneratorViewModel
│   │       ← GeneratorScreen
│   │
│   └── @Inject FeedRepository
│       └── @HiltViewModel FeedViewModel
│           ← FeedScreen, EpisodeDetailScreen
│
└── (Không có @Provides cho Gemini — GeneratorRepository tự tạo HttpURLConnection)
```

---

## Luồng quản lý state tổng thể

```
Người dùng tương tác (click / nhập text)
    ↓
Composable Screen — gọi viewModel.action()
    ↓
ViewModel — emit UiState.Loading
    viewModelScope.launch {
    ↓
    Repository — gọi suspend function
        ↓
        Supabase SDK (postgrest/auth/storage) hoặc HttpURLConnection (Gemini)
        ↓
        Network request (coroutine, IO dispatcher)
        ↓
    Result<T> trả về Repository
    ↓
    Repository — return Result.success(data) hoặc Result.failure(exception)
    ↓
ViewModel — emit UiState.Success(data) hoặc UiState.Error(message)
    ↓
StateFlow emits new value
    ↓
Screen recompose (declarative — chỉ re-render phần thay đổi)
    ↓
Hiển thị content / error card / empty state
```

**Optimistic update (FeedViewModel, EpisodeDetailScreen):**
```
Người dùng nhấn Like / Toggle Public
    ↓
ViewModel — cập nhật _feed / _currentEpisode ngay lập tức
    ↓
UI recompose ngay (không đợi server)
    ↓
Background: gọi Repository → server
    ↓ (nếu lỗi)
ViewModel — rollback state về giá trị trước
```

---

## Chiến lược fetch và cache dữ liệu

| Dữ liệu | Cách fetch | Cache | Refresh |
|---------|-----------|-------|---------|
| Danh sách episodes | `EpisodeRepository.getEpisodes()` khi vào màn hình | StateFlow trong ViewModel (scoped to route) | `loadEpisodes()` khi back từ EpisodeDetail |
| Danh sách personas | `PersonaRepository.getPersonas()` khi vào màn hình | StateFlow (scoped to Personas route) | Reload sau CRUD |
| Feed (public episodes) | `FeedRepository.getPublicEpisodes()` khi vào tab | StateFlow | Tự load khi vào tab |
| Profile | `ProfileRepository.getProfile()` khi vào màn hình | StateFlow | Sau khi save/upload |
| Generated content | Không cache — tạo mới mỗi lần | Không | N/A |
| Comments | `FeedRepository.getComments()` — enrich với email từ bảng `users` | Không | Reload sau khi thêm comment |

> Chưa có offline cache (Room Database) — tất cả data được fetch mới từ Supabase mỗi lần.
