package com.phuocpham.pdspyseaitalkshow.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

class AuthRepository @Inject constructor(
    private val client: SupabaseClient
) {
    val currentUser: UserInfo?
        get() = client.auth.currentUserOrNull()

    val authStateFlow: Flow<UserInfo?> = client.auth.sessionStatus.map {
        client.auth.currentUserOrNull()
    }

    suspend fun signIn(email: String, password: String): Result<UserInfo?> = runCatching {
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
        client.auth.currentUserOrNull()
    }

    suspend fun signUp(email: String, password: String): Result<UserInfo?> = runCatching {
        client.auth.signUpWith(Email) {
            this.email = email
            this.password = password
        }
        val user = client.auth.currentUserOrNull()
        if (user != null) {
            runCatching {
                val userData = buildJsonObject {
                    put("id", user.id)
                    put("email", email)
                }
                client.postgrest["users"].insert(userData)
            }
        }
        user
    }

    suspend fun signOut(): Result<Unit> = runCatching {
        client.auth.signOut()
    }

    fun isLoggedIn(): Boolean = client.auth.currentUserOrNull() != null
}
