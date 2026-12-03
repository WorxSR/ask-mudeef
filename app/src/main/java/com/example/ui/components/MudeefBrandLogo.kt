package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R

/**
 * Shared botanical herb logo (🌿) used across Splash, Welcome, Header, and Launcher.
 * Directly renders the bundled user-provided asset (`mudeef_herb_logo.png`).
 */
@Composable
fun MudeefBranchLogo(
    modifier: Modifier = Modifier,
    monochromeColor: Color? = null,
    contentDescription: String? = null,
) {
    Image(
        painter = painterResource(id = R.drawable.mudeef_herb_logo),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        colorFilter = monochromeColor?.let { ColorFilter.tint(it) },
        modifier = modifier,
    )
}
