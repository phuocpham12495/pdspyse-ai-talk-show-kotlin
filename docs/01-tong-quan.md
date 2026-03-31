# Nhật Ký Xây Dựng — Tổng Quan Dự Án

**Dấu thời gian:** 2026-03-30
**Vai trò:** Người Quan Sát Xây Dựng + Mentor Lập Trình Viên Cao Cấp + Điều Phối Viên Giáo Dục

---

## Tổng quan ứng dụng

| Thuộc tính | Giá trị |
|----------|---------|
| Tên ứng dụng | Pdspyse AI Talk Show |
| Package | `com.phuocpham.pdspyseaitalkshow` |
| Nền tảng | Android (Kotlin + Jetpack Compose) |
| minSdk | 26 (Android 8.0 Oreo) |
| targetSdk | 35 (Android 15) |
| Ngôn ngữ nội dung | Tiếng Việt |
| Nguồn gốc | Chuyển đổi từ React web app (Vite + Ant Design) |

**Mô tả:** Ứng dụng Android tạo buổi talk show AI với các nhân vật tùy chỉnh thảo luận về chủ đề do người dùng chọn. Sử dụng Google Gemini REST API để tạo nội dung tiếng Việt tự nhiên, Supabase làm backend (xác thực + CSDL + lưu trữ), và Jetpack Compose cho giao diện khai báo (declarative UI).

---

## Tính năng chính

| Tính năng | Mô tả | Màn hình |
|-----------|-------|---------|
| Xác thực người dùng | Email/password qua Supabase Auth | `LoginScreen`, `RegisterScreen` |
| Tạo Talk Show | Nhập chủ đề, chọn phong cách/độ dài/nhân vật → Gemini API tạo nội dung | `GeneratorScreen` |
| Quản lý tập | Xem, lọc theo mood/tag, sắp xếp, xóa (với confirmation dialog), toggle công khai/riêng tư | `EpisodeListScreen`, `EpisodeDetailScreen` |
| Quản lý nhân vật | CRUD nhân vật tùy chỉnh với từ khóa tính cách; 5 nhân vật mặc định | `PersonaListScreen`, `PersonaBuilderScreen` |
| Cộng đồng | Bảng tin tập công khai, thích (toggle + optimistic update), bình luận (hiển thị email tác giả), chia sẻ | `FeedScreen`, `EpisodeDetailScreen` |
| Hồ sơ cá nhân | Upload ảnh đại diện lên Supabase Storage, chỉnh sửa tên/ngày sinh (DatePickerDialog) | `ProfileScreen` |

---

## Quyết định thiết kế chính

### Tại sao Jetpack Compose?
- Declarative UI tương tự React — giảm độ phức tạp khi chuyển đổi logic từ web app
- Material Design 3 cung cấp hệ thống màu sắc, typography, và component đồng nhất
- Hỗ trợ tốt dark mode, animations, và Compose-native navigation
- Tích hợp mượt mà với `hiltViewModel()`, `collectAsState()`, `rememberLauncherForActivityResult()`

### Tại sao Hilt (Dependency Injection)?
- Quản lý lifecycle của `SupabaseClient` an toàn (singleton)
- Compile-time verification — lỗi DI được phát hiện lúc build, không phải runtime
- `@HiltViewModel` cho phép inject repository vào ViewModel dễ dàng
- `hiltViewModel()` trong Composable rất tiện, không cần truyền tay qua tham số

### Tại sao giữ nguyên Supabase?
- Tái sử dụng schema PostgreSQL, RLS policies, trigger, và dữ liệu từ React app
- Supabase Kotlin SDK v3.1.4 hỗ trợ đầy đủ: auth, postgrest, storage
- Không cần migration dữ liệu hay viết lại backend

### Tại sao Gemini REST API qua HttpURLConnection thay vì SDK?
- Tránh thêm dependency nặng (google-generativeai Kotlin SDK)
- `HttpURLConnection` đã có sẵn trong JDK, không cần thêm thư viện
- Kiểm soát hoàn toàn request/response JSON
- `GEMINI_API_KEY` được nhúng vào `BuildConfig` từ `local.properties` (không commit git)

---

## Phân cấp component (Component Tree)

