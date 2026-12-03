package com.ipoledger.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.ceil

enum class SegmentPattern { AuroraGradient, Dotted, DiagonalHatch, VerticalTint }

data class AllocationSegment(
    val key: String,
    val label: String,
    val amount: BigDecimal,
    val pattern: SegmentPattern
)

enum class StatusTone { Mint, Amber, Rose, Aurora, Neutral }

fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Iridescent periwinkle-pink-violet aurora mesh with a soft diagonal diamond halftone overlay
 * dissolving smoothly into the page background.
 */
@Composable
fun AuroraDotMeshBackground(modifier: Modifier = Modifier) {
    val canvasColor = MaterialTheme.colorScheme.background
    val light = canvasColor.luminance() > 0.5f
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val meshBottom = h * 0.72f
        drawRect(canvasColor)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    AuroraBlue.copy(alpha = if (light) 0.85f else 0.50f),
                    AuroraViolet.copy(alpha = if (light) 0.45f else 0.25f),
                    Color.Transparent
                ),
                center = Offset(w * 0.14f, h * 0.10f),
                radius = w * 0.85f
            ),
            size = Size(w, meshBottom)
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    AuroraPink.copy(alpha = if (light) 0.90f else 0.52f),
                    AuroraViolet.copy(alpha = if (light) 0.55f else 0.30f),
                    Color.Transparent
                ),
                center = Offset(w * 0.86f, h * 0.18f),
                radius = w * 0.92f
            ),
            size = Size(w, meshBottom)
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    AuroraViolet.copy(alpha = if (light) 0.65f else 0.35f),
                    Color.Transparent
                ),
                center = Offset(w * 0.28f, h * 0.42f),
                radius = w * 0.72f
            ),
            size = Size(w, meshBottom)
        )

        // Halftone diamond dot grid in the upper aurora zone.
        val step = 18.dp.toPx()
        val dotRadius = 3.2.dp.toPx()
        val maxY = h * 0.58f
        var row = 0
        var y = step * 0.4f
        while (y < maxY) {
            val fade = (1f - (y / maxY)).coerceIn(0f, 1f)
            val xOffset = if (row % 2 == 0) 0f else step * 0.5f
            var x = -step + xOffset
            while (x < w + step) {
                drawCircle(
                    color = Color.White.copy(alpha = fade * fade * (if (light) 0.26f else 0.14f)),
                    radius = dotRadius * (0.55f + 0.45f * fade),
                    center = Offset(x, y)
                )
                x += step
            }
            y += step * 0.86f
            row++
        }

        // Smooth vertical dissolve into the solid lower background.
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.34f to Color.Transparent,
                    0.56f to canvasColor.copy(alpha = 0.85f),
                    0.68f to canvasColor,
                    1.0f to canvasColor
                )
            )
        )
    }
}

/** Soft pink-violet-blue aura glowing from the top-right corner of the hero card. */
@Composable
fun AuroraCornerGlow(modifier: Modifier = Modifier) {
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    Canvas(modifier) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    AuroraPink.copy(alpha = if (light) 0.36f else 0.24f),
                    AuroraViolet.copy(alpha = if (light) 0.26f else 0.18f),
                    AuroraBlue.copy(alpha = if (light) 0.16f else 0.10f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.82f, size.height * 0.12f),
                radius = size.width * 0.62f
            ),
            radius = size.width * 0.62f,
            center = Offset(size.width * 0.82f, size.height * 0.12f)
        )
    }
}

