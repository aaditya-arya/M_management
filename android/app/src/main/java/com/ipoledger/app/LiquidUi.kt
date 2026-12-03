package com.ipoledger.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Raised frosted glass: opposing soft shadows, a silver body and a fine lit rim. */
@Composable
fun Modifier.frostedGlass(radius: Dp = 28.dp, focused: Boolean = false): Modifier {
    val light = MaterialTheme.colorScheme.background.luminance() > .5f
    val accent = MaterialTheme.colorScheme.primary
    return drawWithCache {
        val corner = CornerRadius(radius.toPx())
        val offset = 4.dp.toPx()
        val highlight = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (light) 0xD9FFFFFF.toInt() else 0x304F5A50
            maskFilter = android.graphics.BlurMaskFilter(8.dp.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        val shadow = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (light) 0x4280897C else 0x80000000.toInt()
            maskFilter = android.graphics.BlurMaskFilter(9.dp.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        val body = Brush.linearGradient(if (light) listOf(Color(0xFFF0F2EE), Color(0xFFDCE0D9), Color(0xFFE9ECE5))
            else listOf(Color(0xFF384239), Color(0xFF252F27), Color(0xFF303A32)))
        val rim = Brush.linearGradient(listOf(if (light) Color.White.copy(alpha = .95f) else Color.White.copy(alpha = .25f),
            if (focused) accent.copy(alpha = .55f) else if (light) Color(0xFFC1C8BC) else Color.Black.copy(alpha = .35f),
            Color.White.copy(alpha = if (light) .85f else .12f)))
        onDrawBehind {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(-offset, -offset, size.width-offset, size.height-offset, corner.x, corner.y, highlight)
                canvas.nativeCanvas.drawRoundRect(offset, offset, size.width+offset, size.height+offset, corner.x, corner.y, shadow)
            }
            drawRoundRect(body, cornerRadius = corner)
            drawRoundRect(rim, cornerRadius = corner, style = Stroke(1.dp.toPx()))
        }
    }
}

@Composable
fun GlassTextField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
                   label: @Composable (() -> Unit)? = null, placeholder: @Composable (() -> Unit)? = null,
                   leadingIcon: @Composable (() -> Unit)? = null, trailingIcon: @Composable (() -> Unit)? = null,
                   enabled: Boolean = true, readOnly: Boolean = false, singleLine: Boolean = false,
                   keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
                   visualTransformation: VisualTransformation = VisualTransformation.None,
                   textStyle: TextStyle = LocalTextStyle.current) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    TextField(value, onValueChange, modifier.frostedGlass(focused = focused), enabled = enabled,
        readOnly = readOnly, label = label, placeholder = placeholder, leadingIcon = leadingIcon,
        trailingIcon = trailingIcon, singleLine = singleLine, keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation, interactionSource = interaction, textStyle = textStyle,
        shape = RoundedCornerShape(28.dp), colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent))
}

@Composable
fun glassBrush(): Brush = Brush.linearGradient(listOf(
    MaterialTheme.colorScheme.surface.copy(alpha = .96f),
    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .85f),
    MaterialTheme.colorScheme.surface.copy(alpha = .94f)))

/** A layered highlight and soft shadow give depth without blurring financial text. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Surface(modifier.frostedGlass(24.dp), shape = shape, color = Color.Transparent) {
        Column(content = content)
    }
}

@Composable
fun LiquidButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .975f else 1f, spring(dampingRatio = .72f), label = "button press")
    val shape = RoundedCornerShape(28.dp)
    Button(onClick, modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else .5f }
        .frostedGlass(),
        enabled = enabled, shape = shape, interactionSource = interaction,
        elevation = ButtonDefaults.buttonElevation(0.dp, pressedElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = Color.Transparent, disabledContentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp), content = content)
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
