# Đánh Giá Hiệu Năng & Bảo Mật

**Vai trò:** Kỹ Sư Hiệu Năng
**Dấu thời gian:** 2026-03-31

---

## Bảng chỉ số hiệu năng (Mục tiêu)

| Chỉ số | Mục tiêu | Ngưỡng Fail | Cách đo | Ghi chú |
|--------|---------|------------|---------|---------|
| Cold start time | < 2s | > 4s | Android Studio Profiler → App Startup | Từ tap icon đến frame đầu tiên có nội dung |
| Warm start time | < 500ms | > 1s | Profiler → Warm start | App đã ở background |
| API response — generate | < 15s | > 30s | Log timestamp trước/sau call | Gemini 2.5 Flash có thể chậm 5-20s |
| API response — CRUD | < 1s | > 3s | Supabase dashboard → API logs | Postgrest queries |
| Debug APK size | < 35MB | > 50MB | `ls -la app/build/outputs/apk/debug/` | |
| Release APK (minified) | < 15MB | > 25MB | Sau R8/ProGuard | AAB nhỏ hơn ~20% |
| Memory usage (idle) | < 150MB | > 300MB | Android Studio Memory Profiler | Sau khi app load xong |
| Frame rate (scroll) | 60fps | < 30fps | Android Studio GPU Profiler | LazyColumn scrolling |
| Jank frames | < 1% | > 5% | Systrace / Perfetto | Số frame > 16ms |

---

## Chiến lược tối ưu hiệu năng đã áp dụng

### 1. LazyColumn với stable keys

```kotlin
// EpisodeListScreen, FeedScreen
LazyColumn {
    items(
        items = episodes,
        key = { episode -> episode.id }  // ✅ Stable key — tránh re-render toàn bộ
    ) { episode ->
        EpisodeCard(
            episode = episode,
            modifier = Modifier.animateItem()  // Compose 1.7+ smooth animations
        )
    }
}
```

Không dùng key sẽ khiến toàn bộ list re-render khi thêm/xóa 1 item.

### 2. LazyVerticalGrid cho PersonaList

```kotlin
// PersonaListScreen
LazyVerticalGrid(
    columns = GridCells.Fixed(2),
    contentPadding = PaddingValues(16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
) {
    items(personas, key = { it.id }) { persona ->
        PersonaCard(persona = persona, ...)
    }
}
```

### 3. Image caching với Coil

```kotlin
// ProfileScreen — AsyncImage với memory + disk cache
AsyncImage(
    model = ImageRequest.Builder(LocalContext.current)
        .data(avatarUrl)
        .crossfade(true)                              // Smooth transition
        .memoryCachePolicy(CachePolicy.ENABLED)       // In-memory cache
        .diskCachePolicy(CachePolicy.ENABLED)         // Disk cache
        .size(Size.ORIGINAL)                          // Không scale up không cần thiết
        .build(),
    contentDescription = "Ảnh đại diện",
    modifier = Modifier.size(96.dp).clip(CircleShape),
    contentScale = ContentScale.Crop
)
```

### 4. StateFlow — chỉ recompose khi value thay đổi

```kotlin
// ✅ Tốt: StateFlow.collectAsState() chỉ trigger recompose khi value thực sự thay đổi
val episodesState by viewModel.episodes.collectAsState()

// ✅ Tốt: derivedStateOf cho computed state
val hasContent by remember {
    derivedStateOf { episodesState is UiState.Success }
}
```

### 5. remember và rememberSaveable

```kotlin
// remember — tái sử dụng qua recompositions (không qua rotation)
var showDeleteDialog by remember { mutableStateOf(false) }

// rememberSaveable — sống sót qua screen rotation và process death
var inputText by rememberSaveable { mutableStateOf("") }
var selectedTone by rememberSaveable { mutableStateOf(ToneLevel.BALANCED.name) }
```

### 6. Gemini API — Timeout configuration

```kotlin
// GeneratorRepository — tránh ANR khi Gemini chậm
val connection = url.openConnection() as HttpURLConnection
connection.connectTimeout = 30_000   // 30 giây connect timeout
connection.readTimeout = 60_000      // 60 giây read timeout (Gemini có thể chậm)
```

Tất cả IO operations chạy trong `viewModelScope.launch` với `Dispatchers.IO` — không block Main thread.

### 7. Hilt Singleton scope

```kotlin
// AppModule.kt — SupabaseClient là singleton
@Provides
@Singleton
fun provideSupabaseClient(): SupabaseClient { ... }

// Repositories inject SupabaseClient — cũng effectively singleton
// Tránh tạo nhiều HTTP connections không cần thiết
```

---

## Điểm hiệu năng cần cải thiện (Sprint 5)

