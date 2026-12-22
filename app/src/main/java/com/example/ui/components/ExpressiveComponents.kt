package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Android 16/17 Material 3 Expressive connected card group shape.
 * Outer edges are generously rounded (26.dp); inner adjacent seams tighten to 6.dp.
 */
fun expressiveGroupShape(
    index: Int,
    count: Int,
    outerRadius: Dp = 26.dp,
    innerRadius: Dp = 6.dp,
): Shape {
    if (count <= 1) return RoundedCornerShape(outerRadius)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerRadius,
            topEnd = outerRadius,
            bottomStart = innerRadius,
            bottomEnd = innerRadius,
        )
        count - 1 -> RoundedCornerShape(
            topStart = innerRadius,
            topEnd = innerRadius,
            bottomStart = outerRadius,
            bottomEnd = outerRadius,
        )
        else -> RoundedCornerShape(innerRadius)
    }
}

private fun buildUnitPolygon(steps: Int, radiusAt: (Float) -> Float): FloatArray {
    val coords = FloatArray(steps * 2)
    val twoPi = 2f * PI.toFloat()
    for (i in 0 until steps) {
        val angle = (i.toFloat() / steps) * twoPi
        val r = radiusAt(angle)
        coords[i * 2] = r * cos(angle)
        coords[i * 2 + 1] = r * sin(angle)
    }
    return coords
}

private fun buildCachedPath(
    size: Size,
    coords: FloatArray,
    rxScale: Float = 1f,
    ryScale: Float = 1f,
): Path {
    val path = Path()
    val cx = size.width / 2f
    val cy = size.height / 2f
    val rx = (size.width / 2f) * rxScale
    val ry = (size.height / 2f) * ryScale
    val n = coords.size / 2
    for (i in 0 until n) {
        val x = cx + rx * coords[i * 2]
        val y = cy + ry * coords[i * 2 + 1]
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/**
 * 1) Organic scalloped "cookie" shape (8 or 10 soft lobes) — precomputed unit vertices.
 */
class ScallopedCookieShape(
    private val lobes: Int = 8,
    private val amplitude: Float = 0.085f,
) : Shape {
    private val unitCoords = buildUnitPolygon(steps = 64) { angle ->
        (1f - amplitude) * (1f + amplitude * cos(angle * lobes))
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return Outline.Generic(buildCachedPath(size, unitCoords))
    }
}

/**
 * 2) Material 3 Expressive 4-petal soft clover shape — precomputed unit vertices.
 */
class RoundedCloverShape(
    private val amplitude: Float = 0.14f,
) : Shape {
    private val unitCoords = buildUnitPolygon(steps = 56) { angle ->
        (1f - amplitude) * (1f + amplitude * cos((angle - PI.toFloat() / 4f) * 4f))
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return Outline.Generic(buildCachedPath(size, unitCoords))
    }
}

/**
 * 3) Soft superellipse rounded diamond — precomputed unit vertices.
 */
class SoftDiamondShape(
    private val cornerExponent: Float = 2.6f,
) : Shape {
    private val unitCoords: FloatArray = FloatArray(48 * 2).also { coords ->
        val steps = 48
        val rot = PI.toFloat() / 4f
        val cr = cos(rot)
        val sr = sin(rot)
        val twoPi = 2f * PI.toFloat()
        val exp = 2f / cornerExponent
        for (i in 0 until steps) {
            val t = (i.toFloat() / steps) * twoPi
            val ct = cos(t)
            val st = sin(t)
            val sx = sign(ct) * abs(ct).pow(exp)
            val sy = sign(st) * abs(st).pow(exp)
            coords[i * 2] = 0.94f * (sx * cr - sy * sr)
            coords[i * 2 + 1] = 0.94f * (sx * sr + sy * cr)
        }
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return Outline.Generic(buildCachedPath(size, unitCoords))
    }
}

/**
 * 4) Soft rounded hexagon — precomputed unit vertices.
 */
class RoundedHexagonShape(
    private val smoothing: Float = 0.055f,
) : Shape {
    private val unitCoords = buildUnitPolygon(steps = 48) { angle ->
        (1f - smoothing) * (1f + smoothing * cos(angle * 6f - PI.toFloat() / 2f))
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return Outline.Generic(buildCachedPath(size, unitCoords))
    }
}

/**
 * 5) Organic asymmetric pebble shape — precomputed unit vertices.
 */
class PebbleShape : Shape {
    private val unitCoords = buildUnitPolygon(steps = 48) { angle ->
        0.90f * (1f + 0.09f * cos(2f * angle + 0.5f) + 0.06f * sin(3f * angle - 0.4f))
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return Outline.Generic(buildCachedPath(size, unitCoords))
    }
}

/**
 * Internal helper that triggers a visible spring shape-morph pulse on every tap
 * AND while pressed, so even quick taps visibly squish Pill -> Squircle -> Pill.
 */
@Composable
private fun rememberMorphTrigger(): Pair<Boolean, () -> Unit> {
    val scope = rememberCoroutineScope()
    var pulsing by remember { mutableStateOf(false) }
    var pulseJob by remember { mutableStateOf<Job?>(null) }
    val trigger: () -> Unit = {
        pulseJob?.cancel()
        pulsing = true
        pulseJob = scope.launch {
            delay(230L)
            pulsing = false
        }
    }
    return pulsing to trigger
}

/**
 * Living Material 3 Expressive button that visibly morphs its corner shape (pill <-> squircle)
 * on both press and quick tap, with lively spring bounce.
 */
@Composable
fun ExpressiveMorphButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    restCornerRadius: Dp = 28.dp,
    pressedCornerRadius: Dp = 10.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val (isPulsing, triggerPulse) = rememberMorphTrigger()
    val activeMorph = isPressed || isPulsing

    val cornerRadius by animateDpAsState(
        targetValue = if (activeMorph) pressedCornerRadius else restCornerRadius,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.56f),
        label = "morph_btn_corner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else if (isPulsing) 0.97f else 1f,
        animationSpec = spring(stiffness = 420f, dampingRatio = 0.55f),
        label = "morph_btn_scale",
    )
    Button(
        onClick = {
            triggerPulse()
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(cornerRadius),
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        content = content,
    )
}

/**
 * Living Material 3 Expressive tonal button that visibly morphs its shape on press & tap.
 */
@Composable
fun ExpressiveMorphTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    restCornerRadius: Dp = 28.dp,
    pressedCornerRadius: Dp = 10.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val (isPulsing, triggerPulse) = rememberMorphTrigger()
    val activeMorph = isPressed || isPulsing

    val cornerRadius by animateDpAsState(
        targetValue = if (activeMorph) pressedCornerRadius else restCornerRadius,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.56f),
        label = "morph_tonal_corner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else if (isPulsing) 0.97f else 1f,
        animationSpec = spring(stiffness = 420f, dampingRatio = 0.55f),
        label = "morph_tonal_scale",
    )
    FilledTonalButton(
        onClick = {
            triggerPulse()
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(cornerRadius),
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        content = content,
    )
}

