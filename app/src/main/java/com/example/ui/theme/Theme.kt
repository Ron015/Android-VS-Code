package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.model.EditorThemeId

val LocalSyntaxPalette = staticCompositionLocalOf {
    IdeThemes.get(EditorThemeId.SPCK_DARK).syntax
}

@Composable
fun SpckStudioTheme(
    themeId: EditorThemeId = EditorThemeId.SPCK_DARK,
    content: @Composable () -> Unit
) {
    val bundle = IdeThemes.get(themeId)
    CompositionLocalProvider(LocalSyntaxPalette provides bundle.syntax) {
        MaterialTheme(
            colorScheme = bundle.materialScheme,
            typography = SpckTypography,
            content = content
        )
    }
}
