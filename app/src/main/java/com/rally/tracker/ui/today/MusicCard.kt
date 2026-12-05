package com.rally.tracker.ui.today

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.rally.tracker.music.NowPlaying
import com.rally.tracker.music.NowPlayingInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import kotlinx.coroutines.delay

private const val YT_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"

/**
 * Shows and controls whatever is playing (YouTube Music, Spotify, ...). With notification access
 * it shows the song, artist and cover and talks to the player directly; without it, it falls back
 * to media keys, which need no permission.
 */
@Composable
fun MusicCard(accent: Accent, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    var hasAccess by remember { mutableStateOf(NowPlaying.hasAccess(context)) }
    LifecycleResumeEffect(Unit) {
        hasAccess = NowPlaying.hasAccess(context)
        onPauseOrDispose {}
    }
    val nowPlaying by remember(hasAccess) { NowPlaying.observe(context) }.collectAsStateWithLifecycle(initialValue = null)

    // Fallback state for media keys when Rally can't see the session.
    var keyPlaying by remember { mutableStateOf(audio?.isMusicActive == true) }
    LaunchedEffect(audio, hasAccess) {
        while (!hasAccess) {
            keyPlaying = audio?.isMusicActive == true
            delay(1_000)
        }
    }
    val track = nowPlaying
    val playing = track?.playing ?: keyPlaying

    RallyCard(modifier = modifier, contentPadding = PaddingValues(start = Spacing.l, end = Spacing.s, top = Spacing.m, bottom = Spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(
                Modifier.weight(1f).clickable(role = Role.Button) {
                    if (track != null) track.openPlayer(context) else openYouTubeMusic(context, null)
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                AlbumArt(track)
                Column(Modifier.weight(1f)) {
                    if (track != null) {
                        Text(track.title ?: "Unknown song", style = RallyType.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            track.artist ?: if (playing) "Playing" else "Paused",
                            style = RallyType.Caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(if (playing) "Music · playing" else "Music", style = RallyType.Headline)
                        Text("Open YouTube Music", style = RallyType.Caption.copy(color = RallyColors.SkyInk))
                    }
                }
            }
            MediaButton(Icons.Rounded.SkipPrevious, "Previous track") {
                if (track != null) track.previous() else audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            }
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(accent.color),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(onClick = {
                    when {
                        track != null -> if (track.playing) track.pause() else track.play()
                        keyPlaying -> { audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE); keyPlaying = false }
                        audio != null -> { audio.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY); keyPlaying = true }
                    }
                }) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = accent.onColor,
                    )
                }
            }
            MediaButton(Icons.Rounded.SkipNext, "Next track") {
                if (track != null) track.next() else audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            }
        }
        if (!hasAccess) {
            Text(
                "Show the song and cover",
                style = RallyType.Caption.copy(color = RallyColors.SkyInk),
                modifier = Modifier
                    .padding(start = 56.dp)
                    .clickable(role = Role.Button) { NowPlaying.requestAccess(context) }
                    .padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun AlbumArt(track: NowPlayingInfo?) {
    val shape = RoundedCornerShape(10.dp)
    val art = track?.art
    when {
        art != null -> Image(
            art.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(shape),
        )
        track?.artUri != null -> AsyncImage(
            model = track.artUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(shape).background(Accent.Coral.tint),
        )
        else -> IconBadge(Icons.Rounded.MusicNote, Accent.Coral)
    }
}

@Composable
private fun MediaButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label, tint = RallyColors.TextPrimary) }
}

private fun AudioManager.sendMediaKey(code: Int) {
    val now = SystemClock.uptimeMillis()
    dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
    dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
}

/** Opens the YouTube Music app (or the website), optionally on a search. */
fun openYouTubeMusic(context: Context, search: String?) {
    val url = if (search == null) "https://music.youtube.com/" else "https://music.youtube.com/search?q=${android.net.Uri.encode(search)}"
    val app = Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(YT_MUSIC_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(app)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // No browser either; nothing to open.
        }
    }
}
