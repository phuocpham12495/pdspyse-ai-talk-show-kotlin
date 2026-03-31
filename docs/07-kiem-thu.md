# Tài Liệu Kiểm Thử & CI/CD

**Vai trò:** Kiến Trúc Sư QA
**Dấu thời gian:** 2026-03-31

---

## Chiến lược kiểm thử

### Tháp kiểm thử (Testing Pyramid)

```
           /\
          /  \
         / UI \         ← Compose UI Tests (androidTest/)
        /  Tests \         Espresso + ComposeTestRule
       /----------\
      / Integration\    ← Repository Tests với Supabase test project
     /--------------\      hoặc mock HTTP client
    /  Unit Tests    \   ← ViewModel Tests (test/)
   /------------------\     JUnit5 + MockK + Turbine (StateFlow)
```

**Trạng thái hiện tại:**
- Unit tests: Chưa viết (đây là các mẫu test plan)
- Integration tests: Chưa viết
- UI tests: Chưa viết
- CI/CD pipeline: Cấu hình mẫu, chưa active

---

## Dependencies kiểm thử (từ app/build.gradle.kts)

```toml
# libs.versions.toml
junit = "4.13.2"
junitVersion = "1.2.1"
espressoCore = "3.6.1"
mockk = "1.13.10"
turbine = "1.1.0"
coroutines-test = "1.8.1"

[libraries]
junit = { group = "junit", name = "junit", version.ref = "junit" }
androidx-junit = { group = "androidx.test.ext", name = "junit", version.ref = "junitVersion" }
androidx-espresso-core = { group = "androidx.test.espresso", name = "espresso-core", version.ref = "espressoCore" }
compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }
mockk = { group = "io.mockk", name = "mockk", version.ref = "mockk" }
turbine = { group = "app.cash.turbine", name = "turbine", version.ref = "turbine" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines-test" }
```

```kotlin
// app/build.gradle.kts
dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
```

---

## 1. Unit Tests — ViewModel

**Vị trí:** `app/src/test/java/com/phuocpham/pdspyseaitalkshow/viewmodel/`

**Setup chung cho tất cả ViewModel tests:**
```kotlin
@ExtendWith(InstantTaskExecutorExtension::class)
abstract class ViewModelTestBase {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()   // Thay Dispatchers.Main bằng TestDispatcher
}

class MainDispatcherRule(
    val testDispatcher: TestCoroutineDispatcher = TestCoroutineDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }
    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
```

### AuthViewModel Test

```kotlin
// app/src/test/java/.../viewmodel/AuthViewModelTest.kt
class AuthViewModelTest : ViewModelTestBase() {

    private val mockRepository = mockk<AuthRepository>()
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setup() {
        viewModel = AuthViewModel(mockRepository)
    }

    @Test
    fun `signIn success — isLoggedIn becomes true`() = runTest {
        // Arrange
        coEvery { mockRepository.signIn("test@example.com", "password123") } returns Result.success(Unit)

        // Act + Assert với Turbine
        viewModel.authState.test {
            assertEquals(UiState.Idle, awaitItem())

            viewModel.signIn("test@example.com", "password123")

            assertEquals(UiState.Loading, awaitItem())
            assertTrue(awaitItem() is UiState.Success)
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(viewModel.isLoggedIn.value)
    }

    @Test
    fun `signIn failure — shows error state with message`() = runTest {
        // Arrange
        coEvery { mockRepository.signIn(any(), any()) }
            .returns(Result.failure(Exception("Email hoặc mật khẩu không đúng")))

        // Act
        viewModel.signIn("bad@email.com", "wrongpass")
        advanceUntilIdle()

        // Assert
        val state = viewModel.authState.value
        assertTrue(state is UiState.Error)
        assertEquals("Email hoặc mật khẩu không đúng", (state as UiState.Error).message)
        assertFalse(viewModel.isLoggedIn.value)
    }

    @Test
    fun `signOut — clears user state and sets Idle`() = runTest {
        // Arrange — giả sử đã đăng nhập
        coEvery { mockRepository.signOut() } returns Unit

        // Act
        viewModel.signOut()
        advanceUntilIdle()

        // Assert
        assertFalse(viewModel.isLoggedIn.value)
        assertTrue(viewModel.authState.value is UiState.Idle)
    }

    @Test
    fun `signUp success — shows success message`() = runTest {
        coEvery { mockRepository.signUp("new@example.com", "password") } returns Result.success(Unit)

        viewModel.signUp("new@example.com", "password")
        advanceUntilIdle()

        assertTrue(viewModel.authState.value is UiState.Success)
    }
}
```

