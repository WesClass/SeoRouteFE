package com.example.seoroute.network

/** One place returned by Kakao keyword search, ready to fill the event venue fields. */
data class KakaoPlace(
    val name: String,
    val address: String,
    val district: String?,
    val latitude: Double,
    val longitude: Double
)

/**
 * "Select Address" search. The backend calls Kakao Local keyword search (`GET /geo/search`) with
 * the REST key kept on the server, so the key is never shipped inside the APK.
 */
object KakaoLocalApi {
    suspend fun searchPlaces(query: String): Result<List<KakaoPlace>> =
        SeoRouteApiClient.searchPlaces(query.trim())
}