/**
 * Tactile circular icon button that visibly morphs into a soft squircle on press & tap.
 */
@Composable
fun ExpressiveMorphIconButton(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    restCornerRadius: Dp = 24.dp,
    pressedCornerRadius: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val (isPulsing, triggerPulse) = rememberMorphTrigger()
    val activeMorph = isPressed || isPulsing

    val cornerRadius by animateDpAsState(
        targetValue = if (activeMorph) pressedCornerRadius else restCornerRadius,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.54f),
        label = "morph_icon_corner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else if (isPulsing) 0.94f else 1f,
        animationSpec = spring(stiffness = 440f, dampingRatio = 0.52f),
        label = "morph_icon_scale",
    )
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        onClick = {
            triggerPulse()
            onClick()
        },
        enabled = enabled,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Living morphing filter chip: pill when unselected, softer rounded squircle when selected or tapped.
 */
@Composable
fun ExpressiveMorphChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val (isPulsing, triggerPulse) = rememberMorphTrigger()
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isPressed || isPulsing -> 9.dp
            selected -> 12.dp
            else -> 24.dp
        },
        animationSpec = spring(stiffness = 400f, dampingRatio = 0.6f),
        label = "morph_chip_corner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(stiffness = 450f, dampingRatio = 0.6f),
        label = "morph_chip_scale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = spring(stiffness = 380f),
        label = "morph_chip_bg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = 380f),
        label = "morph_chip_fg",
    )
    Surface(
        onClick = {
            triggerPulse()
            onClick()
        },
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        contentColor = fgColor,
        interactionSource = interactionSource,
        modifier = modifier
            .height(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            leadingIcon?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Pure Material 3 Expressive hero artwork for onboarding (uses clover, cookie, circle).
 */
@Composable
fun ExpressiveBrandHeroArt(
    title: String,
    badgeText: String,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "hero_float")
    val rotateSlow by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(26000, easing = { it }), RepeatMode.Restart),
        label = "cookie_spin",
    )
    val floatOffset by infinite.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pill_float",
    )

    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        ),
                    ),
                ),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 24.dp, y = (-26).dp)
                    .size(164.dp)
                    .graphicsLayer { rotationZ = rotateSlow }
                    .clip(RoundedCloverShape(amplitude = 0.13f))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = (-32).dp)
                    .graphicsLayer { translationY = floatOffset * density }
                    .size(74.dp)
                    .clip(SoftDiamondShape())
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CleaningServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(x = 34.dp, y = 24.dp)
                    .graphicsLayer { translationY = -floatOffset * 0.6f * density }
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(22.dp)
                    .size(26.dp),
            )
        }
    }
}

