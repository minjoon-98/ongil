package kr.co.ongil.presentation.ui.map

import android.content.Context
import android.util.Log
import android.view.ViewGroup
import com.skt.tmap.TMapView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TMapViewManager {
    private var cachedTMapView: TMapView? = null
    private var isInitialized = false
    private var isPrewarming = false

    /**
     * 앱 시작 시 미리 TMapView를 초기화 (캐시 워밍)
     */
    suspend fun prewarmCache(
        context: Context,
        defaultLat: Double = 37.5665,
        defaultLon: Double = 126.9780,
        zoomLevel: Int = 15
    ) = withContext(Dispatchers.Main) {
        if (isInitialized || isPrewarming) {
            Log.d("TMapManager", "⚠️ 이미 초기화되었거나 워밍 중")
            return@withContext
        }

        isPrewarming = true

        try {
            Log.d("TMapManager", "🔥 캐시 워밍 시작...")

            val tMapView = TMapView(context.applicationContext).apply {
                setZoomLevel(zoomLevel)
                setCenterPoint(defaultLat, defaultLon)
                setCompassMode(false)
            }

            cachedTMapView = tMapView
            isInitialized = true

            Log.d("TMapManager", "✅ 캐시 워밍 완료 - 지도 준비됨!")
        } catch (e: Exception) {
            Log.e("TMapManager", "❌ 캐시 워밍 실패", e)
        } finally {
            isPrewarming = false
        }
    }

    suspend fun getTMapView(
        context: Context,
        defaultLat: Double = 37.5665,
        defaultLon: Double = 126.9780,
        zoomLevel: Int = 15
    ): TMapView = withContext(Dispatchers.Main) {
        // 워밍 중이면 잠깐 대기
        while (isPrewarming) {
            kotlinx.coroutines.delay(100)
        }

        if (cachedTMapView != null && isInitialized) {
            Log.d("TMapManager", "✅ 워밍된 TMapView 반환 - 즉시 표시!")

            // ⭐ 중요: 기존 부모에서 제거
            val cached = cachedTMapView!!
            (cached.parent as? ViewGroup)?.removeView(cached)

            return@withContext cached
        }

        Log.d("TMapManager", "🔄 새 TMapView 생성 중... (워밍 안됨)")
        val tMapView = TMapView(context.applicationContext).apply {
            setZoomLevel(zoomLevel)
            setCenterPoint(defaultLat, defaultLon)
            setCompassMode(false)
        }

        cachedTMapView = tMapView
        isInitialized = true

        tMapView
    }

    fun updateCenter(lat: Double, lon: Double) {
        cachedTMapView?.setCenterPoint(lat, lon)
        Log.d("TMapManager", "📍 지도 중심 이동: ($lat, $lon)")
    }

    fun setZoomLevel(level: Int) {
        cachedTMapView?.setZoomLevel(level)
        Log.d("TMapManager", "🔍 줌 레벨 변경: $level")
    }

    fun release() {
        // 부모에서 제거
        val view = cachedTMapView
        if (view != null) {
            (view.parent as? ViewGroup)?.removeView(view)
            view.onDestroy()
        }

        cachedTMapView = null
        isInitialized = false
        isPrewarming = false
        Log.d("TMapManager", "🗑️ TMapView 캐시 해제")
    }
}