# Cơ Sở Dữ Liệu — Schema & RLS Policies

**Vai trò:** Người Viết Kỹ Thuật
**Dấu thời gian:** 2026-03-30

---

## Tổng quan

Ứng dụng sử dụng Supabase (PostgreSQL) với Row-Level Security (RLS) để đảm bảo mỗi người dùng chỉ truy cập dữ liệu của mình. Schema được kế thừa từ React app và **không cần thay đổi**.

**URL:** `https://tvearuykhzwtbpzzomvr.supabase.co`

---

## Sơ đồ quan hệ (ERD)

```
auth.users (Supabase built-in)
    │
    ├── profiles (1:1)
    │       user_id → auth.users.id
    │
    ├── personas (1:many)
    │       user_id → auth.users.id (nullable cho default personas)
    │
    ├── episodes (1:many)
    │       user_id → auth.users.id
    │       │
    │       ├── episode_tags (many:many)
    │       │       episode_id → episodes.id
    │       │       tag_id → tags.id
    │       │
    │       ├── likes (many:many via user)
    │       │       episode_id → episodes.id
    │       │       user_id → auth.users.id
    │       │
    │       └── comments (1:many)
    │               episode_id → episodes.id
    │               user_id → auth.users.id
    │               (FeedRepository.getComments() enrich thêm email từ auth.users)
    │
    └── tags (shared lookup table)
```

---

## Chi tiết các bảng

### 1. profiles

```sql
CREATE TABLE profiles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL UNIQUE,
    avatar_url  TEXT,
    display_name TEXT,
    date_of_birth DATE,
    app_settings JSONB DEFAULT '{"notifications": true, "theme": "light", "language": "vi"}',
    created_at  TIMESTAMPTZ DEFAULT NOW(),
    updated_at  TIMESTAMPTZ DEFAULT NOW()
);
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

**Lưu ý UI:** `ProfileScreen` không hiển thị `id` nữa trong AccountInfoCard. Chỉ hiển thị email, display_name và date_of_birth.

---

### 2. personas

```sql
CREATE TABLE personas (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    name                TEXT NOT NULL,
    personality_traits  JSONB NOT NULL DEFAULT '{}',
    is_default          BOOLEAN DEFAULT FALSE,
    created_at          TIMESTAMPTZ DEFAULT NOW()
);
```

**Cấu trúc personality_traits (JSONB):**
```json
{
  "tone": "humorous",
  "style": "comedic",
  "description": "Diễn viên hài thích kể chuyện cười",
  "keywords": ["hài hước", "thông minh", "sáng tạo"]
}
```

**Nhân vật mặc định (seeded bởi trigger):**
| name | Mô tả |
|------|-------|
| Comedian | Diễn viên hài hước |
| Expert | Chuyên gia trích dẫn số liệu |
| Host | Người dẫn chương trình |
| Moderator | Người điều phối trung lập |
| Villain | Phản diện tranh luận cực đoan |

**Insert-then-fetch pattern trong `PersonaRepository.createPersona()`:**
```kotlin
// 1. Insert
client.postgrest["personas"].insert(personaMap)
// 2. Fetch lại bản ghi mới nhất của user
val created = client.postgrest["personas"]
    .select { filter { eq("user_id", userId); order("created_at", Order.DESCENDING); limit(1) } }
    .decodeSingle<Persona>()
return Result.success(created)
```

---

### 3. episodes

```sql
CREATE TABLE episodes (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
    topic               TEXT NOT NULL,
    tone_level          TEXT CHECK (tone_level IN ('light','balanced','deep debate')) NOT NULL,
    conversation_length TEXT CHECK (conversation_length IN ('short','medium','long')) NOT NULL,
    generated_content   JSONB NOT NULL,
    mood                TEXT CHECK (mood IN ('funny','serious','controversial','thought-provoking','casual')),
    is_public           BOOLEAN DEFAULT FALSE,
    created_at          TIMESTAMPTZ DEFAULT NOW(),
    updated_at          TIMESTAMPTZ DEFAULT NOW()
);
```

**Cấu trúc generated_content (JSONB):**
```json
{
  "intro": "Chào mừng đến với buổi talk show...",
  "discussion": [
    {"speaker": "Host", "text": "Hôm nay chúng ta sẽ..."},
    {"speaker": "Expert", "text": "Theo nghiên cứu mới nhất..."}
  ],
  "highlights": [
    "Điểm thú vị 1",
    "Điểm thú vị 2"
  ],
  "summary": "Tóm lại buổi hôm nay..."
}
```

**Insert-then-fetch pattern trong `EpisodeRepository.saveEpisode()`:**
```kotlin
// 1. Insert episode
client.postgrest["episodes"].insert(episodeMap)
// 2. Fetch lại episode vừa tạo (mới nhất của user)
val saved = client.postgrest["episodes"]
    .select { filter { eq("user_id", userId); order("created_at", Order.DESCENDING); limit(1) } }
    .decodeSingle<Episode>()