### GeneratorViewModel Test

```kotlin
// app/src/test/java/.../viewmodel/GeneratorViewModelTest.kt
class GeneratorViewModelTest : ViewModelTestBase() {

    private val mockGeneratorRepo = mockk<GeneratorRepository>()
    private val mockEpisodeRepo = mockk<EpisodeRepository>()
    private lateinit var viewModel: GeneratorViewModel

    @Before
    fun setup() {
        viewModel = GeneratorViewModel(mockGeneratorRepo, mockEpisodeRepo)
    }

    @Test
    fun `generate — fails with empty topic`() = runTest {
        viewModel.topic.value = ""
        viewModel.selectedPersonas.value = listOf(mockPersona("Host"))

        viewModel.generate()
        advanceUntilIdle()

        val state = viewModel.generateState.value
        assertTrue(state is UiState.Error)
        assertEquals("Vui lòng nhập chủ đề", (state as UiState.Error).message)
        coVerify(exactly = 0) { mockGeneratorRepo.generateTalkShow(any(), any(), any(), any()) }
    }

    @Test
    fun `generate — fails with no personas selected`() = runTest {
        viewModel.topic.value = "AI và tương lai"
        viewModel.selectedPersonas.value = emptyList()

        viewModel.generate()
        advanceUntilIdle()

        assertTrue(viewModel.generateState.value is UiState.Error)
    }

    @Test
    fun `generate — success updates generateState with content`() = runTest {
        val mockContent = GeneratedContent(
            intro = "Xin chào",
            discussion = listOf(DialogueLine("Host", "Hôm nay...")),
            highlights = listOf("Điểm hay"),
            summary = "Kết luận"
        )
        coEvery {
            mockGeneratorRepo.generateTalkShow(any(), any(), any(), any())
        } returns Result.success(mockContent)

        viewModel.topic.value = "AI và tương lai"
        viewModel.selectedPersonas.value = listOf(mockPersona("Host"), mockPersona("Expert"))
        viewModel.selectedTone.value = ToneLevel.BALANCED
        viewModel.selectedLength.value = ConversationLength.MEDIUM

        viewModel.generate()
        advanceUntilIdle()

        val state = viewModel.generateState.value
        assertTrue(state is UiState.Success)
        assertEquals(mockContent, (state as UiState.Success).data)
    }

    @Test
    fun `reset — clears all input and output state`() = runTest {
        viewModel.topic.value = "Some topic"
        viewModel.selectedPersonas.value = listOf(mockPersona("Host"))

        viewModel.reset()

        assertEquals("", viewModel.topic.value)
        assertTrue(viewModel.generateState.value is UiState.Idle)
        assertTrue(viewModel.saveState.value is UiState.Idle)
        assertTrue(viewModel.selectedPersonas.value.isEmpty())
    }

    private fun mockPersona(name: String) = Persona(
        id = "uuid-$name",
        userId = "user-uuid",
        name = name,
        personalityTraits = PersonalityTraits(keywords = listOf("keyword")),
        isDefault = true,
        createdAt = "2026-01-01T00:00:00Z"
    )
}
```

### EpisodeViewModel Test

```kotlin
class EpisodeViewModelTest : ViewModelTestBase() {

    private val mockRepo = mockk<EpisodeRepository>()

    @Test
    fun `filteredEpisodes — filters by mood correctly`() = runTest {
        val episodes = listOf(
            episode(mood = "funny"),
            episode(mood = "serious"),
            episode(mood = "funny")
        )
        coEvery { mockRepo.getEpisodes(any()) } returns Result.success(episodes)

        val viewModel = EpisodeViewModel(mockRepo)
        viewModel.loadEpisodes()
        advanceUntilIdle()

        viewModel.filterMood.value = "funny"

        val filtered = viewModel.filteredEpisodes()
        assertEquals(2, filtered.size)
        assertTrue(filtered.all { it.mood == "funny" })
    }

    @Test
    fun `filteredEpisodes — returns all when no filter set`() = runTest {
        val episodes = listOf(episode(mood = "funny"), episode(mood = "serious"))
        coEvery { mockRepo.getEpisodes(any()) } returns Result.success(episodes)

        val viewModel = EpisodeViewModel(mockRepo)
        viewModel.loadEpisodes()
        advanceUntilIdle()

        val filtered = viewModel.filteredEpisodes()
        assertEquals(2, filtered.size)
    }

    @Test
    fun `deleteEpisode — removes from list on success`() = runTest {
        val ep = episode(mood = "funny")
        coEvery { mockRepo.getEpisodes(any()) } returns Result.success(listOf(ep))
        coEvery { mockRepo.deleteEpisode(ep.id) } returns Result.success(Unit)

        val viewModel = EpisodeViewModel(mockRepo)
        viewModel.loadEpisodes()
        advanceUntilIdle()

        viewModel.deleteEpisode(ep.id)
        advanceUntilIdle()

        val state = viewModel.episodes.value
        assertTrue(state is UiState.Success)
        assertTrue((state as UiState.Success).data.isEmpty())
    }

    private fun episode(mood: String) = Episode(
        id = "uuid-${System.nanoTime()}",
        userId = "user-uuid",
        topic = "Test topic",
        toneLevel = "balanced",
        conversationLength = "medium",
        generatedContent = GeneratedContent("intro", emptyList(), emptyList(), "summary"),
        mood = mood,
        isPublic = false,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = null
    )
}
```

