package run.perry.lz.player

import com.danikula.videocache.HttpProxyCacheServer
import run.perry.lz.utils.Log
import run.perry.lz.utils.appContext
import run.perry.lz.utils.playableUrl
import java.io.File

object ProxyCacheManager {
    private val proxy by lazy {
        try {
            HttpProxyCacheServer.Builder(appContext())
                .cacheDirectory(File(appContext().cacheDir, "media_cache"))
                .maxCacheSize(512L * 1024 * 1024)
                .build()
        } catch (error: IllegalStateException) {
            Log.w("Unable to start the media cache", error)
            null
        }
    }

    fun getProxyUrl(url: String): String = proxy?.getProxyUrl(url) ?: url

    fun isFullyCached(url: String?): Boolean {
        val source = url.playableUrl() ?: return false
        return proxy?.isCached(source) == true
    }
}