| Vấn đề | Mức độ | Giải pháp đề xuất |
|--------|-------|------------------|
| Không có pagination trong Feed | Trung bình | Load 20 items/lần, load thêm khi scroll đến cuối (Paging 3 library) |
| Không có offline cache | Cao | Room Database để cache episodes, personas |
| Gemini response không được cache | Thấp | Cache GeneratedContent trong database theo topic hash |
| Avatar không resize trước khi upload | Trung bình | Compress + resize về max 512x512 trước khi upload lên Storage |
| `PREDEFINED_TAGS` hardcode trong memory | Thấp | OK cho hiện tại, có thể fetch từ server nếu tags cần thay đổi |

---

## Bảo mật API Keys

### Phân loại và mức độ nhạy cảm

| Key | Mức độ nhạy cảm | Lưu ở đâu | Có trong APK? |
|-----|---------------|----------|-------------|
| `SUPABASE_URL` | Public | Hardcode trong `SupabaseClient.kt` | Có (OK) |
| `SUPABASE_ANON_KEY` | Semi-public | `BuildConfig` từ `local.properties` | Có (acceptable) |
| `GEMINI_API_KEY` | Private | `BuildConfig` từ `local.properties` | Có (rủi ro trung bình) |

### Tại sao SUPABASE_ANON_KEY OK khi có trong APK?

Supabase anon key là public key có giới hạn qua **Row-Level Security (RLS)**:
- Mỗi user chỉ đọc/ghi data của mình
- Không thể đọc data của người khác dù có key
- Đây là thiết kế intentional của Supabase

### Rủi ro GEMINI_API_KEY trong APK

Android APK có thể bị decompile bằng jadx hoặc apktool. Key trong `BuildConfig` nằm dưới dạng string constant trong bytecode.

**Giải pháp theo thứ tự ưu tiên:**

1. **Tốt nhất (Production):** Chuyển Gemini call lên Supabase Edge Function
   ```typescript
   // supabase/functions/generate-talk-show/index.ts
   const GEMINI_KEY = Deno.env.get("GEMINI_API_KEY")  // Server-side only
   ```

2. **Hiện tại (Development):** Key trong `BuildConfig` — chỉ dùng cho phát triển
   - R8/ProGuard obfuscate tên class nhưng không encrypt string constants
   - Giới hạn rate limit trong Google Cloud Console
   - Rotate key định kỳ

3. **Giải pháp trung gian:** Gọi qua backend proxy tự build (không cần Supabase Edge Function)

### Network Security Config

```xml
<!-- app/src/main/res/xml/network_security_config.xml -->
<network-security-config>
    <domain-config cleartextTrafficPermitted="false">
        <domain includeSubdomains="true">supabase.co</domain>
        <domain includeSubdomains="true">generativelanguage.googleapis.com</domain>
    </domain-config>
    <!-- Cho phép HTTP chỉ với localhost (Supabase local dev) -->
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="false">127.0.0.1</domain>
        <domain includeSubdomains="false">10.0.2.2</domain>
    </domain-config>
</network-security-config>
```

Chặn HTTP cleartext cho production domains — chỉ cho phép HTTPS.

### .gitignore — Các file quan trọng phải ignore

```gitignore
# Secrets — TUYỆT ĐỐI KHÔNG COMMIT
local.properties
*.env
keystore.properties
google-services.json

# Keystore files
*.jks
*.keystore

# Build outputs
build/
.gradle/
app/build/

# Android Studio
.idea/
*.iml
```

`local.properties.example` đã được commit vào repo — dùng làm mẫu khi setup môi trường mới (xem `03-cai-dat.md`).

---

## ProGuard / R8 Rules (Sprint 5 — Cần hoàn thiện)

```proguard
# app/proguard-rules.pro

# Supabase-kt — giữ nguyên serialization classes
-keep class io.github.jan.** { *; }
-keepclassmembers class io.github.jan.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class com.phuocpham.pdspyseaitalkshow.**$$serializer { *; }
-keepclassmembers class com.phuocpham.pdspyseaitalkshow.** {
    *** Companion;
}

# Data models (không obfuscate — cần cho JSON parsing)
-keep class com.phuocpham.pdspyseaitalkshow.data.model.** { *; }

# Hilt
-keep class dagger.hilt.** { *; }
-keep @dagger.hilt.android.HiltAndroidApp class * { *; }

# Ktor
-keep class io.ktor.** { *; }
```

---

## Monitoring và observability

### Supabase Dashboard
- **Database → Table Editor:** Xem data realtime
- **Authentication → Users:** Theo dõi số user đăng ký
- **Storage → Buckets → avatars:** Xem files đã upload
- **Settings → API → Usage:** Theo dõi quota (free tier: 500MB DB, 1GB Storage, 5GB bandwidth)

### Android Studio Profiler
```
View → Tool Windows → Profiler → chọn process app
├── CPU Profiler: phát hiện main thread blocking
├── Memory Profiler: phát hiện memory leaks
├── Network Profiler: xem HTTP requests/responses
└── Energy Profiler: tối ưu battery usage
```

