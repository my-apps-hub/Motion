package com.example.ui.studio.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalProcreatePalette

/**
 * Floating iOS-style frosted popover anchored below the Procreate top bar with an upward
 * pointer caret and outside-tap dismissal.
 */
@Composable
fun ProcreatePopoverHost(
    alignment: Alignment,
    caretBiasFraction: Float,
    maxWidth: Dp = 356.dp,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val palette = LocalProcreatePalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .padding(top = 50.dp, start = 10.dp, end = 10.dp, bottom = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .align(alignment)
                .widthIn(min = 260.dp, max = maxWidth)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            // Upward pointer caret
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
            ) {
                val cx = size.width * caretBiasFraction.coerceIn(0.08f, 0.92f)
                val half = 9.dp.toPx()
                val path = Path().apply {
                    moveTo(cx, 0f)
                    lineTo(cx + half, size.height)
                    lineTo(cx - half, size.height)
                    close()
                }
                drawPath(path, palette.surface)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(20.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface.copy(alpha = 0.96f))
                    .border(1.dp, palette.hairline, RoundedCornerShape(14.dp))
            ) {
                content()
            }
        }
    }
}
