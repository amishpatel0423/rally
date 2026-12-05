package com.rally.tracker.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Exists only so the user can grant Rally "notification access", which Android requires before an
 * app may see other apps' media sessions (song title, artist and cover). Rally never reads, stores
 * or acts on notifications themselves.
 */
class MediaListenerService : NotificationListenerService()

/** What another app is playing right now. */
data class NowPlayingInfo(
    val title: String?,
    val artist: String?,
    val art: Bitmap?,
    val artUri: String?,
    val playing: Boolean,
    val packageName: String,
    val controller: MediaController,
) {
    fun play() = controller.transportControls.play()
    fun pause() = controller.transportControls.pause()
    fun next() = controller.transportControls.skipToNext()
    fun previous() = controller.transportControls.skipToPrevious()

    /** The playing app's own screen, for when the user taps the song. */
    fun openPlayer(context: Context) {
        val intent = controller.sessionActivity
        if (intent != null) {
            runCatching { intent.send() }.onSuccess { return }
        }
        context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let { runCatching { context.startActivity(it) } }
    }
}

object NowPlaying {
    private fun component(context: Context) = ComponentName(context, MediaListenerService::class.java)

    fun hasAccess(context: Context): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    /** Opens the system screen where the user turns on notification access for Rally. */
    fun requestAccess(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= 30) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString())
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        val fallback = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    /**
     * The current media session (preferring one that is playing), updated as tracks change.
     * Emits null when nothing is playing or access hasn't been granted.
     */
    fun observe(context: Context): Flow<NowPlayingInfo?> = callbackFlow {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        if (manager == null || !hasAccess(context)) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }
        val tracker = Tracker(manager, component(context)) { trySend(it) }
        try {
            tracker.start()
        } catch (_: SecurityException) {
            trySend(null) // Access was revoked between the check and the call.
        }
        awaitClose { tracker.stop() }
    }.conflate().distinctUntilChanged { a, b ->
        a?.title == b?.title && a?.artist == b?.artist && a?.playing == b?.playing &&
            a?.packageName == b?.packageName && a?.artUri == b?.artUri &&
            (a?.art === b?.art || (a?.art != null && b?.art != null && a.art.sameAs(b.art)))
    }

    /** Follows the active media sessions and reports the one worth showing. */
    private class Tracker(
        private val manager: MediaSessionManager,
        private val component: ComponentName,
        private val onChange: (NowPlayingInfo?) -> Unit,
    ) {
        private val handler = Handler(Looper.getMainLooper())
        private var current: MediaController? = null

        private val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = report()
            override fun onPlaybackStateChanged(state: PlaybackState?) = report()
            override fun onSessionDestroyed() = repick(sessions())
        }
        private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { repick(it.orEmpty()) }

        fun start() {
            manager.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
            repick(sessions())
        }

        fun stop() {
            runCatching { manager.removeOnActiveSessionsChangedListener(sessionsListener) }
            current?.unregisterCallback(callback)
            current = null
        }

        private fun sessions(): List<MediaController> =
            runCatching { manager.getActiveSessions(component) }.getOrDefault(emptyList())

        private fun repick(controllers: List<MediaController>) {
            val next = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: controllers.firstOrNull { it.metadata != null }
            if (next?.sessionToken != current?.sessionToken) {
                current?.unregisterCallback(callback)
                current = next
                next?.registerCallback(callback, handler)
            }
            report()
        }

        private fun report() = onChange(current?.toInfo())
    }

    fun MediaController.toInfo(): NowPlayingInfo? {
        val meta = metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE) ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        if (title.isNullOrBlank() && artist.isNullOrBlank()) return null
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val artUri = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        return NowPlayingInfo(
            title = title,
            artist = artist,
            art = art,
            artUri = artUri,
            playing = playbackState?.state == PlaybackState.STATE_PLAYING || playbackState?.state == PlaybackState.STATE_BUFFERING,
            packageName = packageName,
            controller = this,
        )
    }
}