/** Tactile segmented allocation bar with iridescent, dotted, and hatched blocks. */
@Composable
fun SegmentedAllocationBar(
    segments: List<AllocationSegment>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 80.dp
) {
    val positive = segments.filter { it.amount.signum() > 0 }
    val total = positive.fold(BigDecimal.ZERO) { sum, s -> sum + s.amount }
    val feedback = LocalHapticFeedback.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val dotTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
    val hatchTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)

    if (total.signum() <= 0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(18.dp))
                .background(surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "No active balances in this view",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        positive.forEach { segment ->
            val targetWeight = segment.amount
                .divide(total, 6, RoundingMode.HALF_UP)
                .toFloat()
                .coerceAtLeast(0.08f)
            val animatedWeight by animateFloatAsState(
                targetValue = targetWeight,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                label = "segment weight ${segment.key}"
            )
            val interaction = remember(segment.key) { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(animatedWeight)
                    .fillMaxHeight()
                    .pressScale(interaction, pressedScale = 0.96f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(interactionSource = interaction, indication = null) {
                        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(segment.key)
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val corner = CornerRadius(16.dp.toPx())
                    when (segment.pattern) {
                        SegmentPattern.AuroraGradient -> {
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(AuroraPink, AuroraViolet, AuroraBlue),
                                    start = Offset(0f, size.height * 0.2f),
                                    end = Offset(size.width, size.height * 0.9f)
                                ),
                                cornerRadius = corner
                            )
                        }
                        SegmentPattern.Dotted -> {
                            drawRoundRect(color = surfaceVariant, cornerRadius = corner)
                            val path = Path().apply {
                                addRoundRect(
                                    androidx.compose.ui.geometry.RoundRect(
                                        0f, 0f, size.width, size.height, corner
                                    )
                                )
                            }
                            clipPath(path) {
                                val step = 9.dp.toPx()
                                val radius = 1.6.dp.toPx()
                                var row = 0
                                var y = step * 0.5f
                                while (y < size.height + step) {
                                    var x = if (row % 2 == 0) step * 0.4f else step * 0.9f
                                    while (x < size.width + step) {
                                        drawCircle(dotTint, radius, Offset(x, y))
                                        x += step
                                    }
                                    y += step * 0.85f
                                    row++
                                }
                            }
                        }
                        SegmentPattern.DiagonalHatch -> {
                            drawRoundRect(color = surfaceVariant, cornerRadius = corner)
                            val path = Path().apply {
                                addRoundRect(
                                    androidx.compose.ui.geometry.RoundRect(
                                        0f, 0f, size.width, size.height, corner
                                    )
                                )
                            }
                            clipPath(path) {
                                val gap = 6.dp.toPx()
                                val stroke = 1.6.dp.toPx()
                                val count = ceil((size.width + size.height) / gap).toInt()
                                for (i in -count..count) {
                                    val x = i * gap
                                    drawLine(
                                        color = hatchTint,
                                        start = Offset(x, 0f),
                                        end = Offset(x + size.height, size.height),
                                        strokeWidth = stroke
                                    )
                                }
                            }
                        }
                        SegmentPattern.VerticalTint -> {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    listOf(AuroraBlue.copy(alpha = 0.38f), AuroraViolet.copy(alpha = 0.28f))
                                ),
                                cornerRadius = corner
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Layered reflection and a soft shadow without blurring the text or controls. */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = MaterialTheme.colorScheme.surface,
    elevation: Dp = 6.dp
): Modifier {
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    return this
        .shadow(elevation, shape, clip = false,
            ambientColor = Color.Black.copy(alpha = 0.10f),
            spotColor = Color.Black.copy(alpha = 0.15f))
        .background(Brush.linearGradient(listOf(
            if (light) Color.White.copy(alpha = 0.94f) else Color(0xFF34343F),
            tint.copy(alpha = 0.96f),
            if (light) Color(0xFFE9E9F0).copy(alpha = 0.90f) else tint
        )), shape)
        .border(1.dp, Brush.linearGradient(listOf(
            Color.White.copy(alpha = if (light) 0.95f else 0.28f),
            Color.White.copy(alpha = 0.10f),
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )), shape)
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(radius)
    Surface(
        modifier = modifier.liquidGlass(shape),
        shape = shape,
        color = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(content = content)
    }
}

@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    textStyle: TextStyle = LocalTextStyle.current
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor by animateColorAsState(
        targetValue = if (focused) AuroraViolet else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(180),
        label = "field border"
    )
    val fillColor by animateColorAsState(
        targetValue = if (focused) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(180),
        label = "field fill"
    )
    val shape = RoundedCornerShape(22.dp)
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .liquidGlass(shape, fillColor, if (focused) 5.dp else 2.dp)
            .then(if (focused) Modifier.border(1.5.dp, borderColor, shape) else Modifier),
        enabled = enabled,
        readOnly = readOnly,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        interactionSource = interaction,
        textStyle = textStyle,
        shape = shape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

@Composable
fun glassBrush(): Brush = Brush.linearGradient(
    listOf(
        MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    )
)

@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(28.dp)
    val pressed by interaction.collectIsPressedAsState()
    val primary = MaterialTheme.colorScheme.primary
    Button(
        onClick = onClick,
        modifier = modifier
            .pressScale(interaction)
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f }
            .shadow(if (pressed || !enabled) 1.dp else 7.dp, shape,
                ambientColor = Color.Black.copy(alpha = 0.12f),
                spotColor = Color.Black.copy(alpha = 0.20f))
            .background(Brush.verticalGradient(listOf(
                primary.copy(alpha = 0.80f), primary, primary
            )), shape)
            .border(1.dp, Brush.verticalGradient(listOf(
                Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.04f)
            )), shape),
        enabled = enabled,
        shape = shape,
        interactionSource = interaction,
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 15.dp),
        content = content
    )
}