### Gemini API Monitoring
- [Google Cloud Console → APIs & Services → Credentials](https://console.cloud.google.com)
- Thiết lập quota alerts khi gần vượt free tier
- Xem request count và error rate

---

## Quản lý dự án — Sprint Plan chi tiết

### Sprint 1 — Foundation (Completed)
- [x] Cập nhật `libs.versions.toml` với 15+ dependencies
- [x] Cấu hình `app/build.gradle.kts`: Hilt, KSP, Serialization, BuildConfig
- [x] `TalkShowApplication` (`@HiltAndroidApp`)
- [x] Supabase client setup + Auth
- [x] Navigation + Material3 Theme (purple #6C5CE7)
- [x] LoginScreen + RegisterScreen

### Sprint 2 — Core Features (Completed)
- [x] `Models.kt`: 15 data classes + enums + `UiState<T>`
- [x] 6 Repositories: Auth, Profile, Persona, Episode, Generator, Feed
- [x] `AppModule.kt` Hilt providers
- [x] 6 ViewModels với StateFlow
- [x] GeneratorScreen + Gemini REST API integration
- [x] TalkShowOutput component

### Sprint 3 — Content Management (Completed)
- [x] EpisodeListScreen (filter by mood/tags, sort)
- [x] EpisodeDetailScreen (TalkShowOutput + CommentSection)
- [x] PersonaListScreen (LazyVerticalGrid 2 cột)
- [x] PersonaBuilderScreen (create + edit mode)
- [x] SaveEpisodeDialog (mood, tags, public toggle)

### Sprint 4 — Social + Profile (Completed)
- [x] FeedScreen (public episodes, like, share)
- [x] CommentSection component
- [x] ProfileScreen + avatar upload (Supabase Storage)
- [x] EpisodeCard (shared component, showSocialActions param)

### Sprint 5 — Polish (In Progress)
- [x] Optimistic updates: `FeedViewModel.toggleLike()` cập nhật `likeCount` + `isLikedByMe` ngay
- [x] Optimistic toggle public trong `EpisodeDetailScreen`
- [x] `SaveEpisodeDialog`: `ExposedDropdownMenuBox` cho Mood, Checkbox multi-select cho Tags, error hiển thị trong dialog
- [x] `PersonaBuilderScreen`: `Toast.makeText` thay Snackbar, navigate ngay sau lưu
- [x] `EpisodeListScreen`: confirmation dialog trước khi xóa tập
- [x] `ProfileScreen`: `DatePickerDialog` Material3, bỏ id khỏi AccountInfoCard
- [x] `EpisodeCard`: hiển thị `author.email`, nút delete icon đỏ với `onDelete` callback
- [x] `FeedRepository.getComments()`: enrich author email; `addComment()` trả về `Result<Unit>`
- [x] Insert-then-fetch pattern cho `EpisodeRepository`, `PersonaRepository`, tag handling
- [x] `AppNavigation`: ViewModel scoping cho Personas và Episodes routes; `onBack` gọi `loadEpisodes()`
- [x] `.gitignore`: thêm `*.env`, `keystore.properties`, `google-services.json`; tạo `local.properties.example`
- [ ] Unit tests: AuthViewModel, GeneratorViewModel, EpisodeViewModel
- [ ] UI tests: LoginScreen, GeneratorScreen
- [ ] ProGuard rules hoàn chỉnh
- [ ] App icon + splash screen (SplashScreen API)
- [ ] Error handling toàn diện (network error, timeout, parse error)
- [ ] Pagination cho FeedScreen (Paging 3)
- [ ] Offline cache với Room Database

### Sprint 6 — Future (Planned)
- [ ] Chuyển Gemini call lên Supabase Edge Function (bảo mật production)
- [ ] Push notifications (Firebase Cloud Messaging)
- [ ] Search episodes theo topic
- [ ] Social sharing (Share Intent thay vì chỉ copy clipboard)
- [ ] Play Store release

---

## Rủi ro và biện pháp giảm thiểu

| Rủi ro | Xác suất | Tác động | Biện pháp |
|--------|---------|---------|----------|
| Gemini API chậm (> 20s) | Trung bình | Cao | Timeout 60s; loading indicator rõ ràng; thông báo lỗi thân thiện "AI đang bận, thử lại sau" |
| Gemini API down | Thấp | Cao | Error state với nút "Thử lại"; cân nhắc fallback prompt đơn giản hơn |
| GEMINI_API_KEY bị lộ trong APK | Thấp | Cao | Rate limit trong Google Cloud Console; rotate key định kỳ; chuyển sang Edge Function khi production |
| Supabase free tier quota | Thấp | Cao | Monitor dashboard; upgrade plan khi >80% quota |
| Supabase-kt v3.1.4 breaking changes | Thấp | Trung bình | Pin version; kiểm tra changelog trước khi nâng cấp |
| Android version fragmentation | Trung bình | Thấp | minSdk=26 bao phủ >96% thiết bị Android đang dùng (theo Google Play Console) |
| Memory leak trong ViewModel | Thấp | Trung bình | Dùng `viewModelScope` — tự cancel khi ViewModel cleared; không hold Activity reference |
| JSON parse error từ Gemini | Trung bình | Trung bình | try/catch khi parse; retry với prompt khác nếu format sai |
