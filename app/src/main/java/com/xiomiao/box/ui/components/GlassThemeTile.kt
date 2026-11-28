package com.xiomiao.box.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xiomiao.box.audio.LocalUiSounds
import com.xiomiao.box.data.GlassTheme
import com.xiomiao.box.data.resolveGlass
import com.xiomiao.box.glass.glass
import com.xiomiao.box.ui.LocalAppSettings

private val SelectBlue = Color(0xFF4C8DFF)

@Composable
fun GlassThemeTile(
    theme: GlassTheme,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalAppSettings.current
    val spec = remember(theme, s.params) { resolveGlass(s, theme) }
    val sounds = LocalUiSounds.current
    val shape = RoundedCornerShape(30.dp)
    Column(
        modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) {
            sounds.tap()
            onClick()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .border(if (selected) 3.dp else 1.dp, if (selected) SelectBlue else Color.White.copy(alpha = 0.2f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.68f)
                    .height(48.dp)
                    .glass(cornerRadius = 24.dp, params = spec.params),
            )
        }
        Text(
            label,
            modifier = Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) SelectBlue else Color.White,
        )
    }
}
