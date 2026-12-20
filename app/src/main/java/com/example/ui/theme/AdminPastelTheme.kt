package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized Pastel Admin Design System.
 *
 * Design principles:
 * - Soft pastel canvas & elevated card surfaces (mint, lavender, peach, blush rose, sky blue, soft sage)
 * - High-contrast slate/deep-ink typography on all pastel surfaces
 * - ZERO dark/black Admin headers/screens and ZERO plain pure-white cards/screens
 * - Responsive breakpoints via [BoxWithConstraints] + accessible >= 48dp touch targets
 * - Single-line pill labels (`maxLines = 1, softWrap = false`) to avoid vertical character wrapping
 */
object AdminPastelTokens {
    // Screen & surface canvases
    val CanvasWarm: Color = Color(0xFFF7F4FB)        // Soft lavender-champagne Admin canvas
    val CanvasMint: Color = Color(0xFFF1FBF7)        // Soft mint-cream workspace canvas
    val SurfaceElevated: Color = Color(0xFFFDF8FF)   // Elevated soft pastel-lilac surface (not pure white)
    val SurfaceSoftCard: Color = Color(0xFFF6F2FF)   // Default soft lavender-tinted card
    val SurfaceField: Color = Color(0xFFFBF9FE)      // Soft tinted input field container

    // Core pastel card triplets: (background, border, accent)
    val MintBg: Color = Color(0xFFE7F9F1)
    val MintBorder: Color = Color(0xFFA7E3CA)
    val MintAccent: Color = Color(0xFF047857)

    val LavenderBg: Color = Color(0xFFEDE9FE)
    val LavenderBorder: Color = Color(0xFFC4B5FD)
    val LavenderAccent: Color = Color(0xFF5B21B6)

    val PeachBg: Color = Color(0xFFFFF0E5)
    val PeachBorder: Color = Color(0xFFFECBA1)
    val PeachAccent: Color = Color(0xFFC2410C)

    val SkyBg: Color = Color(0xFFE0F2FE)
    val SkyBorder: Color = Color(0xFF93C5FD)
    val SkyAccent: Color = Color(0xFF0369A1)

    val RoseBg: Color = Color(0xFFFFEBF0)
    val RoseBorder: Color = Color(0xFFF9B8C9)
    val RoseAccent: Color = Color(0xFFBE185D)

    val SageBg: Color = Color(0xFFEBF7EA)
    val SageBorder: Color = Color(0xFFB5DFB2)
    val SageAccent: Color = Color(0xFF166534)

    val ButterBg: Color = Color(0xFFFEF7DC)
    val ButterBorder: Color = Color(0xFFF3D58D)
    val ButterAccent: Color = Color(0xFFB45309)

    // High-contrast ink tokens
    val InkPrimary: Color = Color(0xFF0F172A)
    val InkSecondary: Color = Color(0xFF334155)
    val InkMuted: Color = Color(0xFF475569)

    // Soft pastel gradients (for Admin headers — never dark/black)
    val HeaderPastelGradient: Brush = Brush.linearGradient(
        colors = listOf(Color(0xFFEDE9FE), Color(0xFFE0F2FE), Color(0xFFE7F9F1))
    )

    val PeachLavenderGradient: Brush = Brush.linearGradient(
        colors = listOf(Color(0xFFFFF0E5), Color(0xFFEDE9FE))
    )

    val MintSkyGradient: Brush = Brush.linearGradient(
        colors = listOf(Color(0xFFE7F9F1), Color(0xFFE0F2FE))
    )

    data class PastelTriplet(
        val background: Color,
        val border: Color,
        val accent: Color
    )

    val rotatingTriplets: List<PastelTriplet> = listOf(
        PastelTriplet(MintBg, MintBorder, MintAccent),
        PastelTriplet(LavenderBg, LavenderBorder, LavenderAccent),
        PastelTriplet(PeachBg, PeachBorder, PeachAccent),
        PastelTriplet(SkyBg, SkyBorder, SkyAccent),
        PastelTriplet(RoseBg, RoseBorder, RoseAccent),
        PastelTriplet(SageBg, SageBorder, SageAccent)
    )

    fun tripletFor(index: Int): PastelTriplet =
        rotatingTriplets[((index % rotatingTriplets.size) + rotatingTriplets.size) % rotatingTriplets.size]

    @Composable
    fun softCardColors(background: Color = SurfaceSoftCard) =
        CardDefaults.cardColors(
            containerColor = background,
            contentColor = InkPrimary
        )

    @Composable
    fun pastelTextFieldColors(
        focusedBorder: Color = LavenderAccent,
        unfocusedBorder: Color = LavenderBorder
    ): TextFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = InkPrimary,
        unfocusedTextColor = InkPrimary,
        focusedContainerColor = SurfaceField,
        unfocusedContainerColor = SurfaceField,
        disabledContainerColor = Color(0xFFF1EEF7),
        focusedBorderColor = focusedBorder,
        unfocusedBorderColor = unfocusedBorder,
        focusedLabelColor = focusedBorder,
        unfocusedLabelColor = InkSecondary,
        focusedPlaceholderColor = InkMuted,
        unfocusedPlaceholderColor = InkMuted
    )
}

@Composable
fun AdminPastelPillChip(
    label: String,
    selected: Boolean,
    accentColor: Color = AdminPastelTokens.LavenderAccent,
    inactiveBg: Color = AdminPastelTokens.SurfaceElevated,
    inactiveBorder: Color = AdminPastelTokens.LavenderBorder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accentColor else inactiveBg,
        border = BorderStroke(1.dp, if (selected) accentColor else inactiveBorder),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (selected) Color.White else AdminPastelTokens.InkPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AdminResponsivePane(
    modifier: Modifier = Modifier,
    compactPadding: Dp = 10.dp,
    expandedPadding: Dp = 18.dp,
    content: @Composable BoxWithConstraintsScope.(isWide: Boolean, horizontalPadding: PaddingValues) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(AdminPastelTokens.CanvasWarm)
    ) {
        val isWide = maxWidth >= 600.dp
        val padding = PaddingValues(horizontal = if (isWide) expandedPadding else compactPadding, vertical = 10.dp)
        content(isWide, padding)
    }
}
