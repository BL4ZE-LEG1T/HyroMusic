

package hyro.music.bish4l.ui.player

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.ui.component.frostBlur
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.constants.MiniPlayerHeight
import hyro.music.bish4l.ui.component.LocalGlassEffectConfig
import hyro.music.bish4l.ui.component.BarHaze
import hyro.music.bish4l.ui.component.barHaze
import hyro.music.bish4l.ui.component.liquidGlass

@Composable
fun MiniPlayer(
    modifier: Modifier = Modifier,
    isPlayerExpanded: Boolean = false,
    onClick: () -> Unit = {}
) {
    val perfProfile = LocalPerformanceProfile.current
    
    

    val glassConfig = LocalGlassEffectConfig.current
    // Same rule as the floating nav bar: the haze when the glass is off or can't be drawn.
    val useGlass = glassConfig.navBarEnabled &&
        perfProfile.glassTier == hyro.music.bish4l.ui.utils.GlassTier.FULL
    // textColor defaults to Unspecified (adaptive): resolve it like FloatingNavBar does.
    val contentColor = when {
        glassConfig.textColor.isSpecified -> glassConfig.textColor
        MaterialTheme.colorScheme.surface.luminance() > 0.5f -> Color.Black
        else -> Color.White
    }

    val outlineColor = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }

    val tabBarContentModifier = if (useGlass) {
    if (glassConfig.glassStyle == "frost_blur") {
        Modifier.frostBlur(shape = RoundedCornerShape(percent = 50)).border(1.dp, outlineColor, RoundedCornerShape(percent = 50))
    } else {
        // Same recipe as the mini-player docked in the floating nav bar.
        Modifier.liquidGlass(
            config = glassConfig.copy(blurRadius = 18f, surfaceOpacity = 0.4f),
            shape = RoundedCornerShape(percent = 50),
            applyEdgeEffects = true,
            drawHighlightAndShadow = true,
        )
    }
} else {
        Modifier.barHaze(BarHaze.MINI_PLAYER, RoundedCornerShape(percent = 50))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        FloatingMiniPlayer(
            isInline = false,
            contentColor = contentColor,
            onClick = onClick,
            modifier = Modifier
                .widthIn(max = hyro.music.bish4l.ui.component.FloatingBarMaxWidth)
                .fillMaxWidth()
                .then(tabBarContentModifier)
        )
    }
}
