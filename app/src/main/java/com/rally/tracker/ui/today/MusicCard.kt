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
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
 * The music bar at the top of Today: shows and controls whatever is playing (YouTube Music,
 * Spotify, ...), and opens YouTube Music when tapped. With notification access it shows the song,
 * artist and cover and talks to the player directly; without it, the buttons send media keys.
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

    RallyCard(modifier = modifier) {
        // Tapping the song area always opens YouTube Music.
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClickLabel = "Open YouTube Music") { openYouTubeMusic(context, null) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            AlbumArt(track)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (track != null) (if (playing) "NOW PLAYING" else "PAUSED") else "MUSIC",
                    style = RallyType.Caption.copy(color = Accent.Coral.ink, fontWeight = FontWeight.SemiBold),
                )
                Text(
                    track?.title ?: if (playing) "Music is playing" else "Play something",
                    style = RallyType.Headline,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track?.artist ?: "Tap to open YouTube Music",
                    style = RallyType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = RallyColors.TextSecondary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.size(Spacing.s))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xl, Alignment.CenterHorizontally),
        ) {
            MediaButton(Icons.Rounded.SkipPrevious, "Previous track") {
                if (track != null) track.previous() else audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            }
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Accent.Coral.color),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(onClick = {
                    when {
                        track != null -> if (track.playing) track.pause() else track.play()
                        keyPlaying -> { audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE); keyPlaying = false }
                        audio != null -> { audio.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY); keyPlaying = true }
                    }
                }, modifier = Modifier.size(64.dp)) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = Accent.Coral.onColor,
                        modifier = Modifier.size(32.dp),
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
                    .align(Alignment.CenterHorizontally)
                    .clickable(role = Role.Button) { NowPlaying.requestAccess(context) }
                    .padding(vertical = 6.dp, horizontal = Spacing.s),
            )
        }
    }
}

@Composable
private fun AlbumArt(track: NowPlayingInfo?) {
    val shape = RoundedCornerShape(14.dp)
    val art = track?.art
    val size = Modifier.size(80.dp).clip(shape)
    when {
        art != null -> Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = size)
        track?.artUri != null -> AsyncImage(
            model = track.artUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = size.background(Accent.Coral.tint),
        )
        else -> Box(size.background(Accent.Coral.tint), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Accent.Coral.ink, modifier = Modifier.size(36.dp))
        }
    }
}

@Composable
private fun MediaButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(56.dp)) {
        Icon(icon, contentDescription = label, tint = RallyColors.TextPrimary, modifier = Modifier.size(32.dp))
    }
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
