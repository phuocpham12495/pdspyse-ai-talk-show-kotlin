package com.phuocpham.pdspyseaitalkshow.data.repository

import com.phuocpham.pdspyseaitalkshow.BuildConfig
import com.phuocpham.pdspyseaitalkshow.data.model.GeneratedContent
import com.phuocpham.pdspyseaitalkshow.data.model.Persona
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

class GeneratorRepository @Inject constructor(
    private val client: SupabaseClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun generateTalkShow(
        topic: String,
        toneLevel: String,
        conversationLength: String,
        personas: List<Persona>
    ): Result<GeneratedContent> = runCatching {
        generateWithGeminiDirect(topic, toneLevel, conversationLength, personas)
    }

    private suspend fun generateWithGeminiDirect(
        topic: String,
        toneLevel: String,
        conversationLength: String,
        personas: List<Persona>
    ): GeneratedContent {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank()) throw Exception("Chưa cấu hình Gemini API key")

        val lengthGuide = when (conversationLength) {
            "short" -> "4-6 lượt hội thoại, 1-2 điểm nổi bật"
            "long" -> "15-20 lượt hội thoại, 5-6 điểm nổi bật"
            else -> "8-12 lượt hội thoại, 3-4 điểm nổi bật"
        }
        val personaDescriptions = personas.joinToString("\n") { p ->
            "- ${p.name}: ${p.personalityTraits.description}. Phong cách: ${p.personalityTraits.keywords.joinToString(", ")}"
        }
        val prompt = """
Bạn là trợ lý tạo nội dung talk show bằng tiếng Việt. Hãy tạo một buổi talk show với:
- Chủ đề: $topic
- Phong cách: $toneLevel
- Độ dài: $lengthGuide
- Nhân vật tham gia:
$personaDescriptions

Trả về JSON với cấu trúc chính xác:
{
  "intro": "Phần giới thiệu mở đầu (2-3 câu)",
  "discussion": [
    {"speaker": "Tên nhân vật", "text": "Lời thoại bằng tiếng Việt"}
  ],
  "highlights": ["Điểm nổi bật 1", "Điểm nổi bật 2"],
  "summary": "Tổng kết cuối chương trình (2-3 câu)"
}

Viết hoàn toàn bằng tiếng Việt. Chỉ trả về JSON, không thêm text khác.
        """.trimIndent()

        val requestBody = """{"contents":[{"parts":[{"text":${json.encodeToString(prompt)}}]}]}"""

        val responseText = withContext(Dispatchers.IO) {
            val connection = URL(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
            ).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.outputStream.use { it.write(requestBody.toByteArray()) }
                if (connection.responseCode != 200) {
                    val err = connection.errorStream?.bufferedReader()?.readText() ?: ""
                    throw Exception("Gemini API lỗi ${connection.responseCode}: $err")
                }
                connection.inputStream.bufferedReader().readText()
            } finally {
                connection.disconnect()
            }
        }

        val responseJson = json.parseToJsonElement(responseText).jsonObject
        val rawText = responseJson["candidates"]
            ?.jsonArray?.get(0)?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray?.get(0)?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
            ?: throw Exception("Gemini không trả về nội dung")

        val cleanJson = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return json.decodeFromString<GeneratedContent>(cleanJson)
    }
}