---

## 2. Integration Tests — Repository

**Vị trí:** `app/src/test/java/com/phuocpham/pdspyseaitalkshow/repository/`

> Cần Supabase test project riêng biệt hoặc local Supabase để tránh ảnh hưởng data production.

### AuthRepository Integration Test

```kotlin
@IntegrationTest  // custom annotation để skip trong CI thông thường
class AuthRepositoryTest {

    private val client = createSupabaseClient(
        supabaseUrl = System.getenv("TEST_SUPABASE_URL") ?: "http://127.0.0.1:54321",
        supabaseKey = System.getenv("TEST_SUPABASE_ANON_KEY") ?: "local-anon-key"
    ) {
        install(Auth)
        install(Postgrest)
    }
    private val repository = AuthRepository(client)

    @Test
    fun `signIn with valid test credentials returns success`() = runTest {
        val result = repository.signIn("test@example.com", "testpassword123")
        assertTrue(result.isSuccess)
    }

    @Test
    fun `signIn with invalid credentials returns failure`() = runTest {
        val result = repository.signIn("nonexistent@test.com", "wrongpass")
        assertTrue(result.isFailure)
    }

    @After
    fun teardown() = runTest {
        runCatching { client.auth.signOut() }
    }
}
```

### GeneratorRepository Integration Test

```kotlin
class GeneratorRepositoryTest {

    private val repository = GeneratorRepository()  // Dùng BuildConfig.GEMINI_API_KEY thật

    @Test
    fun `generateTalkShow returns valid GeneratedContent structure`() = runTest {
        val personas = listOf(
            Persona("1", null, "Host", PersonalityTraits(keywords = listOf("thân thiện")), true, null)
        )
        val result = repository.generateTalkShow(
            topic = "Test topic ngắn",
            toneLevel = "balanced",
            conversationLength = "short",
            personas = personas
        )
        assertTrue(result.isSuccess)
        val content = result.getOrThrow()
        assertTrue(content.intro.isNotEmpty())
        assertTrue(content.discussion.isNotEmpty())
        assertTrue(content.summary.isNotEmpty())
    }
}
```

---

## 3. UI Tests (Compose Test)

**Vị trí:** `app/src/androidTest/java/com/phuocpham/pdspyseaitalkshow/`

### LoginScreen UI Test

```kotlin
@RunWith(AndroidJUnit4::class)
class LoginScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loginScreen_displaysAllRequiredElements() {
        composeTestRule.setContent {
            PdspyseAITalkShowTheme {
                LoginScreen(
                    onLoginSuccess = {},
                    onNavigateToRegister = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Pdspyse AI Talk Show").assertIsDisplayed()
        composeTestRule.onNodeWithText("Email").assertIsDisplayed()
        composeTestRule.onNodeWithText("Mật khẩu").assertIsDisplayed()
        composeTestRule.onNodeWithText("Đăng nhập").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chưa có tài khoản? Đăng ký ngay").assertIsDisplayed()
    }

    @Test
    fun loginScreen_loginButton_isEnabled_withInput() {
        composeTestRule.setContent {
            PdspyseAITalkShowTheme {
                LoginScreen(onLoginSuccess = {}, onNavigateToRegister = {})
            }
        }
        composeTestRule.onNodeWithText("Email").performTextInput("test@example.com")
        composeTestRule.onNodeWithText("Mật khẩu").performTextInput("password123")
        composeTestRule.onNodeWithText("Đăng nhập").assertIsEnabled()
    }

    @Test
    fun loginScreen_navigatesToRegister_onLinkClick() {
        var navigated = false
        composeTestRule.setContent {
            PdspyseAITalkShowTheme {
                LoginScreen(onLoginSuccess = {}, onNavigateToRegister = { navigated = true })
            }
        }
        composeTestRule.onNodeWithText("Chưa có tài khoản? Đăng ký ngay").performClick()
        assertTrue(navigated)
    }
}
```

