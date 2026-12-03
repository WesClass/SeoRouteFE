package com.example.seoroute.network

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

// Seoul Open Data events arrive in Korean; translate them on-device when the Profile toggle is on.
// shortcut: machine translation may garble proper nouns (district names), add a fixed dictionary if users complain.
object EventTranslator {
    private const val KEY = "translate_events_en"
    val enabled = mutableStateOf(true)
    private val cache = ConcurrentHashMap<String, String>()
    private val translator by lazy {
        Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.KOREAN)
                .setTargetLanguage(TranslateLanguage.ENGLISH)
                .build()
        )
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences("seoroute_prefs", Context.MODE_PRIVATE)

    fun init(context: Context) {
        enabled.value = preferences(context).getBoolean(KEY, true)
    }

    fun setEnabled(context: Context, value: Boolean) {
        preferences(context).edit().putBoolean(KEY, value).apply()
        enabled.value = value
    }

    suspend fun translate(text: String): String {
        if (!enabled.value || text.none { it in '가'..'힣' }) return text
        cache[text]?.let { return it }
        return try {
            translator.downloadModelIfNeeded().await()
            translator.translate(text).await().also { cache[text] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            text // offline before the model is downloaded: show the original Korean
        }
    }
}
