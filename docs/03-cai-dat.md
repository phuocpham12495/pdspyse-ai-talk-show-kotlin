# Hướng Dẫn Cài Đặt & DevOps

**Vai trò:** Kỹ Sư DevOps
**Dấu thời gian:** 2026-03-30

---

## Yêu cầu tiên quyết

| Công cụ | Phiên bản tối thiểu | Ghi chú |
|---------|-------------------|---------|
| Android Studio | Ladybug 2024.2+ | Khuyên dùng Meerkat 2025.1+ |
| JDK | 17+ | Android Studio đã đi kèm JDK 17 |
| Android SDK | API 26+ (Android 8.0) | minSdk = 26 trong `app/build.gradle.kts` |
| Kotlin | 2.2.10 | Được quản lý tự động bởi Gradle |
| Git | Bất kỳ | Để clone repository |
| Supabase project | Đang hoạt động | URL: `https://tvearuykhzwtbpzzomvr.supabase.co` |
| Gemini API key | - | [Lấy tại Google AI Studio](https://aistudio.google.com/app/apikey) |

---

## Các bước cài đặt

### Bước 1: Lấy source code

```bash
# Nếu chưa clone
git clone <repository-url>
cd pdspyse-ai-talk-show-kotlin

# Hoặc mở thư mục đã có sẵn trong Android Studio:
# File → Open → chọn thư mục pdspyse-ai-talk-show-kotlin
```

### Bước 2: Cấu hình local.properties

```bash
# Sao chép file mẫu
cp local.properties.example local.properties
```

Mở `local.properties` và điền thông tin:

```properties
# Android SDK (Android Studio tự điền khi mở project lần đầu)
sdk.dir=C\:\\Users\\YourName\\AppData\\Local\\Android\\Sdk

# Supabase — lấy từ dashboard: Settings → API → anon public key
SUPABASE_ANON_KEY=eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...

# Gemini — lấy tại https://aistudio.google.com/app/apikey
GEMINI_API_KEY=AIzaSy...
```

> **QUAN TRỌNG:** KHÔNG commit `local.properties` lên git. File này đã có trong `.gitignore`.
> File `.gitignore` cũng bảo vệ thêm: `*.env`, `keystore.properties`, `google-services.json`.
> Supabase URL không phải secret, đã hardcode trong `SupabaseClient.kt`:
> `https://tvearuykhzwtbpzzomvr.supabase.co`

### Bước 3: Đồng bộ Gradle

**Trong Android Studio:**
1. Nhấn **Sync Now** khi xuất hiện thông báo ở thanh trên cùng
2. Hoặc: **File → Sync Project with Gradle Files**
3. Chờ Gradle tải về tất cả dependencies (lần đầu có thể mất 5-10 phút)

**Từ command line:**
```bash
./gradlew dependencies
```

### Bước 4: Chạy ứng dụng

**Từ Android Studio:**
1. Chọn thiết bị hoặc emulator trong dropdown trên toolbar
2. Nhấn **Run** (nút tam giác xanh ▶)

**Từ command line:**
```bash
# Cài debug build lên thiết bị/emulator đang kết nối
./gradlew installDebug

# Khởi động Activity sau khi cài
adb shell am start -n com.phuocpham.pdspyseaitalkshow/.MainActivity
```

---

## Bảng tham chiếu biến môi trường

| Biến | Vị trí lưu | Bắt buộc | Mô tả |
|------|-----------|---------|-------|
| `sdk.dir` | `local.properties` | Tự động | Đường dẫn Android SDK (Android Studio điền) |
| `SUPABASE_ANON_KEY` | `local.properties` | Bắt buộc | Supabase anonymous key (semi-public, RLS bảo vệ) |
| `GEMINI_API_KEY` | `local.properties` | Bắt buộc | Google Gemini API key (private, không commit) |

**Các file bị ignore trong .gitignore (cập nhật 2026-03-30):**
```gitignore
# Secrets
local.properties
*.env
keystore.properties
google-services.json

# Keystore
*.jks
*.keystore
```

`local.properties.example` đã được tạo và commit vào repo — dùng làm mẫu khi setup môi trường mới.

**Cách `app/build.gradle.kts` đọc keys:**
```kotlin
// Đọc local.properties bằng java.util.Properties
val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) load(localPropertiesFile.inputStream())
}

android {
    buildFeatures { buildConfig = true }
    defaultConfig {
        buildConfigField("String", "SUPABASE_ANON_KEY",
            "\"${localProperties.getProperty("SUPABASE_ANON_KEY", "")}\"")
        buildConfigField("String", "GEMINI_API_KEY",
            "\"${localProperties.getProperty("GEMINI_API_KEY", "")}\"")
    }
}
```

**Trong Kotlin code, các giá trị này được truy cập qua:**
```kotlin
BuildConfig.SUPABASE_ANON_KEY   // → Supabase client
BuildConfig.GEMINI_API_KEY      // → Gemini API URL query parameter
```

---

## Build cho Production

```bash
# Release APK (cần cấu hình signing)
./gradlew assembleRelease

# AAB (Android App Bundle) cho Google Play
./gradlew bundleRelease
```

**Cấu hình signing trong `app/build.gradle.kts`:**
```kotlin
signingConfigs {
    create("release") {
        storeFile = file("keystore.jks")
        storePassword = localProperties.getProperty("KEYSTORE_PASSWORD")
        keyAlias = localProperties.getProperty("KEY_ALIAS")
        keyPassword = localProperties.getProperty("KEY_PASSWORD")
    }
}
buildTypes {
    release {
        isMinifyEnabled = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        signingConfig = signingConfigs.getByName("release")
    }
}
```

> Lưu ý: Thông tin keystore (`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) cũng lưu trong `local.properties` và được bảo vệ bởi `.gitignore`. Không sử dụng file `keystore.properties` riêng (đã thêm vào gitignore).

---

## Cấu trúc thư mục đầy đủ

```
pdspyse-ai-talk-show-kotlin/
├── app/
│   ├── build.gradle.kts              # App-level build config, dependencies
│   ├── proguard-rules.pro            # ProGuard/R8 rules cho release
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # Permissions, activity, application name
│       │   ├── java/com/phuocpham/pdspyseaitalkshow/
│       │   │   ├── TalkShowApplication.kt        # @HiltAndroidApp
│       │   │   ├── MainActivity.kt               # Entry point, @AndroidEntryPoint
│       │   │   ├── data/
│       │   │   │   ├── model/
│       │   │   │   │   └── Models.kt             # Data classes, enums, UiState<T>
│       │   │   │   ├── remote/
│       │   │   │   │   └── SupabaseClient.kt     # createSupabaseClient singleton
│       │   │   │   └── repository/
│       │   │   │       ├── AuthRepository.kt     # signIn, signUp, signOut
│       │   │   │       ├── ProfileRepository.kt  # getProfile, updateProfile, uploadAvatar
│       │   │   │       ├── PersonaRepository.kt  # getPersonas, createPersona (insert-then-fetch), update, delete
│       │   │   │       ├── EpisodeRepository.kt  # getEpisodes, saveEpisode (insert-then-fetch), delete, togglePublic
│       │   │   │       ├── GeneratorRepository.kt # Gemini REST via HttpURLConnection
│       │   │   │       └── FeedRepository.kt     # getPublicEpisodes, toggleLike, getComments (enrich email), addComment
│       │   │   ├── di/
│       │   │   │   └── AppModule.kt              # @Provides SupabaseClient + Repositories
│       │   │   ├── ui/
│       │   │   │   ├── navigation/
│       │   │   │   │   └── AppNavigation.kt      # NavHost, BottomNavigation, routes, ViewModel scoping
│       │   │   │   ├── screen/
│       │   │   │   │   ├── auth/
│       │   │   │   │   │   ├── LoginScreen.kt
│       │   │   │   │   │   └── RegisterScreen.kt
│       │   │   │   │   ├── generator/
│       │   │   │   │   │   └── GeneratorScreen.kt  # SaveEpisodeDialog: ExposedDropdownMenuBox + checkboxes
│       │   │   │   │   ├── episodes/
│       │   │   │   │   │   ├── EpisodeListScreen.kt    # Delete với confirmation dialog
│       │   │   │   │   │   └── EpisodeDetailScreen.kt  # Optimistic togglePublic
│       │   │   │   │   ├── personas/
│       │   │   │   │   │   ├── PersonaListScreen.kt
│       │   │   │   │   │   └── PersonaBuilderScreen.kt  # Toast thay Snackbar; navigate ngay sau lưu
│       │   │   │   │   ├── feed/
│       │   │   │   │   │   └── FeedScreen.kt
│       │   │   │   │   └── profile/
│       │   │   │   │       └── ProfileScreen.kt    # DatePickerDialog; không hiện ID
│       │   │   │   ├── component/
│       │   │   │   │   ├── TalkShowOutput.kt     # Shared: GeneratorScreen + EpisodeDetailScreen
│       │   │   │   │   ├── EpisodeCard.kt        # Shared: EpisodeListScreen + FeedScreen; hiện author.email
│       │   │   │   │   └── CommentSection.kt     # Shared: EpisodeDetailScreen
│       │   │   │   └── theme/
│       │   │   │       ├── Color.kt              # Purple #6C5CE7, brand colors
│       │   │   │       ├── Type.kt               # Typography
│       │   │   │       └── Theme.kt              # PdspyseAITalkShowTheme, dark mode
│       │   │   └── viewmodel/
│       │   │       ├── AuthViewModel.kt
│       │   │       ├── ProfileViewModel.kt
│       │   │       ├── PersonaViewModel.kt
│       │   │       ├── EpisodeViewModel.kt
│       │   │       ├── GeneratorViewModel.kt
│       │   │       └── FeedViewModel.kt          # toggleLike với optimistic update (likeCount + isLikedByMe)
│       │   └── res/
│       │       ├── values/
│       │       │   └── strings.xml
│       │       └── xml/
│       │           └── network_security_config.xml  # Block HTTP cleartext
│       ├── test/                      # Unit tests (JVM)
│       └── androidTest/               # Instrumented tests (device/emulator)
├── gradle/
│   └── libs.versions.toml             # Version catalog — tất cả versions tập trung
├── build.gradle.kts                   # Root build file
├── settings.gradle.kts                # Module includes
├── local.properties                   # API keys (KHÔNG commit)
├── local.properties.example           # Mẫu config (commit được)
├── .gitignore                         # Bao gồm: *.env, keystore.properties, google-services.json
└── docs/                              # Tài liệu tiếng Việt
```

---

## Các lệnh Gradle hữu ích

```bash
# Chạy unit tests
./gradlew test

# Chạy lint
./gradlew lint

# Build debug APK
./gradlew assembleDebug

# Xem dependency tree
./gradlew app:dependencies

# Xóa build cache (khi gặp lỗi kỳ lạ)
./gradlew clean

# Build và cài đặt debug
./gradlew installDebug
```

---

## Khởi động Supabase local (tùy chọn)

Nếu muốn phát triển offline với Supabase local thay vì cloud:

```bash
# Cài Supabase CLI
npm install -g supabase

# Khởi động local Supabase (Docker cần chạy)
supabase start

# Chạy migrations và seed data
supabase db reset

# Xem local URL và anon key
supabase status
```

Cập nhật `SupabaseClient.kt` với URL local:
```kotlin
supabaseUrl = "http://127.0.0.1:54321"
supabaseKey = "<local-anon-key từ supabase status>"
```

---

## Xử lý lỗi thường gặp khi cài đặt

| Lỗi | Nguyên nhân | Giải pháp |
|-----|------------|----------|
| `BuildConfig.SUPABASE_ANON_KEY` rỗng | `local.properties` chưa có key | Kiểm tra và điền đúng key |
| Gradle sync failed — download timeout | Mạng chậm | Thử lại hoặc dùng VPN |
| `Could not find com.google.dagger:hilt` | Gradle cache bị hỏng | `./gradlew clean` rồi sync lại |
| KSP error khi build | Kotlin version không khớp | Kiểm tra `ksp = "2.2.10-1.0.29"` trong `libs.versions.toml` |
| `UnauthorizedException` khi login | Supabase anon key sai | Kiểm tra key từ Supabase dashboard → Settings → API |
| Network error trên emulator | API level < 26 | Dùng emulator API 26+ (minSdk) |
