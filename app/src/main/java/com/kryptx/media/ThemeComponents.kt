package com.kryptx.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val BgDeep = Color(0xFF070C14)
val BgDark = Color(0xFF0C1420)
val CardTop = Color(0xFF162235)
val CardBottom = Color(0xFF0F1826)
val CardBorder = Color(0xFF283B55)
val CyanNeon = Color(0xFF00E5FF)
val MintGlow = Color(0xFF25F4C8)
val BlueGlow = Color(0xFF4C8DFF)
val AmberNeon = Color(0xFFFF9820)
val RedAlert = Color(0xFFFF4B5C)
val TextWhite = Color(0xFFF3F8FF)
val TextSub = Color(0xFF8EA3C0)

@Composable
fun KryptxLogoBox(size: Dp = 42.dp) {
    val corner = size * 0.24f
    Box(
        modifier = Modifier
            .size(size)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(CyanNeon.copy(alpha = 0.28f), BlueGlow.copy(alpha = 0.14f), Color.Transparent),
                        center = center,
                        radius = this.size.maxDimension * 0.9f
                    )
                )
            }
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(Color(0xFF19283D), Color(0xFF0A111C))))
            .border(
                width = (size * 0.04f).coerceAtLeast(1.4.dp),
                brush = Brush.linearGradient(listOf(CyanNeon, BlueGlow)),
                shape = RoundedCornerShape(corner)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.18f)) {
            val w = this.size.width
            val h = this.size.height

            val stem = Path().apply {
                moveTo(w * 0.12f, h * 0.06f)
                lineTo(w * 0.36f, h * 0.06f)
                lineTo(w * 0.36f, h * 0.94f)
                lineTo(w * 0.12f, h * 0.94f)
                close()
            }
            drawPath(stem, Brush.verticalGradient(listOf(MintGlow, CyanNeon)))

            val topArm = Path().apply {
                moveTo(w * 0.36f, h * 0.48f)
                lineTo(w * 0.72f, h * 0.06f)
                lineTo(w * 0.94f, h * 0.06f)
                lineTo(w * 0.50f, h * 0.56f)
                close()
            }
            drawPath(topArm, Brush.linearGradient(listOf(CyanNeon, MintGlow)))

            val botArm = Path().apply {
                moveTo(w * 0.44f, h * 0.52f)
                lineTo(w * 0.58f, h * 0.44f)
                lineTo(w * 0.94f, h * 0.94f)
                lineTo(w * 0.69f, h * 0.94f)
                close()
            }
            drawPath(botArm, Brush.linearGradient(listOf(CyanNeon, BlueGlow)))
        }
    }
}

@Composable
fun GlassNeonCard(
    modifier: Modifier = Modifier,
    glowColor: Color = Color.Transparent,
    borderColors: List<Color> = listOf(Color(0xFF334A6B), Color(0xFF1A283D)),
    cornerRadius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .drawBehind {
                if (glowColor != Color.Transparent) {
                    drawRoundRect(
                        color = glowColor.copy(alpha = 0.14f),
                        topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                        size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                        cornerRadius = CornerRadius((cornerRadius + 3.dp).toPx())
                    )
                }
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(CardTop, CardBottom)))
            .border(1.3.dp, Brush.linearGradient(borderColors), shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun NeonGradientButton(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .drawBehind {
                if (enabled) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(MintGlow.copy(alpha = 0.28f), BlueGlow.copy(alpha = 0.28f))
                        ),
                        topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                        size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                        cornerRadius = CornerRadius(30.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    if (enabled) listOf(MintGlow, CyanNeon, BlueGlow)
                    else listOf(Color(0xFF283548), Color(0xFF202A3A))
                )
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) BgDeep else TextSub,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun QualityBadge(text: String, color: Color = CyanNeon) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
    }
}
