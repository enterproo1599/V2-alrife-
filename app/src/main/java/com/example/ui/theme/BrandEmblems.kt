package com.example.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay

/**
 * Custom luxury vector + monogram emblem featuring letter 'A'
 * built with architectural highway geometry & gold surveying arcs.
 */
@Composable
fun LuxuryLetterAEmblem(
    size: Dp = 88.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "emblemGlow")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(MidnightSlate, DeepSlate)
                )
            )
            .border(
                width = 2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(ChampagneGold, WarmAmber, SoftGold)
                ),
                shape = CircleShape
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.14f)) {
            val w = this.size.width
            val h = this.size.height

            // Topographic engineering compass arcs
            drawCircle(
                color = ChampagneGold.copy(alpha = 0.25f * pulse),
                radius = w * 0.48f,
                style = Stroke(width = 1.6f)
            )
            drawCircle(
                color = WarmAmber.copy(alpha = 0.18f),
                radius = w * 0.36f,
                style = Stroke(width = 1.2f)
            )

            // Stylized geometric highway letter 'A'
            val apex = Offset(w * 0.50f, h * 0.08f)
            val leftFoot = Offset(w * 0.14f, h * 0.88f)
            val rightFoot = Offset(w * 0.86f, h * 0.88f)

            val outerA = Path().apply {
                moveTo(leftFoot.x, leftFoot.y)
                lineTo(apex.x, apex.y)
                lineTo(rightFoot.x, rightFoot.y)
            }
            drawPath(
                path = outerA,
                brush = Brush.linearGradient(
                    colors = listOf(SoftGold, ChampagneGold, WarmAmber)
                ),
                style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Inner parallel highway ribbon stroke
            val innerLeft = Offset(w * 0.28f, h * 0.88f)
            val innerRight = Offset(w * 0.72f, h * 0.88f)
            val innerApex = Offset(w * 0.50f, h * 0.30f)
            drawLine(
                color = DeepSlate,
                start = innerLeft,
                end = innerApex,
                strokeWidth = w * 0.03f
            )
            drawLine(
                color = ChampagneGold.copy(alpha = 0.8f),
                start = innerApex,
                end = innerRight,
                strokeWidth = w * 0.025f
            )

            // Survey station crossbar inside the 'A'
            val crossY = h * 0.63f
            drawLine(
                brush = Brush.horizontalGradient(listOf(WarmAmber, SoftGold, WarmAmber)),
                start = Offset(w * 0.25f, crossY),
                end = Offset(w * 0.75f, crossY),
                strokeWidth = w * 0.075f,
                cap = StrokeCap.Round
            )
            // Golden station benchmark dot at crossbar center
            drawCircle(
                color = DeepSlate,
                radius = w * 0.065f,
                center = Offset(w * 0.50f, crossY)
            )
            drawCircle(
                color = SoftGold,
                radius = w * 0.038f,
                center = Offset(w * 0.50f, crossY)
            )
        }
    }
}

/**
 * Calligraphic Seal / Cartouche Wordmark Badges:
 * Renders office, client, and engineer names like custom luxury brand seals.
 */
@Composable
fun CalligraphicBrandSeal(
    title: String,
    subtitle: String,
    badgeTag: String,
    modifier: Modifier = Modifier,
    darkMode: Boolean = true
) {
    val bg = if (darkMode) MidnightSlate.copy(alpha = 0.90f) else SandstoneSurface
    val textColor = if (darkMode) SoftGold else DeepSlate
    val subColor = if (darkMode) Color(0xFFE2E8F0) else MutedSlateInk

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(
            width = 1.2.dp,
            brush = Brush.horizontalGradient(
                listOf(ChampagneGold.copy(alpha = 0.45f), WarmAmber, ChampagneGold.copy(alpha = 0.45f))
            )
        ),
        shadowElevation = 4.dp
    ) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(1.5.dp)
                            .background(ChampagneGold)
                    )
                    Text(
                        text = "  $badgeTag  ",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = WarmAmber
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(1.5.dp)
                            .background(ChampagneGold)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title,
                    fontFamily = ArefRuqaaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = textColor,
                    textAlign = TextAlign.Center
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontFamily = AmiriFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = subColor,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Animated Luxury Intro Splash Screen ("الدخلة الممتازة") showcasing:
 * - Bespoke 'A' generated + geometric monogram crest
 * - Calligraphic wordmark seals for Office, Client, and Engineer Credit
 */
@Composable
fun LuxuryIntroSplash(
    appTitle: String,
    officeName: String,
    clientName: String,
    engineerCredit: String,
    phone: String,
    onFinished: () -> Unit
) {
    var step1 by remember { mutableStateOf(false) }
    var step2 by remember { mutableStateOf(false) }
    var step3 by remember { mutableStateOf(false) }

    val emblemScale by animateFloatAsState(
        targetValue = if (step1) 1f else 0.72f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "emblemScale"
    )

    LaunchedEffect(Unit) {
        step1 = true
        delay(350)
        step2 = true
        delay(450)
        step3 = true
        delay(1750)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepSlate, Color(0xFF0A101E), MidnightSlate)
                )
            )
    ) {
        // Subtle background architectural contour lines
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = size.height / 14f
            for (i in 1..12) {
                drawLine(
                    color = ChampagneGold.copy(alpha = 0.045f),
                    start = Offset(0f, step * i),
                    end = Offset(size.width, step * (i - 0.6f)),
                    strokeWidth = 1.4f
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.scale(emblemScale)
            ) {
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    border = BorderStroke(2.dp, ChampagneGold),
                    shadowElevation = 18.dp,
                    modifier = Modifier.size(124.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_a_monogram),
                        contentDescription = "شعار التطبيق حرف A",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            AnimatedVisibility(
                visible = step1,
                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 3 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = appTitle,
                        fontFamily = ArefRuqaaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        color = SoftGold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "منصة الإشراف الهندسي والمزامنة الحية",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = WarmAmber,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            AnimatedVisibility(
                visible = step2,
                enter = fadeIn(tween(550)) + slideInVertically(tween(550)) { it / 4 }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalligraphicBrandSeal(
                        title = officeName,
                        subtitle = "إشراف واستشارات هندسية متكاملة",
                        badgeTag = "الاستشاري الهندسي",
                        darkMode = true
                    )
                    CalligraphicBrandSeal(
                        title = clientName,
                        subtitle = "مشروعات التنمية والبنية التحتية",
                        badgeTag = "الجهة المالكة",
                        darkMode = true
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            AnimatedVisibility(
                visible = step3,
                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 4 }
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ChampagneGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LuxuryLetterAEmblem(size = 28.dp)
                        Column {
                            Text(
                                text = engineerCredit,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = SoftGold
                            )
                            Text(
                                text = "تواصل: $phone",
                                fontFamily = CairoFontFamily,
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }
        }
    }
}
