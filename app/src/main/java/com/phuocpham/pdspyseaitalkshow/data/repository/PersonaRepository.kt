package com.phuocpham.pdspyseaitalkshow.data.repository

import com.phuocpham.pdspyseaitalkshow.data.model.Persona
import com.phuocpham.pdspyseaitalkshow.data.model.PersonalityTraits
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.Json
import javax.inject.Inject

class PersonaRepository @Inject constructor(
    private val client: SupabaseClient
) {
    private val userId get() = client.auth.currentUserOrNull()?.id ?: error("Not authenticated")

    suspend fun getPersonas(): Result<List<Persona>> = runCatching {
        client.postgrest["personas"]
            .select {
                filter {
                    or {
                        eq("user_id", userId)
                        eq("is_default", true)
                    }
                }
                order("is_default", Order.DESCENDING)
                order("created_at", Order.ASCENDING)
            }
            .decodeList<Persona>()
    }

    suspend fun createPersona(name: String, traits: PersonalityTraits): Result<Persona> = runCatching {
        val data = buildJsonObject {
            put("user_id", userId)
            put("name", name)
            put("personality_traits", Json.encodeToJsonElement(traits))
            put("is_default", false)
        }
        client.postgrest["personas"].insert(data)
        client.postgrest["personas"]
            .select {
                filter {
                    eq("user_id", userId)
                    eq("name", name)
                }
                order("created_at", Order.DESCENDING)
                limit(1)
            }
            .decodeList<Persona>()
            .first()
    }

    suspend fun updatePersona(id: String, name: String, traits: PersonalityTraits): Result<Unit> = runCatching {
        val updates = buildJsonObject {
            put("name", name)
            put("personality_traits", Json.encodeToJsonElement(traits))
        }
        client.postgrest["personas"].update(updates) {
            filter {
                eq("id", id)
                eq("user_id", userId)
            }
        }
    }

    suspend fun deletePersona(id: String): Result<Unit> = runCatching {
        client.postgrest["personas"].delete {
            filter {
                eq("id", id)
                eq("user_id", userId)
                eq("is_default", false)
            }
        }
    }
}