// 3. Xử lý tags: insert-then-fetch cho từng tag
tags.forEach { tagName ->
    // Insert tag nếu chưa có
    client.postgrest["tags"].upsert(mapOf("name" to tagName))
    // Fetch lại tag id
    val tag = client.postgrest["tags"]
        .select { filter { eq("name", tagName) } }
        .decodeSingle<Tag>()
    // Liên kết episode-tag
    client.postgrest["episode_tags"].insert(
        mapOf("episode_id" to saved.id, "tag_id" to tag.id)
    )
}
```

---

### 4. tags + episode_tags

```sql
CREATE TABLE tags (
    id    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name  TEXT NOT NULL UNIQUE
);

CREATE TABLE episode_tags (
    episode_id UUID REFERENCES episodes(id) ON DELETE CASCADE,
    tag_id     UUID REFERENCES tags(id) ON DELETE CASCADE,
    PRIMARY KEY (episode_id, tag_id)
);
```

---

### 5. likes

```sql
CREATE TABLE likes (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    episode_id  UUID REFERENCES episodes(id) ON DELETE CASCADE NOT NULL,
    user_id     UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
    created_at  TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE (episode_id, user_id)
);
```

---

### 6. comments

```sql
CREATE TABLE comments (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    episode_id  UUID REFERENCES episodes(id) ON DELETE CASCADE NOT NULL,
    user_id     UUID REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
    content     TEXT NOT NULL,
    created_at  TIMESTAMPTZ DEFAULT NOW()
);
```

**Enrich author email:** `FeedRepository.getComments()` join thêm email từ `auth.users` (hoặc `profiles`) để hiển thị trong `CommentItem`. Email được dùng làm định danh tác giả trực quan cho người đọc.

**`addComment()` trả về `Result<Unit>`** — không dùng `decodeSingle` sau insert, phù hợp với pattern insert-then-list.

---

## Row-Level Security (RLS) Policies

```sql
-- profiles: người dùng chỉ xem/sửa profile của mình
ALTER TABLE profiles ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users manage own profile" ON profiles
    FOR ALL USING (auth.uid() = user_id);

-- personas: xem personas của mình + default personas
ALTER TABLE personas ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users manage own personas" ON personas
    FOR ALL USING (auth.uid() = user_id OR is_default = true);

-- episodes: xem tất cả public episodes + quản lý episodes của mình
ALTER TABLE episodes ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users see public or own episodes" ON episodes
    FOR SELECT USING (is_public = true OR auth.uid() = user_id);
CREATE POLICY "Users manage own episodes" ON episodes
    FOR ALL USING (auth.uid() = user_id);

-- likes, comments: quản lý của mình, xem public
ALTER TABLE likes ENABLE ROW LEVEL SECURITY;
ALTER TABLE comments ENABLE ROW LEVEL SECURITY;
```

---

## Trigger tự động khởi tạo profile + nhân vật mặc định

```sql
CREATE OR REPLACE FUNCTION handle_new_user()
RETURNS TRIGGER AS $$
BEGIN
    INSERT INTO profiles (user_id, display_name)
    VALUES (NEW.id, COALESCE(NEW.raw_user_meta_data->>'full_name', NEW.email));

    -- Seed default personas
    INSERT INTO personas (user_id, name, personality_traits, is_default) VALUES
        (NEW.id, 'Comedian', '{"keywords":["hài hước","sáng tạo"]}', true),
        (NEW.id, 'Expert',   '{"keywords":["logic","chuyên sâu"]}', true),
        (NEW.id, 'Host',     '{"keywords":["thân thiện","dẫn dắt"]}', true),
        (NEW.id, 'Moderator','{"keywords":["trung lập","cân bằng"]}', true),
        (NEW.id, 'Villain',  '{"keywords":["hung hăng","tranh luận"]}', true);
    RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION handle_new_user();
```

---

## Storage Bucket

```sql
-- Bucket avatars (public read)
INSERT INTO storage.buckets (id, name, public) VALUES ('avatars', 'avatars', true);

-- Upload policy: user chỉ upload vào folder của mình
CREATE POLICY "Users upload own avatar" ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id = 'avatars' AND
        auth.uid()::text = (storage.foldername(name))[1]
    );

CREATE POLICY "Public avatar read" ON storage.objects
    FOR SELECT USING (bucket_id = 'avatars');
```

**Path format:** `{user_id}/avatar.jpg`
**Public URL:** `https://tvearuykhzwtbpzzomvr.supabase.co/storage/v1/object/public/avatars/{user_id}/avatar.jpg`