/**
 * Clean Android 16/17 pill progress bar without stop-indicator dots or gap artifacts.
 */
@Composable
fun ExpressivePillBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    fillColor: Color = MaterialTheme.colorScheme.primary,
    fillBrush: Brush? = null,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(stiffness = 220f, dampingRatio = 0.85f),
        label = "expressive_pill_bar",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor),
    ) {
        if (animated > 0.005f) {
            val fillModifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated.coerceAtLeast(0.03f))
                .clip(CircleShape)
            if (fillBrush != null) {
                Box(modifier = fillModifier.background(fillBrush))
            } else {
                Box(modifier = fillModifier.background(fillColor))
            }
        }
    }
}

/**
 * Material 3 Expressive switch with crisp check/close thumb icon.
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedIconColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

/**
 * Connected segmented pill selector inspired by Android 16/17 Material 3 Expressive button groups.
 */
@Composable
fun <T> ExpressiveSegmentedPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, (value, label) ->
            val isSelected = value == selected
            val containerColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                animationSpec = spring(stiffness = 380f),
                label = "seg_bg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = spring(stiffness = 380f),
                label = "seg_fg",
            )
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val (isPulsing, triggerPulse) = rememberMorphTrigger()
            val animatedRadius by animateDpAsState(
                targetValue = when {
                    isPressed || isPulsing -> 9.dp
                    isSelected -> 24.dp
                    else -> 10.dp
                },
                animationSpec = spring(stiffness = 400f, dampingRatio = 0.62f),
                label = "seg_rad",
            )
            val scale by animateFloatAsState(
                targetValue = if (isPressed) 0.95f else 1f,
                animationSpec = spring(stiffness = 460f, dampingRatio = 0.62f),
                label = "seg_scale",
            )
            val shape = if (isSelected || isPressed || isPulsing) {
                RoundedCornerShape(animatedRadius)
            } else {
                expressiveGroupShape(index, options.size, outerRadius = 24.dp, innerRadius = 8.dp)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(shape)
                    .background(containerColor)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        onClick = {
                            triggerPulse()
                            onSelect(value)
                        },
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Borderless tonal pill search bar matching Android 16/17 Pixel Search aesthetic.
 */
@Composable
fun ExpressiveSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "expressive_search",
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val textFieldState = rememberTextFieldState(initialText = query)
    val latestOnQueryChange by rememberUpdatedState(onQueryChange)
    LaunchedEffect(query) {
        if (textFieldState.text.toString() != query) {
            textFieldState.setTextAndPlaceCursorAtEnd(query)
        }
    }
    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { latestOnQueryChange(it) }
    }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (textFieldState.text.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    state = textFieldState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag),
                )
            }
            if (textFieldState.text.isNotEmpty()) {
                IconButton(onClick = {
                    textFieldState.setTextAndPlaceCursorAtEnd("")
                    latestOnQueryChange("")
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            trailingAction?.invoke()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    val sliderState = remember(valueRange) {
        SliderState(
            value.coerceIn(valueRange.start, valueRange.endInclusive),
            0,
            valueRange,
        )
    }
    LaunchedEffect(value, valueRange) {
        val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
        if (abs(sliderState.value - clamped) > 0.01f) {
            sliderState.value = clamped
        }
    }
    Slider(
        state = sliderState,
        onValueChange = { next ->
            sliderState.value = next
            onValueChange(next)
        },
        modifier = modifier,
    )
}

@Composable
fun ExpressiveSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp),
    )
}

private const val MORPH_SAMPLE_COUNT = 72

private val MORPH_SHAPE_RADII: Array<FloatArray> by lazy {
    val twoPi = 2f * PI.toFloat()
    fun sample(fn: (Float) -> Float): FloatArray = FloatArray(MORPH_SAMPLE_COUNT) { i ->
        fn((i.toFloat() / MORPH_SAMPLE_COUNT) * twoPi)
    }
    val rot = PI.toFloat() / 4f
    val cr = cos(rot)
    val sr = sin(rot)
    arrayOf(
        // 0: 7-lobe scalloped cookie
        sample { a -> 0.84f * (1f + 0.14f * cos(7f * a)) },
        // 1: 4-petal soft clover
        sample { a -> 0.78f * (1f + 0.22f * cos(4f * (a - PI.toFloat() / 4f))) },
        // 2: Soft superellipse diamond
        sample { a ->
            val sx = sign(cos(a)) * abs(cos(a)).pow(0.75f)
            val sy = sign(sin(a)) * abs(sin(a)).pow(0.75f)
            val rx = sx * cr - sy * sr
            val ry = sx * sr + sy * cr
            0.86f * kotlin.math.hypot(rx, ry).coerceAtLeast(0.45f) * (1f - 0.12f * abs(cos(2f * a)))
        },
        // 3: 5-petal blossom
        sample { a -> 0.81f * (1f + 0.18f * cos(5f * a)) },
        // 4: Rounded hexagon
        sample { a -> 0.86f * (1f + 0.08f * cos(6f * a)) },
        // 5: Asymmetric organic pebble
        sample { a -> 0.84f * (1f + 0.09f * cos(2f * a + 0.4f) + 0.05f * sin(3f * a)) },
    )
}