@Composable
fun QuickActionCircle(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val feedback = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .pressScale(interaction, 0.94f)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null
            ) {
                feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.size(52.dp).liquidGlass(CircleShape, MaterialTheme.colorScheme.surfaceVariant, 3.dp),
            shape = CircleShape,
            color = Color.Transparent
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(20.dp),
                    tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusPill(text: String, tone: StatusTone = StatusTone.Neutral, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val (bg, fg) = when (tone) {
        StatusTone.Mint -> (if (dark) Color(0xFF172B23) else MintSoft) to (if (dark) Color(0xFF3FD095) else MintPositive)
        StatusTone.Amber -> (if (dark) Color(0xFF2D2315) else AmberSoft) to (if (dark) Color(0xFFF5B65B) else AmberWarn)
        StatusTone.Rose -> (if (dark) Color(0xFF341920) else RoseSoft) to (if (dark) Color(0xFFFF7B8C) else RoseNegative)
        StatusTone.Aurora -> (if (dark) Color(0xFF2B223C) else AuroraBlush) to (if (dark) Color(0xFFE7B6FF) else Color(0xFF7B3FC8))
        StatusTone.Neutral -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(modifier = modifier, shape = RoundedCornerShape(999.dp), color = bg) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MaskedAmount(
    formatted: String,
    hidden: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = hidden,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(180))) togetherWith fadeOut(tween(140))
        },
        label = "masked amount",
        modifier = modifier
    ) { isHidden ->
        Text(
            text = if (isHidden) "₹ •••••••" else formatted,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun entryPlaceholder(key: String, number: Boolean): String = when (key) {
    "amount", "actual_debit", "price", "bid", "block_amount", "purchase_charges", "charges" -> "0.00"
    "name" -> "Enter their full name"
    "company" -> "Enter the company name"
    "symbol" -> "Exchange symbol"
    "reference" -> "UTR, bank or document reference"
    "phone" -> "Phone number"
    "notes" -> "Add useful context"
    "official_url" -> "https://"
    "registrar" -> "Registrar name"
    "quantity", "lots", "lot_size" -> "Number of shares or lots"
    "agreement_reference", "loss_reference" -> "Signed agreement reference"
    "reason" -> "Explain what needs correcting"
    else -> if (key.endsWith("date") || key == "date") "YYYY-MM-DD" else if (number) "0" else "Enter a value"
}
