# Tài Liệu Pdspyse AI Talk Show (Android)

Tài liệu kỹ thuật đầy đủ bằng tiếng Việt, được tổ chức theo các vai trò từ CLAUDE.md.

**Cập nhật lần cuối:** 2026-03-31

---

## Danh sách tài liệu

| File | Vai trò | Nội dung |
|------|---------|---------|
| [01-tong-quan.md](01-tong-quan.md) | Người Quan Sát Xây Dựng + Điều Phối Viên Giáo Dục + Mentor | Tổng quan, nhật ký xây dựng, cây component, khái niệm học |
| [02-kien-truc.md](02-kien-truc.md) | Kiểm Toán Kiến Trúc + Mentor Lập Trình Viên Cao Cấp | ADR decisions, dependency graph, luồng state |
| [03-cai-dat.md](03-cai-dat.md) | Kỹ Sư DevOps | Hướng dẫn cài đặt, env vars, build commands, cấu trúc thư mục |
| [04-database.md](04-database.md) | Người Viết Kỹ Thuật | Schema SQL, RLS policies, triggers, storage |
| [05-api.md](05-api.md) | Người Viết Kỹ Thuật | API endpoints, request/response schemas, mã lỗi |
| [06-ui-screens.md](06-ui-screens.md) | Mentor Lập Trình Viên | UI screens, state flows, navigation, components |
| [07-kiem-thu.md](07-kiem-thu.md) | Kiến Trúc Sư QA | Unit tests, integration tests, E2E scenarios, CI/CD |
| [08-hieu-suat.md](08-hieu-suat.md) | Kỹ Sư Hiệu Năng | Chỉ số hiệu năng, bảo mật, sprint plan, rủi ro |

---

## Tổng quan kỹ thuật nhanh

| Hạng mục | Giá trị |
|---------|---------|
| Nền tảng | Android (minSdk 26, targetSdk 35) |
| Ngôn ngữ | Kotlin 2.2.10 |
| UI | Jetpack Compose + Material Design 3 |
| DI | Hilt 2.56.2 |
| Backend | Supabase-kt v3.1.4 (postgrest, auth, storage) |
| AI | Gemini REST API qua `HttpURLConnection` |
| Navigation | Navigation Compose 2.9.0 |
| Image | Coil 2.7.0 |
| Architecture | MVVM + Repository Pattern |

---

## Bắt đầu nhanh

```bash
# 1. Sao chép config
cp local.properties.example local.properties

# 2. Điền API keys vào local.properties
#    SUPABASE_ANON_KEY=...
#    GEMINI_API_KEY=...

# 3. Mở trong Android Studio → File → Open → chọn thư mục dự án

# 4. Sync Gradle (Sync Now hoặc File → Sync Project with Gradle Files)

# 5. Run app (chọn emulator/device → nhấn Run ▶)
```

Xem hướng dẫn chi tiết tại [03-cai-dat.md](03-cai-dat.md).

---

## Kế hoạch triển khai (Quản Lý Dự Án)

### Phân tích tính năng theo mức ưu tiên

| Tính năng | Ưu tiên | Trạng thái | Module |
|-----------|---------|-----------|--------|
| Đăng nhập / Đăng ký | P0 | ✅ Hoàn thành | AuthViewModel, LoginScreen, RegisterScreen |
| Tạo talk show AI | P0 | ✅ Hoàn thành | GeneratorViewModel, GeneratorScreen |
| Quản lý nhân vật (Persona) | P0 | ✅ Hoàn thành | PersonaViewModel, PersonaListScreen, PersonaBuilderScreen |
| Danh sách và chi tiết tập | P0 | ✅ Hoàn thành | EpisodeViewModel, EpisodeListScreen, EpisodeDetailScreen |
| Feed cộng đồng (Likes + Comments) | P1 | ✅ Hoàn thành | FeedViewModel, FeedScreen, CommentSection |
| Hồ sơ người dùng + upload avatar | P1 | ✅ Hoàn thành | ProfileViewModel, ProfileScreen |
| Unit tests ViewModels | P2 | Chưa viết | app/src/test/ |
| UI tests màn hình chính | P2 | Chưa viết | app/src/androidTest/ |
| ProGuard / R8 rules | P2 | Cần hoàn thiện | app/proguard-rules.pro |
| Offline cache (Room) | P3 | Chưa thực hiện | - |
| Push notifications | P3 | Chưa thực hiện | - |
| App icon + splash screen | P2 | Chưa thực hiện | res/mipmap, SplashScreen API |

### Phân rã theo sprint

| Sprint | Mục tiêu | Trạng thái |
|--------|---------|-----------|
| Sprint 1 — Foundation | Gradle, Supabase auth, Navigation, Theme | ✅ |
| Sprint 2 — Core Features | Models, Repositories, ViewModels, Generator + Gemini | ✅ |
| Sprint 3 — Content Management | Episode CRUD, Persona CRUD, Save flow | ✅ |
| Sprint 4 — Social + Profile | Feed, Likes, Comments, Avatar upload | ✅ |
| Sprint 5 — Polish | Tests, ProGuard, App icon, Error handling | Đang thực hiện |

### Đồ thị phụ thuộc giữa các module

```
AppModule (Hilt)
├── SupabaseClient (singleton)
│   ├── AuthRepository ← AuthViewModel ← LoginScreen / RegisterScreen
│   ├── ProfileRepository ← ProfileViewModel ← ProfileScreen
│   ├── PersonaRepository ← PersonaViewModel ← PersonaListScreen / PersonaBuilderScreen
│   │                     (PersonaViewModel scoped to "Personas" route — dùng chung list + builder)
│   ├── EpisodeRepository ← EpisodeViewModel ← EpisodeListScreen / EpisodeDetailScreen
│   │                     (EpisodeViewModel scoped to "Episodes" route — dùng chung với detail)
│   │                     ← GeneratorViewModel ← GeneratorScreen
│   ├── GeneratorRepository ← GeneratorViewModel ← GeneratorScreen
│   └── FeedRepository ← FeedViewModel ← FeedScreen / EpisodeDetailScreen
└── (Gemini REST via HttpURLConnection — không cần Hilt module riêng)
    └── GeneratorRepository → GeneratorViewModel
```

### Đánh giá rủi ro

| Rủi ro | Xác suất | Tác động | Biện pháp giảm thiểu |
|--------|---------|---------|---------------------|
| Gemini API chậm / timeout | Trung bình | Cao | Timeout 60s, hiển thị loading rõ ràng, thông báo lỗi thân thiện |
| Supabase anon key bị lộ trong APK | Thấp | Trung bình | Key là semi-public (RLS bảo vệ data), theo dõi usage dashboard |
| GEMINI_API_KEY trong APK | Thấp | Cao | Khuyến nghị chuyển sang Supabase Edge Function khi production |
| Supabase quota vượt free tier | Thấp | Cao | Monitor dashboard, upgrade plan khi cần |
| Supabase-kt API thay đổi | Thấp | Trung bình | Pin phiên bản 3.1.4, kiểm tra changelog trước khi nâng cấp |
| Android version fragmentation | Trung bình | Thấp | minSdk=26 bao phủ >95% thiết bị Android hiện dùng |
