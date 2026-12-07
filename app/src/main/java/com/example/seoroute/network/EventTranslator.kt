package com.example.seoroute.network

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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

    /**
     * True once the ~30 MB Korean→English model is on the device. Until then [translate] returns the
     * Korean text at once instead of waiting for the download; screens that sync on this flag
     * reload in English when it flips.
     */
    val modelReady = mutableStateOf(false)
    private var downloading = false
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

    // Translations kept across app starts: on-device translation runs one text at a time, so redoing
    // ~100 titles and venues on every launch kept Discover waiting.
    private var savedTranslations: SharedPreferences? = null

    fun init(context: Context) {
        val saved = context.getSharedPreferences("event_translations", Context.MODE_PRIVATE)
        // shortcut: wipe everything past 5000 entries instead of evicting old ones; switch to an LRU file if that is too blunt.
        if (saved.all.size > 5000) saved.edit().clear().apply()
        saved.all.forEach { (korean, english) -> if (english is String) cache[korean] = english }
        savedTranslations = saved
        enabled.value = preferences(context).getBoolean(KEY, true)
        if (enabled.value) startModelDownload()
    }

    fun setEnabled(context: Context, value: Boolean) {
        preferences(context).edit().putBoolean(KEY, value).apply()
        enabled.value = value
        if (value) startModelDownload()
    }

    /** Downloads the model in the background (returns at once if it is already on the device). */
    private fun startModelDownload() {
        if (modelReady.value || downloading) return
        downloading = true
        translator.downloadModelIfNeeded()
            .addOnSuccessListener { modelReady.value = true }
            // Offline: keep showing Korean; the next app start or toggle tries again.
            .addOnCompleteListener { downloading = false }
    }

    suspend fun translate(text: String): String {
        if (!enabled.value || text.none { it in '가'..'힣' }) return text
        cache[text]?.let { return it }
        if (!modelReady.value) return text
        return try {
            translator.translate(text).await().also {
                cache[text] = it
                savedTranslations?.edit()?.putString(text, it)?.apply()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            text // translation failed: show the original Korean
        }
    }

    /**
     * Translates only the Korean parts of a mixed string, such as backend notifications
     * ("Event cancelled: <title>", "\"<title>\" has new details."), so the English wording stays intact.
     */
    suspend fun translateMixed(text: String): String {
        if (!enabled.value || text.none { it in '가'..'힣' }) return text
        PREFIXED.matchEntire(text)?.let { match ->
            return match.groupValues[1] + translateMixed(match.groupValues[2])
        }
        if (!QUOTED.containsMatchIn(text)) return translate(text)
        val out = StringBuilder()
        var last = 0
        for (match in QUOTED.findAll(text)) {
            out.append(text, last, match.range.first)
            out.append('"').append(translate(match.groupValues[1])).append('"')
            last = match.range.last + 1
        }
        return out.append(text, last, text.length).toString()
    }

    private val toKoreanTranslator by lazy {
        Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.KOREAN)
                .build()
        )
    }

    /**
     * Korean version of an English search query ("festival" → "축제"). The backend matches the stored
     * Korean text, so English words alone miss most Seoul events. Null when the query is already
     * Korean, has no letters, or translation is unavailable (offline before the model is downloaded).
     */
    suspend fun searchQueryInKorean(query: String): String? {
        if (query.any { it in '가'..'힣' } || query.none { it.isLetter() }) return null
        return try {
            toKoreanTranslator.downloadModelIfNeeded().await()
            toKoreanTranslator.translate(query).await().trim()
                .takeIf { it.isNotBlank() && !it.equals(query, ignoreCase = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private val PREFIXED = Regex("""^([A-Za-z ]+: )(.+)$""", RegexOption.DOT_MATCHES_ALL)
    private val QUOTED = Regex(""""([^"]*[가-힣][^"]*)"""")
}

/**
 * Display-only translation for screens whose data is sent back to the API (organizer/admin event
 * lists feed the Edit form), so the stored Korean text is never overwritten by a machine translation.
 */
@Composable
fun translatedText(text: String): String =
    produceState(initialValue = text, text, EventTranslator.enabled.value, EventTranslator.modelReady.value) {
        value = EventTranslator.translateMixed(text)
    }.value
