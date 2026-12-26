package helium314.keyboard.latin.ai

import android.content.Context
import android.os.Handler
import android.os.Looper
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object GeminiTranslator {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private const val MODEL_NAME = "gemini-3.1-flash-lite"

        fun translate(
        context: Context,
        text: String,
        sourceLang: String = "Türkçe",
        targetLang: String = "İngilizce",
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val prefs = context.prefs()
        val apiKey = prefs.getString(Settings.PREF_GEMINI_API_KEY, Defaults.PREF_GEMINI_API_KEY)?.trim().orEmpty()
        val systemPrompt = prefs.getString(Settings.PREF_GEMINI_SYSTEM_PROMPT, Defaults.PREF_GEMINI_SYSTEM_PROMPT)
            ?.takeIf { it.isNotBlank() } ?: Defaults.PREF_GEMINI_SYSTEM_PROMPT

        if (apiKey.isEmpty()) {
            mainHandler.post { onError("Gemini API anahtarı boş. Ayarlar -> Gelişmiş kısmından ekle.") }
            return
        }

        if (text.isBlank()) {
            mainHandler.post { onError("Çevrilecek metin bulunamadı.") }
            return
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent?key=$apiKey"

        // Gemini REST API JSON gövdesi
        val payload = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", systemPrompt))
                })
            })
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", text))
                    })
                })
            })
        }

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { onError("Bağlantı hatası: ${e.localizedMessage ?: "İnternet yok"}") }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val bodyStr = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        mainHandler.post { onError("API Hatası (${res.code})") }
                        return
                    }

                    try {
                        val json = JSONObject(bodyStr)
                        val translatedText = json
                            .getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                            .trim()

                        mainHandler.post { onSuccess(translatedText) }
                    } catch (e: Exception) {
                        mainHandler.post { onError("Yanıt ayrıştırılamadı.") }
                    }
                }
            }
        })
    }
}
