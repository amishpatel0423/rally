package com.rally.tracker.ui.today

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.background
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
 * Controls whatever is playing (YouTube Music, Spotify, ...) through media keys, so no extra
 * permission is needed, plus shortcuts into YouTube Music.
 */
@Composable
fun MusicCard(accent: Accent, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    var playing by remember { mutableStateOf(audio?.isMusicActive == true) }
    LaunchedEffect(audio) {
        while (true) {
            playing = audio?.isMusicActive == true
            delay(1_000)
        }
    }

    RallyCard(modifier = modifier, contentPadding = PaddingValues(start = Spacing.l, end = Spacing.s, top = Spacing.m, bottom = Spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            IconBadge(Icons.Rounded.MusicNote, Accent.Coral)
            Column(Modifier.weight(1f)) {
                Text(if (playing) "Music · playing" else "Music", style = RallyType.Headline)
                Text(
                    "Open YouTube Music",
                    style = RallyType.Caption.copy(color = RallyColors.SkyInk),
                    modifier = Modifier.clickable(role = Role.Button) { openYouTubeMusic(context, null) }.padding(vertical = 4.dp),
                )
            }
            MediaButton(Icons.Rounded.SkipPrevious, "Previous track") { audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(accent.color),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(onClick = {
                    if (playing) {
                        audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                        playing = false
                    } else if (audio != null) {
                        audio.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                        playing = true
                    }
                }) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = accent.onColor,
                    )
                }
            }
            MediaButton(Icons.Rounded.SkipNext, "Next track") { audio?.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        }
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
