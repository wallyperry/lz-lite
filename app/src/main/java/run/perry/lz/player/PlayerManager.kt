package run.perry.lz.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import run.perry.lz.utils.Log

object PlayerManager {
    private val controller by lazy { PlayerControllerImpl() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var connectionJob: Job? = null

    fun getController(): PlayerController = controller

    fun connect(context: Context) {
        if (connectionJob?.isActive == true) return
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, MusicService::class.java))
        val mainExecutor = ContextCompat.getMainExecutor(appContext)

        connectionJob = scope.launch {
            var retryDelay = 1000L
            while (isActive) {
                val disconnected = CompletableDeferred<Unit>()
                val future = MediaController.Builder(appContext, token)
                    .setListener(object : MediaController.Listener {
                        override fun onDisconnected(controller: MediaController) {
                            disconnected.complete(Unit)
                        }
                    })
                    .buildAsync()
                val result = CompletableDeferred<MediaController>()
                future.addListener({
                    try {
                        result.complete(future.get())
                    } catch (error: Exception) {
                        result.completeExceptionally(error)
                    }
                }, mainExecutor)

                var connected: MediaController? = null
                try {
                    val player = result.await()
                    connected = player
                    if (player.isConnected) {
                        controller.attach(player)
                        retryDelay = 1000L
                        disconnected.await()
                    }
                } catch (cancelled: CancellationException) {
                    if (!isActive) throw cancelled
                } catch (error: Exception) {
                    Log.w("Could not connect to the music session", error)
                } finally {
                    connected?.let(controller::detach)
                    MediaController.releaseFuture(future)
                }
                delay(retryDelay)
                retryDelay = (retryDelay * 2).coerceAtMost(30_000L)
            }
        }
    }
}
