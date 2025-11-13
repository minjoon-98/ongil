package kr.co.ongil

import android.app.Application
import android.util.Log
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kr.co.ongil.presentation.ui.map.TMapViewManager

@HiltAndroidApp
class OngilApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()

        /*
        // TMap 캐시 워밍 (백그라운드에서 비동기로)
        applicationScope.launch {
            try {
                Log.d("OngilApplication", "🔥 TMap 캐시 워밍 시작")
                TMapViewManager.prewarmCache(applicationContext)
                Log.d("OngilApplication", "✅ TMap 캐시 워밍 완료")
            } catch (e: Exception) {
                Log.e("OngilApplication", "❌ TMap 캐시 워밍 실패", e)
            }
        }

         */
    }

    override fun onLowMemory() {
        super.onLowMemory()
        Log.w("OngilApplication", "⚠️ 메모리 부족 - TMap 캐시 해제")
        TMapViewManager.release()
    }
}