package com.rally.tracker.ui.welcome

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.R
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.WarningTint
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

@Composable
fun WelcomeScreen(viewModel: SignInViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    Column(
        Modifier
            .fillMaxSize()
            .background(RallyColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Spacer(Modifier.size(48.dp))
        Box(
            Modifier
                .size(128.dp)
                .clip(RoundedCornerShape(36.dp))
                .background(Brush.linearGradient(listOf(RallyColors.Coral, RallyColors.Grape, RallyColors.Sky))),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(128.dp))
        }
        Spacer(Modifier.size(Spacing.s))
        Text(
            stringResource(R.string.app_name),
            style = RallyType.LargeTitle.copy(fontSize = 44.sp, lineHeight = 50.sp),
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.tagline),
            style = RallyType.Title.copy(color = RallyColors.TextSecondaryAccessible, fontWeight = FontWeight.Medium),
            textAlign = TextAlign.Center,
        )
        Text(
            "Log a set in seconds, see what you lifted last time, and beat it. Everything stays on your phone.",
            style = RallyType.Body.copy(color = RallyColors.TextSecondaryAccessible),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(Spacing.xl))

        state.error?.let { message ->
            RallyCard(color = WarningTint, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = RallyColors.WarningInk)
                    Text(message, style = RallyType.Body)
                }
            }
        }

        GoogleSignInButton(
            busy = state.busy,
            onClick = { activity?.let(viewModel::signIn) },
        )
        LinkButton("Continue without signing in", onClick = viewModel::continueWithoutSignIn)
        Text(
            "Google sign-in is only used for your name and photo. Your workouts never leave this phone unless you export or share them.",
            style = RallyType.Caption,
            textAlign = TextAlign.Center,
        )
    }
}

/** White "Sign in with Google" button following Google's branding (G mark, neutral outline). */
@Composable
fun GoogleSignInButton(busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "Sign in with Google") {
    Button(
        onClick = onClick,
        enabled = !busy,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .border(1.dp, RallyColors.Divider, RallyShapes.Button),
        shape = RallyShapes.Button,
        colors = ButtonDefaults.buttonColors(
            containerColor = RallyColors.Surface,
            contentColor = RallyColors.TextPrimary,
            disabledContainerColor = RallyColors.Surface,
            disabledContentColor = RallyColors.TextSecondaryAccessible,
        ),
        elevation = null,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = RallyColors.Sky)
        } else {
            Image(painterResource(R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.size(Spacing.m))
        Text(label, style = RallyType.Headline)
    }
}
