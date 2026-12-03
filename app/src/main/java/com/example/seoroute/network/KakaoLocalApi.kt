package com.example.seoroute.network

import com.example.seoroute.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** One place returned by Kakao keyword search, ready to fill the event venue fields. */
data class KakaoPlace(
    val name: String,
    val address: String,
    val district: String?,
    val latitude: Double,
    val longitude: Double
)

/**
 * Kakao Local keyword search (`GET /v2/local/search/keyword.json`), used by "Select Address".
 * Needs KAKAO_REST_API_KEY in local.properties.
 */
object KakaoLocalApi {
    private const val KEYWORD_URL = "https://dapi.kakao.com/v2/local/search/keyword.json"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean get() = BuildConfig.KAKAO_REST_API_KEY.isNotBlank()

    suspend fun searchPlaces(query: String): Result<List<KakaoPlace>> = withContext(Dispatchers.IO) {
        runCatching {
            check(isConfigured) { "Address search is not set up. Add KAKAO_REST_API_KEY to local.properties." }
            val url = KEYWORD_URL.toHttpUrl().newBuilder()
                .addQueryParameter("query", query.trim())
                .addQueryParameter("size", "15")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "KakaoAK ${BuildConfig.KAKAO_REST_API_KEY}")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                check(response.isSuccessful) { "Address search failed (HTTP ${response.code})." }
                val documents = JSONObject(body).optJSONArray("documents") ?: return@use emptyList()
                (0 until documents.length()).mapNotNull { i ->
                    val doc = documents.getJSONObject(i)
                    val lng = doc.optString("x").toDoubleOrNull() ?: return@mapNotNull null
                    val lat = doc.optString("y").toDoubleOrNull() ?: return@mapNotNull null
                    val address = doc.optString("road_address_name").ifBlank { doc.optString("address_name") }
                    KakaoPlace(
                        name = doc.optString("place_name"),
                        address = address,
                        district = districtOf(doc.optString("address_name")),
                        latitude = lat,
                        longitude = lng
                    )
                }
            }
        }
    }

    /** "서울 마포구 서교동 367-11" → "마포구", the same form the Seoul Open API import stores. */
    internal fun districtOf(address: String): String? =
        address.split(" ").firstOrNull { it.length > 1 && it.endsWith("구") }
}
