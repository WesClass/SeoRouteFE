package com.example.seoroute.network

import android.content.Context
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

    private val PREFIXED = Regex("""^([A-Za-z ]+: )(.+)$""", RegexOption.DOT_MATCHES_ALL)
    private val QUOTED = Regex(""""([^"]*[가-힣][^"]*)"""")
}

/**
 * Display-only translation for screens whose data is sent back to the API (organizer/admin event
 * lists feed the Edit form), so the stored Korean text is never overwritten by a machine translation.
 */
@Composable
fun translatedText(text: String): String =
    produceState(initialValue = text, text, EventTranslator.enabled.value) {
        value = EventTranslator.translateMixed(text)
    }.value
