package com.ridepilot.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.ui.theme.BrandCharcoal
import com.ridepilot.app.ui.theme.BrandEmerald

/**
 * Custom RidePilot geometric navigation-pilot emblem.
 */
@Composable
fun RidePilotLogo(
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val cornerRadius = size * 0.28f
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(BrandCharcoal)
            .border(1.dp, BrandEmerald.copy(alpha = 0.55f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.66f)) {
            val w = this.size.width
            val h = this.size.height

            val outerArrow = Path().apply {
                moveTo(w * 0.50f, h * 0.06f)
                lineTo(w * 0.90f, h * 0.88f)
                lineTo(w * 0.50f, h * 0.68f)
                lineTo(w * 0.10f, h * 0.88f)
                close()
            }
            drawPath(path = outerArrow, color = Color(0xFF16A34A))

            val innerArrow = Path().apply {
                moveTo(w * 0.50f, h * 0.22f)
                lineTo(w * 0.72f, h * 0.70f)
                lineTo(w * 0.50f, h * 0.59f)
                lineTo(w * 0.28f, h * 0.70f)
                close()
            }
            drawPath(path = innerArrow, color = Color.White)

            drawCircle(
                color = Color(0xFF22C55E),
                radius = w * 0.08f,
                center = Offset(w * 0.50f, h * 0.88f)
            )
        }
    }
}

/**
 * High-recognition original brand badges matching the authentic colors,
 * emblems, and wordmark styles of Indian cab, auto, and delivery platforms.
 */
@Composable
fun PlatformLogo(
    platform: SupportedPlatform,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(size * 0.26f)

    when (platform) {
        SupportedPlatform.UBER -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFF000000)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Uber",
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = (size.value * 0.30f).sp,
                    letterSpacing = (-0.5).sp
                )
            }
        }

        SupportedPlatform.OLA -> {
            // Iconic Ola white/charcoal badge with thick electric lime-green torus ring
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color.White)
                    .border(1.dp, Color(0xFFE5E7EB), shape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(size * 0.64f)) {
                    val outerRadius = this.size.minDimension * 0.42f
                    val ringStroke = this.size.minDimension * 0.23f
                    drawCircle(
                        color = Color(0xFF111827),
                        radius = outerRadius + ringStroke * 0.55f
                    )
                    drawCircle(
                        color = Color(0xFFC2E500),
                        radius = outerRadius * 0.76f,
                        style = Stroke(width = ringStroke)
                    )
                    drawCircle(
                        color = Color(0xFF111827),
                        radius = outerRadius * 0.36f
                    )
                }
            }
        }

        SupportedPlatform.RAPIDO -> {
            // Iconic Rapido yellow tile with bold dark emblem + wordmark
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFFF9C935)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "rapido",
                        color = Color(0xFF111827),
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Italic,
                        fontSize = (size.value * 0.22f).sp,
                        letterSpacing = (-0.3).sp
                    )
                }
            }
        }

        SupportedPlatform.ZOMATO -> {
            // Authentic Zomato crimson tile with lowercase italic white "zomato"
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFFE23744)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "zomato",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                    fontSize = (size.value * 0.21f).sp,
                    letterSpacing = (-0.4).sp
                )
            }
        }

        SupportedPlatform.SWIGGY -> {
            // Authentic Swiggy orange tile with white pin + S-curve
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFFFC8019)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(size * 0.62f)) {
                    val w = this.size.width
                    val h = this.size.height
                    val pin = Path().apply {
                        moveTo(w * 0.50f, h * 0.96f)
                        cubicTo(w * 0.14f, h * 0.66f, w * 0.08f, h * 0.36f, w * 0.20f, h * 0.19f)
                        cubicTo(w * 0.35f, h * 0.01f, w * 0.65f, h * 0.01f, w * 0.80f, h * 0.19f)
                        cubicTo(w * 0.92f, h * 0.36f, w * 0.86f, h * 0.66f, w * 0.50f, h * 0.96f)
                        close()
                    }
                    drawPath(pin, color = Color.White)
                    val sCut = Path().apply {
                        moveTo(w * 0.62f, h * 0.30f)
                        lineTo(w * 0.34f, h * 0.30f)
                        lineTo(w * 0.34f, h * 0.45f)
                        lineTo(w * 0.64f, h * 0.45f)
                        lineTo(w * 0.64f, h * 0.60f)
                        lineTo(w * 0.38f, h * 0.60f)
                    }
                    drawPath(
                        path = sCut,
                        color = Color(0xFFFC8019),
                        style = Stroke(width = w * 0.10f, cap = StrokeCap.Round)
                    )
                }
            }
        }

        SupportedPlatform.BLINKIT -> {
            // Authentic Blinkit yellow tile: "blink" (black) + "it" (Blinkit green)
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFFF8CB46)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFF111827))) { append("blink") }
                        withStyle(SpanStyle(color = Color(0xFF0C831F))) { append("it") }
                    },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.22f).sp,
                    letterSpacing = (-0.5).sp
                )
            }
        }

        SupportedPlatform.ZEPTO -> {
            // Authentic Zepto deep violet tile with coral-white "zepto"
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFF3C006B)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "zepto",
                    color = Color(0xFFFF4D6D),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.24f).sp,
                    letterSpacing = (-0.4).sp
                )
            }
        }

        SupportedPlatform.INSTAMART -> {
            // Swiggy Instamart purple/orange split emblem
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFF6D28D9)),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "insta",
                        color = Color(0xFFFB923C),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (size.value * 0.22f).sp
                    )
                }
            }
        }

        SupportedPlatform.FLIPKART_MINUTES -> {
            // Flipkart Minutes blue + yellow flash mark
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFF2874F0)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(size * 0.56f)) {
                    val w = this.size.width
                    val h = this.size.height
                    val flash = Path().apply {
                        moveTo(w * 0.58f, h * 0.04f)
                        lineTo(w * 0.18f, h * 0.54f)
                        lineTo(w * 0.48f, h * 0.54f)
                        lineTo(w * 0.38f, h * 0.96f)
                        lineTo(w * 0.84f, h * 0.42f)
                        lineTo(w * 0.54f, h * 0.42f)
                        close()
                    }
                    drawPath(flash, color = Color(0xFFFFE500))
                }
            }
        }

        SupportedPlatform.PORTER -> {
            // Authentic Porter royal blue tile with bold white "PORTER"
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFF0052CC)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "PORTER",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.17f).sp,
                    letterSpacing = 0.2.sp
                )
            }
        }

        SupportedPlatform.OTHER -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Color(0xFF475569)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalShipping,
                    contentDescription = platform.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
            }
        }
    }
}