```
TalkShowApplication (@HiltAndroidApp)
└── MainActivity (@AndroidEntryPoint)
    └── PdspyseAITalkShowTheme (Material3, purple #6C5CE7)
        └── AppNavigation (NavHost + BottomNavigation)
            ├── [Auth screens — không có bottom nav]
            │   ├── LoginScreen
            │   │   └── AuthViewModel (Hilt)
            │   └── RegisterScreen
            │       └── AuthViewModel (Hilt)
            │
            └── [Main screens — có bottom nav 5 tab]
                ├── GeneratorScreen                    [tab: Generator]
                │   ├── TopicTextField
                │   ├── ToneSelector (FilterChip × 3)
                │   ├── LengthSelector (FilterChip × 3)
                │   ├── PersonaSelector (FilterChip list)
                │   ├── TalkShowOutput (component dùng chung)
                │   │   ├── IntroCard (gradient)
                │   │   ├── DiscussionTimeline (bubble chat)
                │   │   ├── HighlightsCard (danh sách điểm nổi bật)
                │   │   └── SummaryCard
                │   └── SaveEpisodeDialog (AlertDialog)
                │       ├── MoodSelector (ExposedDropdownMenuBox — single select)
                │       ├── TagSelector (multi-select với checkboxes)
                │       ├── PublicToggle (Switch)
                │       └── ErrorText (hiển thị lỗi ngay trong dialog)
                │
                ├── EpisodeListScreen                  [tab: Episodes]
                │   ├── FilterBar (mood, tags)
                │   └── LazyColumn → EpisodeCard (list)
                │       └── DeleteButton → ConfirmationDialog
                │
                ├── PersonaListScreen                  [tab: Personas]
                │   └── LazyVerticalGrid (2 cột) → PersonaCard
                │       ├── [default] Star icon, no edit/delete
                │       └── [custom] Edit + Delete buttons
                │   (PersonaViewModel scoped to Personas route)
                │
                ├── FeedScreen                         [tab: Feed]
                │   └── LazyColumn → EpisodeCard (showSocialActions=true)
                │       ├── Like toggle (optimistic: likeCount + isLikedByMe cập nhật ngay)
                │       ├── Comment → navigate EpisodeDetail
                │       └── Share → clipboard + Snackbar
                │
                └── ProfileScreen                      [tab: Profile]
                    ├── AsyncImage (Coil, CircleShape)
                    ├── AvatarUploadButton
                    ├── DisplayNameField
                    ├── DateOfBirthField (DatePickerDialog — Material3)
                    └── SignOutButton
                    (AccountInfoCard không hiển thị ID nữa)

[Màn hình phụ — không có bottom nav]
├── EpisodeDetailScreen
│   ├── Header (topic, tags, mood)
│   ├── PublicToggle (chỉ owner; optimistic update _currentEpisode ngay)
│   ├── TalkShowOutput (component dùng chung)
│   └── CommentSection (component dùng chung)
│       ├── LazyColumn → CommentItem (hiển thị author.email)
│       └── CommentInput + SendButton
│   (EpisodeViewModel scoped to Episodes route; onBack gọi loadEpisodes() trước popBackStack)
└── PersonaBuilderScreen
    ├── NameField
    ├── DescriptionField
    ├── KeywordGrid (FilterChip từ PERSONA_KEYWORD_OPTIONS)
    └── (thông báo thành công qua Toast.makeText — không block; điều hướng ngay sau khi lưu)
```

---

## Chuỗi xây dựng theo thứ tự (Build Log)

| Bước | Thời gian | Mô tả | Lý do quyết định |
|------|----------|-------|-----------------|
| Phase 1 | 2026-03-29 | Cập nhật `libs.versions.toml` — thêm 15 dependencies mới | Khai báo tập trung version catalog, tránh conflict |
| Phase 2 | 2026-03-29 | Cập nhật `app/build.gradle.kts` — Hilt, KSP, Serialization plugins + BuildConfig | KSP nhanh hơn KAPT; BuildConfig cho phép nhúng API keys an toàn |
| Phase 3 | 2026-03-29 | Tạo `TalkShowApplication` (`@HiltAndroidApp`), cập nhật `MainActivity` | Hilt yêu cầu Application class; MainActivity là entry point duy nhất |
| Phase 4 | 2026-03-29 | `AndroidManifest.xml` — INTERNET permission + network security config | Yêu cầu tường minh permissions; block cleartext HTTP |
| Phase 5 | 2026-03-29 | `data/model/Models.kt` — 15 data classes + enums + sealed `UiState<T>` | Toàn bộ domain model tập trung một file; `UiState` đồng nhất state management |
| Phase 6 | 2026-03-29 | `data/remote/SupabaseClient.kt` — lazy singleton `createSupabaseClient` | Chỉ khởi tạo khi cần; keys từ BuildConfig |
| Phase 7 | 2026-03-29 | 6 Repositories: Auth, Profile, Persona, Episode, Generator, Feed | Repository pattern tách data source khỏi ViewModel; dễ mock khi test |
| Phase 8 | 2026-03-29 | `di/AppModule.kt` — Hilt `@Provides` cho tất cả dependencies | Single source of truth cho DI graph |
| Phase 9 | 2026-03-29 | 6 ViewModels với `StateFlow`: Auth, Generator, Episode, Persona, Feed, Profile | StateFlow survive configuration change; `collectAsState()` triggers recompose |
| Phase 10 | 2026-03-29 | Theme — màu purple `#6C5CE7`, dark mode, Typography | Giữ nhất quán với React app; Material3 dynamic color tắt để giữ brand color |
| Phase 11 | 2026-03-29 | `AppNavigation.kt` — NavHost + BottomNavigation + 9 routes | Compose Navigation tránh Fragment; routes như string constants |
| Phase 12 | 2026-03-29 | 9 screens: Login, Register, Generator, EpisodeList, EpisodeDetail, PersonaList, PersonaBuilder, Feed, Profile | Mỗi screen = 1 file, inject ViewModel qua `hiltViewModel()` |
| Phase 13 | 2026-03-29 | 3 shared components: TalkShowOutput, EpisodeCard, CommentSection | Tránh duplicate code; reuse tại nhiều màn hình |
| Phase 14 | 2026-03-29 | Tài liệu tiếng Việt trong `docs/` | Dễ bảo trì cho team Việt Nam |
| Phase 15 | 2026-03-30 | Cải thiện UX: optimistic updates, Toast thay Snackbar ở builder, DatePickerDialog, ExposedDropdownMenuBox, confirmation dialog khi xóa, author email trong comments, insert-then-fetch pattern cho Repositories | Cải thiện trải nghiệm người dùng và độ tin cậy dữ liệu |