### GeneratorScreen UI Test

```kotlin
@RunWith(AndroidJUnit4::class)
@HiltAndroidTest
class GeneratorScreenTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun generatorScreen_showsToneSelectors() {
        // Giả sử đã đăng nhập (inject mock AuthViewModel)
        composeTestRule.onNodeWithText("Nhẹ nhàng").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cân bằng").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tranh luận sâu").assertIsDisplayed()
    }

    @Test
    fun generatorScreen_generateButton_triggersLoading() {
        composeTestRule.onNodeWithText("Chủ đề buổi talk show").performTextInput("AI và giáo dục")
        composeTestRule.onNodeWithText("✨ Tạo nội dung").performClick()
        // Kiểm tra loading indicator xuất hiện
        composeTestRule.onNode(hasTestTag("loading_indicator")).assertIsDisplayed()
    }
}
```

---

## 4. E2E Test Scenarios (Luồng người dùng)

### Scenario 1: Đăng ký và tạo talk show đầu tiên

```
GIVEN: Người dùng chưa có tài khoản
WHEN:  Mở app → thấy LoginScreen (isLoggedIn = false)
AND:   Nhấn "Chưa có tài khoản? Đăng ký ngay"
THEN:  Chuyển đến RegisterScreen

WHEN:  Nhập email hợp lệ + password ≥ 6 ký tự → nhấn "Đăng ký"
THEN:  UiState.Loading → UiState.Success → hiển thị "Đăng ký thành công"
AND:   Supabase trigger tạo profile + 5 personas mặc định

WHEN:  Đăng nhập với tài khoản vừa tạo
THEN:  isLoggedIn = true → startDestination = GeneratorScreen
AND:   Bottom navigation hiển thị 5 tab

WHEN:  Nhập chủ đề "Tương lai AI" → chọn "Cân bằng" + "Vừa"
AND:   Chọn nhân vật "Host" + "Expert" → nhấn "✨ Tạo nội dung"
THEN:  CircularProgressIndicator hiển thị (Loading)
AND:   Sau 5-15 giây: TalkShowOutput hiển thị với 4 sections

WHEN:  Nhấn "💾 Lưu tập" → SaveEpisodeDialog mở
AND:   Chọn mood "Nghiêm túc" qua ExposedDropdownMenuBox → chọn tag "công nghệ" qua Checkbox → Lưu
THEN:  UiState.Success → Toast "Đã lưu tập thành công" (non-blocking)

WHEN:  Chuyển sang tab "Episodes" (biểu tượng video)
THEN:  Tập vừa lưu xuất hiện trong LazyColumn với EpisodeCard
```

### Scenario 2: Tương tác xã hội trên Feed

```
GIVEN: Có ít nhất 1 tập công khai trong hệ thống
WHEN:  Vào tab "Feed" (biểu tượng forum)
THEN:  LazyColumn với EpisodeCards (showSocialActions = true)

WHEN:  Nhấn nút ❤️ trên tập đầu tiên (chưa like)
THEN:  Optimistic update: icon ❤️ filled, likeCount tăng +1, isLikedByMe = true ngay lập tức
AND:   Background: POST /rest/v1/likes (rollback nếu lỗi)

WHEN:  Nhấn lại ❤️ (đã like)
THEN:  Optimistic update: icon ❤️ outline, likeCount giảm -1, isLikedByMe = false ngay lập tức
AND:   Background: DELETE /rest/v1/likes (rollback nếu lỗi)

WHEN:  Nhấn vào tập để xem chi tiết
THEN:  Điều hướng sang EpisodeDetailScreen
AND:   TalkShowOutput hiển thị đầy đủ nội dung
AND:   CommentSection hiển thị bên dưới

WHEN:  Nhập bình luận "Hay quá!" → nhấn Send
THEN:  POST /rest/v1/comments (Result<Unit>) → getComments() reload → bình luận xuất hiện trong list cùng author.email

WHEN:  Nhấn nút Share (biểu tượng share)
THEN:  Nội dung được copy vào clipboard
AND:   Snackbar "Đã sao chép vào clipboard" hiển thị
```

