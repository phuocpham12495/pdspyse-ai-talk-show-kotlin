package com.phuocpham.pdspyseaitalkshow.data.repository

import android.net.Uri
import com.phuocpham.pdspyseaitalkshow.data.model.UserProfile
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.InputStream
import javax.inject.Inject

class ProfileRepository @Inject constructor(
    private val client: SupabaseClient
) {
    private val userId get() = client.auth.currentUserOrNull()?.id ?: error("Not authenticated")

    suspend fun getProfile(): Result<UserProfile> = runCatching {
        val user = client.auth.currentUserOrNull() ?: error("Not authenticated")
        client.postgrest["users"]
            .select { filter { eq("id", userId) } }
            .decodeList<UserProfile>()
            .firstOrNull()
            ?: UserProfile(id = user.id, email = user.email ?: "")
    }

    suspend fun updateProfile(dateOfBirth: String?): Result<Unit> = runCatching {
        val updates = buildJsonObject {
            dateOfBirth?.let { put("date_of_birth", it) }
        }
        client.postgrest["users"].update(updates) {
            filter { eq("id", userId) }
        }
    }

    suspend fun uploadAvatar(inputStream: InputStream, mimeType: String): Result<String> = runCatching {
        val bytes = inputStream.readBytes()
        val path = "$userId/avatar.jpg"
        client.storage["avatars"].upload(path, bytes) { upsert = true }
        client.storage["avatars"].publicUrl(path)
    }

    suspend fun updateAvatarUrl(url: String): Result<Unit> = runCatching {
        val updates = buildJsonObject { put("avatar_url", url) }
        client.postgrest["users"].update(updates) {
            filter { eq("id", userId) }
        }
    }
}
