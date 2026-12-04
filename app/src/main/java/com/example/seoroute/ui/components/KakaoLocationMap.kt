package com.example.seoroute.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.seoroute.BuildConfig
import com.example.seoroute.R
import com.example.seoroute.ui.theme.SeoMapBg
import com.example.seoroute.ui.theme.SeoTextSecondary
import com.kakao.vectormap.GestureType
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.KakaoMapSdk
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle

/** Kakao Maps SDK setup. The native app key comes from local.properties (KAKAO_NATIVE_APP_KEY). */
object KakaoMaps {
    private const val TAG = "KakaoMaps"
    private var initialized = false

    /**
     * The SDK only ships ARM native code (libK3fAndroid.so). On an x86_64 emulator that installs the
     * x86_64 copies of the app's other native libraries, it is missing, so fall back to the
     * illustrative map instead of crashing. Install with `adb install --abi arm64-v8a` to test there.
     */
    private val nativeLibraryLoaded: Boolean by lazy {
        runCatching { System.loadLibrary("K3fAndroid") }
            .onFailure { Log.w(TAG, "Kakao Maps native library unavailable on this ABI", it) }
            .isSuccess
    }

    val isConfigured: Boolean get() = BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank() && nativeLibraryLoaded

    fun init(context: Context) {
        if (initialized || !isConfigured) return
        KakaoMapSdk.init(context.applicationContext, BuildConfig.KAKAO_NATIVE_APP_KEY)
        initialized = true
        Log.d(TAG, "Kakao Maps SDK initialized")
    }

    /** Opens the place in the Kakao Map app, or kakao map web if the app is not installed. */
    fun openInKakaoMap(context: Context, name: String, latitude: Double, longitude: Double) {
        // The https link opens the browser (the app doesn't claim it), so try the app's own scheme first.
        val app = Uri.parse("kakaomap://look?p=$latitude,$longitude")
        val label = name.replace(",", " ").ifBlank { "Venue" }
        val web = Uri.parse("https://map.kakao.com/link/map/${Uri.encode(label)},$latitude,$longitude")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, app)) }
            .recoverCatching { context.startActivity(Intent(Intent.ACTION_VIEW, web)) }
    }
}

private const val DEFAULT_ZOOM = 16

/**
 * Kakao map centered on one venue with a pin. Not draggable by default so it can sit inside a
 * scrolling screen. Shows a short message instead of the map if the SDK reports an error
 * (for example, this build's key hash is not registered in the Kakao console).
 */
@Composable
fun KakaoLocationMap(
    latitude: Double,
    longitude: Double,
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
    interactive: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var kakaoMap by remember { mutableStateOf<KakaoMap?>(null) }
    var mapError by remember { mutableStateOf<String?>(null) }
    val mapView = remember {
        KakaoMaps.init(context)
        MapView(context).apply {
            start(
                object : MapLifeCycleCallback() {
                    override fun onMapDestroy() {
                        kakaoMap = null
                    }

                    override fun onMapError(error: Exception) {
                        Log.w("KakaoMaps", "Map error", error)
                        mapError = error.message ?: "Map unavailable"
                    }
                },
                object : KakaoMapReadyCallback() {
                    override fun onMapReady(map: KakaoMap) {
                        if (!interactive) {
                            GestureType.entries.forEach { map.setGestureEnable(it, false) }
                        }
                        kakaoMap = map
                    }

                    override fun getPosition(): LatLng = LatLng.from(latitude, longitude)

                    override fun getZoomLevel(): Int = DEFAULT_ZOOM
                }
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.resume()
                Lifecycle.Event.ON_PAUSE -> mapView.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.finish()
        }
    }

    // Re-center and re-pin when the map becomes ready or the coordinates change (address search).
    LaunchedEffect(kakaoMap, latitude, longitude) {
        val map = kakaoMap ?: return@LaunchedEffect
        val position = LatLng.from(latitude, longitude)
        val pin = ContextCompat.getDrawable(context, R.drawable.ic_org_map_pin_filled)
            ?.toBitmap(width = 72, height = 72)
        val layer = map.labelManager?.layer ?: return@LaunchedEffect
        layer.removeAll()
        if (pin != null) layer.addLabel(LabelOptions.from(position).setStyles(LabelStyle.from(pin)))
        map.moveCamera(CameraUpdateFactory.newCenterPosition(position, DEFAULT_ZOOM))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(SeoMapBg)
    ) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        mapError?.let {
            Box(Modifier.fillMaxSize().background(SeoMapBg), contentAlignment = Alignment.Center) {
                Text("Map unavailable", color = SeoTextSecondary, fontSize = 12.sp)
            }
        }
    }
}
