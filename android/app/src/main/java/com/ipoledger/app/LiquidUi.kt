package com.ipoledger.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
fun glassBrush(): Brush = Brush.linearGradient(listOf(
    MaterialTheme.colorScheme.surface.copy(alpha = .96f),
    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .85f),
    MaterialTheme.colorScheme.surface.copy(alpha = .94f)))

/** A layered highlight and soft shadow give depth without blurring financial text. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Surface(modifier, shape = shape, color = Color.Transparent, shadowElevation = 7.dp,
        border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .65f), MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))))) {
        Column(Modifier.background(glassBrush()), content = content)
    }
}

@Composable
fun LiquidButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .975f else 1f, spring(dampingRatio = .72f), label = "button press")
    val shape = RoundedCornerShape(18.dp)
    val top = MaterialTheme.colorScheme.primary
    Button(onClick, modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .background(Brush.verticalGradient(listOf(top.copy(alpha = .82f), top)), shape),
        enabled = enabled, shape = shape, interactionSource = interaction,
        border = BorderStroke(1.dp, Color.White.copy(alpha = .22f)),
        elevation = ButtonDefaults.buttonElevation(5.dp, pressedElevation = 1.dp, disabledElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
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