---

## Khái niệm được minh họa (Dành cho học tập)

```json
{
  "tien_do_tong_the": "85%",
  "khai_niem_da_hoc": [
    {
      "khai_niem": "MVVM Architecture",
      "file_minh_hoa": ["*ViewModel.kt"],
      "ky_nang": "Tách biệt UI logic và business logic",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Hilt Dependency Injection",
      "file_minh_hoa": ["di/AppModule.kt", "@HiltViewModel", "@HiltAndroidApp"],
      "ky_nang": "DI compile-time, Android lifecycle-aware",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "StateFlow + Coroutines",
      "file_minh_hoa": ["viewmodel/*.kt"],
      "ky_nang": "Async programming, reactive state management",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Jetpack Compose",
      "file_minh_hoa": ["ui/screen/*.kt", "ui/component/*.kt"],
      "ky_nang": "Declarative UI, recomposition, remember/rememberSaveable",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Navigation Compose + ViewModel Scoping",
      "file_minh_hoa": ["ui/navigation/AppNavigation.kt"],
      "ky_nang": "Type-safe navigation, BottomNavigation, argument passing, ViewModel scoped to NavBackStackEntry",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Supabase Kotlin SDK v3.1.4",
      "file_minh_hoa": ["data/repository/*.kt"],
      "ky_nang": "Auth, PostgREST queries, Storage upload, suspend functions, insert-then-fetch pattern",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Sealed class UiState",
      "file_minh_hoa": ["data/model/Models.kt"],
      "ky_nang": "Exhaustive state modeling: Idle, Loading, Success, Error",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "REST API Integration (Gemini)",
      "file_minh_hoa": ["data/repository/GeneratorRepository.kt"],
      "ky_nang": "HttpURLConnection, JSON parsing, prompt engineering",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Image upload",
      "file_minh_hoa": ["data/repository/ProfileRepository.kt", "ui/screen/profile/ProfileScreen.kt"],
      "ky_nang": "ActivityResultContracts.GetContent, ContentResolver, byte array",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Row-Level Security (RLS)",
      "file_minh_hoa": ["docs/04-database.md"],
      "ky_nang": "PostgreSQL security, mỗi user chỉ đọc/ghi data của mình",
      "muc_do": "Đã áp dụng"
    },
    {
      "khai_niem": "Optimistic UI Updates",
      "file_minh_hoa": ["viewmodel/FeedViewModel.kt", "ui/screen/episodes/EpisodeDetailScreen.kt"],
      "ky_nang": "Cập nhật state ngay trên UI trước khi server xác nhận — trải nghiệm mượt mà hơn",
      "muc_do": "Thành thạo"
    },
    {
      "khai_niem": "Material3 DatePickerDialog",
      "file_minh_hoa": ["ui/screen/profile/ProfileScreen.kt"],
      "ky_nang": "Dùng DatePickerDialog của Material3 thay vì text input thủ công",
      "muc_do": "Thành thạo"
    }
  ],
  "khoang_trong_kien_thuc": [
    "Unit tests chưa được viết cho ViewModels và Repositories",
    "Chưa có offline caching (Room Database)",
    "Chưa có push notifications",
    "Chưa có ProGuard rules đầy đủ"
  ],
  "bai_tap_tiep_theo": [
    "Viết unit tests cho AuthViewModel và GeneratorViewModel",
    "Thêm Room Database để cache episodes cho offline mode",
    "Chuyển Gemini call lên Supabase Edge Function để bảo vệ API key tốt hơn",
    "Thêm pagination cho FeedScreen (lazy load khi scroll đến cuối)"
  ]
}
```
