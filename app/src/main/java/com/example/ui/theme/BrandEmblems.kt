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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.BrandConstants
import kotlinx.coroutines.delay

/**
 * Pure-vector architectural monogram featuring letter 'A' with surveying benchmark geometry.
 * Uses only one lightweight infinite glow transition when animated = true.
 */
@Composable
fun VectorLetterALogo(
    size: Dp = 88.dp,
    animated: Boolean = true,
    modifier: Modifier = Modifier
) {
    val brand = SiteProgressThemeTokens.colors
    val pulse = if (animated) {
        val infiniteTransition = rememberInfiniteTransition(label = "emblemGlow")
        val value by infiniteTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
        value
    } else {
        1f
    }

    val ringColors = if (brand.isHighContrast) {
        listOf(brand.deepSlate, brand.warmAmber, brand.deepSlate)
    } else {
        listOf(brand.gold, brand.warmAmber, brand.softGold)
    }
    val innerBg = if (brand.isHighContrast) {
        listOf(brand.pureWhite, brand.heroChipBg)
    } else {
        listOf(brand.midnightSlate, brand.deepSlate)
    }
    val strokeGrad = if (brand.isHighContrast) {
        listOf(brand.deepSlate, brand.warmAmber, brand.deepSlate)
    } else {
        listOf(brand.softGold, brand.gold, brand.warmAmber)
    }
    val centerCut = if (brand.isHighContrast) brand.pureWhite else brand.deepSlate
    val centerDot = if (brand.isHighContrast) brand.warmAmber else brand.softGold

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(colors = innerBg))
            .border(
                width = 2.dp,
                brush = Brush.linearGradient(colors = ringColors),
                shape = CircleShape
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(size * 0.14f)
        ) {
            val w = this.size.width
            val h = this.size.height

            drawCircle(
                color = ringColors.first().copy(alpha = 0.28f * pulse),
                radius = w * 0.48f,
                style = Stroke(width = 1.6f)
            )
            drawCircle(
                color = brand.warmAmber.copy(alpha = 0.20f),
                radius = w * 0.36f,
                style = Stroke(width = 1.2f)
            )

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
                brush = Brush.linearGradient(colors = strokeGrad),
                style = Stroke(width = w * 0.115f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val innerLeft = Offset(w * 0.28f, h * 0.88f)
            val innerRight = Offset(w * 0.72f, h * 0.88f)
            val innerApex = Offset(w * 0.50f, h * 0.30f)
            drawLine(
                color = centerCut,
                start = innerLeft,
                end = innerApex,
                strokeWidth = w * 0.03f
            )
            drawLine(
                color = ringColors.first().copy(alpha = 0.8f),
                start = innerApex,
                end = innerRight,
                strokeWidth = w * 0.025f
            )

            val crossY = h * 0.63f
            drawLine(
                brush = Brush.horizontalGradient(listOf(brand.warmAmber, centerDot, brand.warmAmber)),
                start = Offset(w * 0.25f, crossY),
                end = Offset(w * 0.75f, crossY),
                strokeWidth = w * 0.075f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = centerCut,
                radius = w * 0.065f,
                center = Offset(w * 0.50f, crossY)
            )
            drawCircle(
                color = centerDot,
                radius = w * 0.038f,
                center = Offset(w * 0.50f, crossY)
            )
        }
    }
}

@Composable
fun LuxuryLetterAEmblem(
    size: Dp = 88.dp,
    animated: Boolean = false,
    modifier: Modifier = Modifier
) {
    VectorLetterALogo(size = size, animated = animated, modifier = modifier)
}

/**
 * Calligraphic Brand Lockup Seal (for Splash, Auth, and Export headers).
 */
@Composable
fun CalligraphicBrandSeal(
    title: String,
    subtitle: String,
    badgeTag: String,
    modifier: Modifier = Modifier
) {
    val brand = SiteProgressThemeTokens.colors
    val scheme = MaterialTheme.colorScheme
    val borderBrush = Brush.horizontalGradient(
        listOf(
            brand.gold.copy(alpha = 0.5f),
            brand.warmAmber,
            brand.gold.copy(alpha = 0.5f)
        )
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = brand.heroContainer,
        border = BorderStroke(if (brand.isHighContrast) 2.dp else 1.2.dp, borderBrush),
        shadowElevation = if (brand.isHighContrast) 0.dp else 4.dp
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(1.5.dp)
                        .background(brand.gold)
                )
                Text(
                    text = "  $badgeTag  ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = brand.warmAmber
                )
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(1.5.dp)
                        .background(brand.gold)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                fontFamily = ArefRuqaaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = brand.onHeroContainer,
                textAlign = TextAlign.Center
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Crisp pure-vector splash screen (<= 1.8s) running session initialization in parallel.
 */
@Composable
fun LuxuryIntroSplash(
    appTitle: String = BrandConstants.APP_TITLE,
    officeName: String = BrandConstants.OFFICE_ENGLISH,
    clientName: String = BrandConstants.CLIENT_SUBTITLE,
    engineerCredit: String = BrandConstants.ENGINEER_ENGLISH,
    phone: String = BrandConstants.CONTACT_PHONE,
    initReady: Boolean = true,
    onFinished: () -> Unit
) {
    val brand = SiteProgressThemeTokens.colors
    val scheme = MaterialTheme.colorScheme
    var step1 by remember { mutableStateOf(true) }
    var step2 by remember { mutableStateOf(false) }
    var step3 by remember { mutableStateOf(false) }
    var minDurationElapsed by remember { mutableStateOf(false) }

    val emblemScale by animateFloatAsState(
        targetValue = if (step1) 1f else 0.78f,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "emblemScale"
    )

    LaunchedEffect(Unit) {
        delay(220)
        step2 = true
        delay(240)
        step3 = true
        delay(1080)
        minDurationElapsed = true
    }

    LaunchedEffect(minDurationElapsed, initReady) {
        if (minDurationElapsed && initReady) {
            onFinished()
        }
    }

    val bgBrush = if (brand.isDark) {
        Brush.verticalGradient(listOf(brand.deepSlate, brand.abyssSlate, brand.midnightSlate))
    } else {
        Brush.verticalGradient(listOf(scheme.background, scheme.surface, scheme.background))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .testTag("vector_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = size.height / 14f
            for (i in 1..12) {
                drawLine(
                    color = brand.gold.copy(alpha = if (brand.isHighContrast) 0.10f else 0.05f),
                    start = Offset(0f, step * i),
                    end = Offset(size.width, step * (i - 0.6f)),
                    strokeWidth = 1.4f
                )
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.scale(emblemScale)
            ) {
                VectorLetterALogo(size = 112.dp, animated = true)
            }

            Spacer(Modifier.height(16.dp))

            AnimatedVisibility(
                visible = step1,
                enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 4 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = appTitle,
                        fontFamily = ArefRuqaaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp,
                        color = brand.onHeroContainer,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = clientName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = brand.warmAmber,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            AnimatedVisibility(
                visible = step2,
                enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 4 }
            ) {
                CalligraphicBrandSeal(
                    title = officeName,
                    subtitle = clientName,
                    badgeTag = "الاستشاري والجهة المالكة"
                )
            }

            Spacer(Modifier.height(16.dp))

            AnimatedVisibility(
                visible = step3,
                enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 4 }
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = brand.heroChipBg,
                    border = BorderStroke(if (brand.isHighContrast) 1.5.dp else 1.dp, brand.gold.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = BrandConstants.CREATED_BY_LABEL,
                            style = MaterialTheme.typography.labelMedium,
                            color = brand.warmAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = engineerCredit,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = phone,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