/**
 * Android 16/17 Material 3 Expressive shape-morphing loading indicator (Google Play style).
 */
@Composable
fun ExpressiveShapeLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    progress: Float? = null,
) {
    val shapes = MORPH_SHAPE_RADII
    val shapeCount = shapes.size

    val morphPhase: Float
    val rotationDeg: Float
    if (progress != null) {
        val animated by animateFloatAsState(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = spring(stiffness = 260f, dampingRatio = 0.85f),
            label = "m3_shape_loading_progress",
        )
        morphPhase = animated * (shapeCount - 1)
        rotationDeg = animated * 360f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "m3_shape_morph")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = shapeCount.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "morph_phase",
        )
        val rot by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "morph_rot",
        )
        morphPhase = phase
        rotationDeg = rot
    }

    val idx0 = kotlin.math.floor(morphPhase).toInt().mod(shapeCount)
    val idx1 = (idx0 + 1) % shapeCount
    val rawT = morphPhase - kotlin.math.floor(morphPhase)
    // Dwell briefly on each shape then smoothly morph into the next
    val clampedT = ((rawT - 0.14f) / 0.72f).coerceIn(0f, 1f)
    val smoothT = clampedT * clampedT * (3f - 2f * clampedT)

    val path = remember { Path() }
    val twoPi = 2f * PI.toFloat()

    Canvas(modifier = modifier.rotate(rotationDeg)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = minOf(size.width, size.height) / 2f
        val s0 = shapes[idx0]
        val s1 = shapes[idx1]

        path.reset()
        for (i in 0 until MORPH_SAMPLE_COUNT) {
            val rNorm = s0[i] + (s1[i] - s0[i]) * smoothT
            val angle = (i.toFloat() / MORPH_SAMPLE_COUNT) * twoPi
            val x = cx + maxR * rNorm * cos(angle)
            val y = cy + maxR * rNorm * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path = path, color = color)
    }
}

/**
 * Android 16/17 Material 3 Expressive contained shape-morphing loading indicator.
 */
@Composable
fun ExpressiveContainedLoadingIndicator(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    indicatorColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    progress: Float? = null,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            ExpressiveShapeLoadingIndicator(
                color = indicatorColor,
                progress = progress,
                modifier = Modifier.fillMaxSize(0.66f),
            )
        }
    }
}

/**
 * Full-screen Material 3 Expressive lock overlay shown while app cache cleaning runs.
 * Clearly notifies the user that the device cannot be used until cleaning completes or is cancelled,
 * consumes background taps & Back presses, and exposes an immediate Cancel button.
 */
@Composable
fun CacheCleaningBlockingOverlay(
    isRussian: Boolean,
    badgeText: String,
    subtitleText: String,
    progress: Float?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: (() -> Unit)? = null,
) {
    BackHandler(enabled = true) {
        // Intentionally locked during active cache cleaning; user must wait or tap Cancel.
    }

    val noopInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(99f)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.84f))
            .clickable(
                interactionSource = noopInteraction,
                indication = null,
                onClick = {},
            )
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ExpressiveContainedLoadingIndicator(
                    modifier = Modifier.size(64.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    progress = null,
                )

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = badgeText.ifBlank {
                            if (isRussian) "ОЧИСТКА КЭША" else "CACHE CLEANING"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                Text(
                    text = if (isRussian) {
                        "Идёт очистка кэша приложений"
                    } else {
                        "Cleaning App Caches"
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = if (isRussian) {
                        "Вы не можете пользоваться устройством, пока не закончится процесс очистки, либо нажмите «Отменить»."
                    } else {
                        "You cannot use your device until cache cleaning completes, or tap Cancel."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = subtitleText.ifBlank {
                                if (isRussian) "Подготовка модулей очистки…" else "Preparing cache cleaner…"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ExpressivePillBar(
                            progress = progress?.coerceIn(0.06f, 1f) ?: 0.35f,
                            height = 8.dp,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            fillColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onSkip != null) {
                        ExpressiveMorphTonalButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("cache_lock_skip_button"),
                        ) {
                            Text(
                                text = if (isRussian) "Пропустить" else "Skip",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                    ExpressiveMorphButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier
                            .weight(if (onSkip != null) 1.25f else 1f)
                            .height(52.dp)
                            .testTag("cache_lock_cancel_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isRussian) "Отменить" else "Cancel",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}