### Scenario 3: CRUD nhân vật tùy chỉnh

```
GIVEN: Người dùng đã đăng nhập, vào tab "Personas"
THEN:  LazyVerticalGrid 2 cột hiển thị 5 nhân vật mặc định
AND:   Nhân vật mặc định có Star icon, không có nút Edit/Delete

WHEN:  Nhấn FAB "Tạo nhân vật"
THEN:  Điều hướng đến PersonaBuilderScreen (create mode)
AND:   PersonaViewModel được dùng chung (scoped to "Personas" route)

WHEN:  Nhập tên "Triết Gia" → nhập mô tả → chọn keywords "triết học", "logic" → Tạo
THEN:  POST /rest/v1/personas (insert-then-fetch pattern)
AND:   Toast.makeText "Đã tạo nhân vật" hiển thị (non-blocking)
AND:   Điều hướng ngay về PersonaListScreen
AND:   Grid hiển thị 6 nhân vật (5 default + 1 custom)
AND:   Nhân vật custom có nút Edit và Delete

WHEN:  Nhấn Edit trên "Triết Gia" → đổi tên thành "Triết Gia Già" → Lưu
THEN:  PATCH /rest/v1/personas → tên được cập nhật trong grid

WHEN:  Nhấn Delete trên "Triết Gia Già" → xác nhận trong AlertDialog
THEN:  DELETE /rest/v1/personas → nhân vật biến mất khỏi grid
AND:   Còn lại 5 nhân vật mặc định
```

### Scenario 4: Quản lý profile và avatar

```
GIVEN: Người dùng đã đăng nhập, vào tab "Profile"
THEN:  Hiển thị avatar (placeholder nếu chưa có), display_name, date_of_birth

WHEN:  Nhấn vào avatar → File picker mở
AND:   Chọn ảnh từ thư viện
THEN:  PUT /storage/v1/object/avatars/{userId}/avatar.jpg (upsert)
AND:   PATCH /rest/v1/profiles với avatar_url mới
AND:   AsyncImage cập nhật hiển thị ảnh mới (với crossfade)

WHEN:  Sửa display_name → nhấn Lưu
THEN:  PATCH /rest/v1/profiles → thông báo "Đã lưu thay đổi"

WHEN:  Nhấn vào trường date_of_birth
THEN:  DatePickerDialog (Material3) mở — không nhập text thủ công
AND:   Chọn ngày → PATCH /rest/v1/profiles với date_of_birth mới

WHEN:  Nhấn "Đăng xuất"
THEN:  POST /auth/v1/logout → isLoggedIn = false → điều hướng về LoginScreen
AND:   Bottom navigation ẩn đi
```

---

## 5. Cấu hình CI/CD Pipeline (GitHub Actions)

```yaml
# .github/workflows/android.yml
name: Android CI

on:
  push:
    branches: [ main, develop ]
  pull_request:
    branches: [ main ]

env:
  JAVA_VERSION: '17'

jobs:
  unit-test:
    name: Unit Tests + Lint
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          java-version: ${{ env.JAVA_VERSION }}
          distribution: 'temurin'

      - name: Setup Gradle cache
        uses: gradle/gradle-build-action@v3

      - name: Create local.properties (CI secrets)
        run: |
          echo "SUPABASE_ANON_KEY=${{ secrets.SUPABASE_ANON_KEY }}" >> local.properties
          echo "GEMINI_API_KEY=${{ secrets.GEMINI_API_KEY }}" >> local.properties

      - name: Run Unit Tests
        run: ./gradlew test --no-daemon

      - name: Run Lint
        run: ./gradlew lint --no-daemon

      - name: Upload test results
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: test-results
          path: app/build/reports/

  build:
    name: Build Debug APK
    needs: unit-test
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          java-version: ${{ env.JAVA_VERSION }}
          distribution: 'temurin'

      - name: Create local.properties
        run: |
          echo "SUPABASE_ANON_KEY=${{ secrets.SUPABASE_ANON_KEY }}" >> local.properties
          echo "GEMINI_API_KEY=${{ secrets.GEMINI_API_KEY }}" >> local.properties

      - name: Build Debug APK
        run: ./gradlew assembleDebug --no-daemon

      - name: Upload Debug APK
        uses: actions/upload-artifact@v4
        with:
          name: debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
          retention-days: 7

  release:
    name: Release Build (main only)
    needs: build
    runs-on: ubuntu-latest
    if: github.ref == 'refs/heads/main'
    steps:
      - uses: actions/checkout@v4
      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          java-version: ${{ env.JAVA_VERSION }}
          distribution: 'temurin'
      - name: Create local.properties
        run: |
          echo "SUPABASE_ANON_KEY=${{ secrets.SUPABASE_ANON_KEY }}" >> local.properties
          echo "GEMINI_API_KEY=${{ secrets.GEMINI_API_KEY }}" >> local.properties
          echo "KEYSTORE_PASSWORD=${{ secrets.KEYSTORE_PASSWORD }}" >> local.properties
          echo "KEY_ALIAS=${{ secrets.KEY_ALIAS }}" >> local.properties
          echo "KEY_PASSWORD=${{ secrets.KEY_PASSWORD }}" >> local.properties
      - name: Build Release AAB
        run: ./gradlew bundleRelease --no-daemon
      - name: Upload AAB
        uses: actions/upload-artifact@v4
        with:
          name: release-aab
          path: app/build/outputs/bundle/release/app-release.aab
```

