package com.example.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import com.example.data.model.EditorThemeId
import kotlinx.coroutines.launch

val LocalSyntaxPalette = staticCompositionLocalOf {
    IdeThemes.get(EditorThemeId.SPCK_DARK).syntax
}

/**
 * Zero-shader, zero-animation press highlight replacing Android 12+ AGSL GPU sparkle ripples.
 * Draws a flat solid highlight only while physically pressed — eliminates GPU shader stalls on tap.
 */
private object FlatPressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        FlatPressIndicationNode(interactionSource)

    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

private class FlatPressIndicationNode(
    private val interactionSource: InteractionSource
) : Modifier.Node(), DrawModifierNode {
    private var isPressed = false

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                val nextPressed = when (interaction) {
                    is PressInteraction.Press -> true
                    is PressInteraction.Release, is PressInteraction.Cancel -> false
                    else -> isPressed
                }
                if (nextPressed != isPressed) {
                    isPressed = nextPressed
                    invalidateDraw()
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (isPressed) {
            drawRect(color = Color(0x20FFFFFF), size = size)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpckStudioTheme(
    themeId: EditorThemeId = EditorThemeId.SPCK_DARK,
    content: @Composable () -> Unit
) {
    val bundle = androidx.compose.runtime.remember(themeId) { IdeThemes.get(themeId) }
    CompositionLocalProvider(
        LocalSyntaxPalette provides bundle.syntax,
        LocalRippleConfiguration provides null,
        LocalIndication provides FlatPressIndication
    ) {
        MaterialTheme(
            colorScheme = bundle.materialScheme,
            typography = SpckTypography,
            content = content
        )
    }
}