**GitHub Secrets cần thiết:**
| Secret | Bắt buộc | Mô tả |
|--------|---------|-------|
| `SUPABASE_ANON_KEY` | Luôn | Supabase anonymous key |
| `GEMINI_API_KEY` | Luôn | Google Gemini API key |
| `KEYSTORE_PASSWORD` | Chỉ release | Release keystore password |
| `KEY_ALIAS` | Chỉ release | Signing key alias |
| `KEY_PASSWORD` | Chỉ release | Signing key password |

---

## 6. Checklist kiểm thử trước release

### Automated
- [ ] `./gradlew test` — unit tests pass (0 failures)
- [ ] `./gradlew lint` — không có error (warning OK)
- [ ] `./gradlew assembleDebug` — build thành công
- [ ] `./gradlew assembleRelease` — release build thành công (sau khi có keystore)

### Manual — Core flows
- [ ] Đăng ký tài khoản mới → 5 personas mặc định được tạo
- [ ] Đăng nhập / Đăng xuất
- [ ] Tạo talk show với cả 3 tones (Light, Balanced, Deep Debate)
- [ ] Tạo talk show với cả 3 độ dài (Short, Medium, Long)
- [ ] Lưu tập với mood (ExposedDropdownMenuBox) và tags (Checkbox multi-select)
- [ ] Lỗi lưu tập hiển thị trong SaveEpisodeDialog (không navigate đi)
- [ ] Xóa tập — confirmation dialog xuất hiện trước khi xóa
- [ ] Toggle public/private cho tập — UI cập nhật ngay (optimistic)
- [ ] Tạo nhân vật tùy chỉnh mới — Toast thông báo + navigate ngay
- [ ] Chỉnh sửa nhân vật tùy chỉnh
- [ ] Xóa nhân vật tùy chỉnh
- [ ] Không thể sửa/xóa nhân vật mặc định
- [ ] Like/unlike tập trong Feed — likeCount và isLikedByMe cập nhật ngay (optimistic)
- [ ] Thêm bình luận — author.email hiển thị trong CommentItem
- [ ] Share tập (copy to clipboard)
- [ ] Upload ảnh đại diện
- [ ] Chỉnh sửa display_name
- [ ] Chỉnh sửa date_of_birth qua DatePickerDialog (Material3)
- [ ] AccountInfoCard không hiển thị trường id

### Manual — Edge cases
- [ ] Tạo talk show khi không chọn nhân vật → hiển thị error thân thiện
- [ ] Tạo talk show với topic rỗng → hiển thị error thân thiện
- [ ] Hành vi khi không có kết nối internet
- [ ] Xoay màn hình trong khi đang generate → state được giữ nguyên
- [ ] Dark mode hiển thị đúng tất cả screens
- [ ] Font tiếng Việt hiển thị đúng (không bị vỡ chữ)

### Manual — Compatibility
- [ ] Chạy trên emulator API 26 (minSdk — Android 8.0)
- [ ] Chạy trên emulator API 34 (Android 14)
- [ ] Chạy trên thiết bị thật Android 12+
- [ ] Kiểm tra màn hình nhỏ (5 inch) và lớn (7 inch tablet)
