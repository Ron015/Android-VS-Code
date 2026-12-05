package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.data.model.CodeLanguage
import com.example.data.model.EditorThemeId

@Immutable
data class SyntaxPalette(
    val editorBg: Color,
    val gutterBg: Color,
    val gutterText: Color,
    val activeLineBg: Color,
    val textPrimary: Color,
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val tag: Color,
    val attribute: Color,
    val function: Color,
    val type: Color,
    val punctuation: Color,
    val accent: Color,
    val surfaceChrome: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val runGreen: Color,
    val diffAddBg: Color,
    val diffAddText: Color,
    val diffRemoveBg: Color,
    val diffRemoveText: Color
)

@Immutable
data class IdeThemeBundle(
    val id: EditorThemeId,
    val materialScheme: ColorScheme,
    val syntax: SyntaxPalette
)

object IdeThemes {

    private val cache: java.util.EnumMap<EditorThemeId, IdeThemeBundle> =
        java.util.EnumMap(EditorThemeId::class.java)

    fun get(id: EditorThemeId): IdeThemeBundle = cache.getOrPut(id) { buildBundle(id) }

    private fun buildBundle(id: EditorThemeId): IdeThemeBundle = when (id) {
        EditorThemeId.SPCK_DARK -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFF141824),
                gutterBg = Color(0xFF10141F),
                gutterText = Color(0xFF56637E),
                activeLineBg = Color(0xFF1D2335),
                textPrimary = Color(0xFFE6EDF7),
                keyword = Color(0xFFC084FC),
                string = Color(0xFF6EE7B7),
                number = Color(0xFFFBBF24),
                comment = Color(0xFF64748B),
                tag = Color(0xFFF472B6),
                attribute = Color(0xFF38BDF8),
                function = Color(0xFF60A5FA),
                type = Color(0xFF2DD4BF),
                punctuation = Color(0xFF94A3B8),
                accent = Color(0xFF38BDF8),
                surfaceChrome = Color(0xFF0E121B),
                surfaceElevated = Color(0xFF1B2234),
                borderSubtle = Color(0xFF27314A),
                runGreen = Color(0xFF10B981),
                diffAddBg = Color(0x2610B981),
                diffAddText = Color(0xFF6EE7B7),
                diffRemoveBg = Color(0x26EF4444),
                diffRemoveText = Color(0xFFFCA5A5)
            ),
            materialScheme = darkColorScheme(
                primary = Color(0xFF38BDF8),
                onPrimary = Color(0xFF062033),
                primaryContainer = Color(0xFF123754),
                onPrimaryContainer = Color(0xFFBAE6FD),
                secondary = Color(0xFF818CF8),
                onSecondary = Color(0xFF14173D),
                secondaryContainer = Color(0xFF262D5A),
                onSecondaryContainer = Color(0xFFE0E7FF),
                tertiary = Color(0xFF10B981),
                onTertiary = Color(0xFF042F1E),
                background = Color(0xFF141824),
                onBackground = Color(0xFFE6EDF7),
                surface = Color(0xFF0E121B),
                onSurface = Color(0xFFE6EDF7),
                surfaceVariant = Color(0xFF1B2234),
                onSurfaceVariant = Color(0xFF94A3B8),
                outline = Color(0xFF2C3752),
                error = Color(0xFFF87171)
            )
        )

        EditorThemeId.DRACULA -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFF282A36),
                gutterBg = Color(0xFF21222C),
                gutterText = Color(0xFF6272A4),
                activeLineBg = Color(0xFF343746),
                textPrimary = Color(0xFFF8F8F2),
                keyword = Color(0xFFFF79C6),
                string = Color(0xFFF1FA8C),
                number = Color(0xFFBD93F9),
                comment = Color(0xFF6272A4),
                tag = Color(0xFFFF79C6),
                attribute = Color(0xFF50FA7B),
                function = Color(0xFF50FA7B),
                type = Color(0xFF8BE9FD),
                punctuation = Color(0xFFBFBFBF),
                accent = Color(0xFFBD93F9),
                surfaceChrome = Color(0xFF1E1F29),
                surfaceElevated = Color(0xFF313444),
                borderSubtle = Color(0xFF44475A),
                runGreen = Color(0xFF50FA7B),
                diffAddBg = Color(0x2850FA7B),
                diffAddText = Color(0xFF50FA7B),
                diffRemoveBg = Color(0x28FF5555),
                diffRemoveText = Color(0xFFFF6E6E)
            ),
            materialScheme = darkColorScheme(
                primary = Color(0xFFBD93F9),
                onPrimary = Color(0xFF1E1F29),
                primaryContainer = Color(0xFF44475A),
                onPrimaryContainer = Color(0xFFF8F8F2),
                secondary = Color(0xFFFF79C6),
                onSecondary = Color(0xFF282A36),
                tertiary = Color(0xFF50FA7B),
                background = Color(0xFF282A36),
                onBackground = Color(0xFFF8F8F2),
                surface = Color(0xFF1E1F29),
                onSurface = Color(0xFFF8F8F2),
                surfaceVariant = Color(0xFF313444),
                onSurfaceVariant = Color(0xFF9EA8CC),
                outline = Color(0xFF44475A),
                error = Color(0xFFFF5555)
            )
        )

        EditorThemeId.MONOKAI -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFF272822),
                gutterBg = Color(0xFF1E1F1A),
                gutterText = Color(0xFF75715E),
                activeLineBg = Color(0xFF34352D),
                textPrimary = Color(0xFFF8F8F2),
                keyword = Color(0xFFF92672),
                string = Color(0xFFE6DB74),
                number = Color(0xFFAE81FF),
                comment = Color(0xFF75715E),
                tag = Color(0xFFF92672),
                attribute = Color(0xFFA6E22E),
                function = Color(0xFFA6E22E),
                type = Color(0xFF66D9EF),
                punctuation = Color(0xFFCFCFC2),
                accent = Color(0xFFA6E22E),
                surfaceChrome = Color(0xFF1D1E19),
                surfaceElevated = Color(0xFF32332B),
                borderSubtle = Color(0xFF46473D),
                runGreen = Color(0xFFA6E22E),
                diffAddBg = Color(0x28A6E22E),
                diffAddText = Color(0xFFA6E22E),
                diffRemoveBg = Color(0x28F92672),
                diffRemoveText = Color(0xFFFF6699)
            ),
            materialScheme = darkColorScheme(
                primary = Color(0xFFA6E22E),
                onPrimary = Color(0xFF1D1E19),
                primaryContainer = Color(0xFF3E4527),
                onPrimaryContainer = Color(0xFFE9F8C2),
                secondary = Color(0xFF66D9EF),
                tertiary = Color(0xFFF92672),
                background = Color(0xFF272822),
                onBackground = Color(0xFFF8F8F2),
                surface = Color(0xFF1D1E19),
                onSurface = Color(0xFFF8F8F2),
                surfaceVariant = Color(0xFF32332B),
                onSurfaceVariant = Color(0xFFA6A394),
                outline = Color(0xFF49483E),
                error = Color(0xFFF92672)
            )
        )

        EditorThemeId.ONE_DARK -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFF282C34),
                gutterBg = Color(0xFF21252B),
                gutterText = Color(0xFF5C6370),
                activeLineBg = Color(0xFF2F343E),
                textPrimary = Color(0xFFABB2BF),
                keyword = Color(0xFFC678DD),
                string = Color(0xFF98C379),
                number = Color(0xFFD19A66),
                comment = Color(0xFF5C6370),
                tag = Color(0xFFE06C75),
                attribute = Color(0xFFD19A66),
                function = Color(0xFF61AFEF),
                type = Color(0xFFE5C07B),
                punctuation = Color(0xFF8B93A3),
                accent = Color(0xFF61AFEF),
                surfaceChrome = Color(0xFF1E2227),
                surfaceElevated = Color(0xFF2C313A),
                borderSubtle = Color(0xFF3B4048),
                runGreen = Color(0xFF98C379),
                diffAddBg = Color(0x2898C379),
                diffAddText = Color(0xFF98C379),
                diffRemoveBg = Color(0x28E06C75),
                diffRemoveText = Color(0xFFE06C75)
            ),
            materialScheme = darkColorScheme(
                primary = Color(0xFF61AFEF),
                onPrimary = Color(0xFF152230),
                primaryContainer = Color(0xFF2B3E52),
                onPrimaryContainer = Color(0xFFD0E8FF),
                secondary = Color(0xFFC678DD),
                tertiary = Color(0xFF98C379),
                background = Color(0xFF282C34),
                onBackground = Color(0xFFDFE4EE),
                surface = Color(0xFF1E2227),
                onSurface = Color(0xFFDFE4EE),
                surfaceVariant = Color(0xFF2C313A),
                onSurfaceVariant = Color(0xFF9DA5B4),
                outline = Color(0xFF3E4451),
                error = Color(0xFFE06C75)
            )
        )

        EditorThemeId.AYU_DARK -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFF0B0E14),
                gutterBg = Color(0xFF07090E),
                gutterText = Color(0xFF475266),
                activeLineBg = Color(0xFF131721),
                textPrimary = Color(0xFFBFBDB6),
                keyword = Color(0xFFFF8F40),
                string = Color(0xFFAAD94C),
                number = Color(0xFFD2A6FF),
                comment = Color(0xFF636A72),
                tag = Color(0xFF39BAE6),
                attribute = Color(0xFFFFB454),
                function = Color(0xFFFFB454),
                type = Color(0xFF59C2FF),
                punctuation = Color(0xFF8A9199),
                accent = Color(0xFFE6B450),
                surfaceChrome = Color(0xFF080A0F),
                surfaceElevated = Color(0xFF151A24),
                borderSubtle = Color(0xFF232B3A),
                runGreen = Color(0xFFAAD94C),
                diffAddBg = Color(0x26AAD94C),
                diffAddText = Color(0xFFAAD94C),
                diffRemoveBg = Color(0x26F07178),
                diffRemoveText = Color(0xFFF07178)
            ),
            materialScheme = darkColorScheme(
                primary = Color(0xFFE6B450),
                onPrimary = Color(0xFF1A1405),
                primaryContainer = Color(0xFF3B2F15),
                onPrimaryContainer = Color(0xFFFFE7B0),
                secondary = Color(0xFF39BAE6),
                tertiary = Color(0xFFAAD94C),
                background = Color(0xFF0B0E14),
                onBackground = Color(0xFFDFDDD6),
                surface = Color(0xFF080A0F),
                onSurface = Color(0xFFDFDDD6),
                surfaceVariant = Color(0xFF151A24),
                onSurfaceVariant = Color(0xFF8A9199),
                outline = Color(0xFF242C3D),
                error = Color(0xFFF07178)
            )
        )

        EditorThemeId.OLED_BLACK -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFF000000),
                gutterBg = Color(0xFF050507),
                gutterText = Color(0xFF52525B),
                activeLineBg = Color(0xFF11131A),
                textPrimary = Color(0xFFF4F4F5),
                keyword = Color(0xFFE879F9),
                string = Color(0xFF4ADE80),
                number = Color(0xFFFACC15),
                comment = Color(0xFF71717A),
                tag = Color(0xFFFB7185),
                attribute = Color(0xFF38BDF8),
                function = Color(0xFF60A5FA),
                type = Color(0xFF2DD4BF),
                punctuation = Color(0xFFA1A1AA),
                accent = Color(0xFF22D3EE),
                surfaceChrome = Color(0xFF050507),
                surfaceElevated = Color(0xFF121217),
                borderSubtle = Color(0xFF27272A),
                runGreen = Color(0xFF22C55E),
                diffAddBg = Color(0x2822C55E),
                diffAddText = Color(0xFF4ADE80),
                diffRemoveBg = Color(0x28EF4444),
                diffRemoveText = Color(0xFFFCA5A5)
            ),
            materialScheme = darkColorScheme(
                primary = Color(0xFF22D3EE),
                onPrimary = Color(0xFF001F24),
                primaryContainer = Color(0xFF0E3740),
                onPrimaryContainer = Color(0xFFCFFAFE),
                secondary = Color(0xFFE879F9),
                tertiary = Color(0xFF22C55E),
                background = Color(0xFF000000),
                onBackground = Color(0xFFF4F4F5),
                surface = Color(0xFF050507),
                onSurface = Color(0xFFF4F4F5),
                surfaceVariant = Color(0xFF121217),
                onSurfaceVariant = Color(0xFFA1A1AA),
                outline = Color(0xFF27272A),
                error = Color(0xFFFB7185)
            )
        )

        EditorThemeId.GITHUB_LIGHT -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFFFFFFFF),
                gutterBg = Color(0xFFF6F8FA),
                gutterText = Color(0xFF8C959F),
                activeLineBg = Color(0xFFF0F6FC),
                textPrimary = Color(0xFF24292F),
                keyword = Color(0xFFCF222E),
                string = Color(0xFF0A3069),
                number = Color(0xFF0550AE),
                comment = Color(0xFF6E7781),
                tag = Color(0xFF116329),
                attribute = Color(0xFF0550AE),
                function = Color(0xFF8250DF),
                type = Color(0xFF953800),
                punctuation = Color(0xFF57606A),
                accent = Color(0xFF0969DA),
                surfaceChrome = Color(0xFFF6F8FA),
                surfaceElevated = Color(0xFFEAEFF4),
                borderSubtle = Color(0xFFD0D7DE),
                runGreen = Color(0xFF1A7F37),
                diffAddBg = Color(0xFFE6FFEC),
                diffAddText = Color(0xFF116329),
                diffRemoveBg = Color(0xFFFFEBE9),
                diffRemoveText = Color(0xFFCF222E)
            ),
            materialScheme = lightColorScheme(
                primary = Color(0xFF0969DA),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFDDF4FF),
                onPrimaryContainer = Color(0xFF0550AE),
                secondary = Color(0xFF8250DF),
                tertiary = Color(0xFF1A7F37),
                background = Color(0xFFFFFFFF),
                onBackground = Color(0xFF24292F),
                surface = Color(0xFFF6F8FA),
                onSurface = Color(0xFF24292F),
                surfaceVariant = Color(0xFFEAEFF4),
                onSurfaceVariant = Color(0xFF57606A),
                outline = Color(0xFFD0D7DE),
                error = Color(0xFFCF222E)
            )
        )

        EditorThemeId.XCODE_LIGHT -> IdeThemeBundle(
            id = id,
            syntax = SyntaxPalette(
                editorBg = Color(0xFFFAFAFC),
                gutterBg = Color(0xFFF2F2F7),
                gutterText = Color(0xFF8E8E93),
                activeLineBg = Color(0xFFE8F2FF),
                textPrimary = Color(0xFF1C1C1E),
                keyword = Color(0xFF9B2393),
                string = Color(0xFFC41A16),
                number = Color(0xFF1C00CF),
                comment = Color(0xFF5D6C79),
                tag = Color(0xFF326D74),
                attribute = Color(0xFF643820),
                function = Color(0xFF326D74),
                type = Color(0xFF0B4F79),
                punctuation = Color(0xFF48484A),
                accent = Color(0xFF007AFF),
                surfaceChrome = Color(0xFFF2F2F7),
                surfaceElevated = Color(0xFFE5E5EA),
                borderSubtle = Color(0xFFD1D1D6),
                runGreen = Color(0xFF28A745),
                diffAddBg = Color(0xFFE4F9E9),
                diffAddText = Color(0xFF1E7E34),
                diffRemoveBg = Color(0xFFFDE8E8),
                diffRemoveText = Color(0xFFC41A16)
            ),
            materialScheme = lightColorScheme(
                primary = Color(0xFF007AFF),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFD8EBFF),
                onPrimaryContainer = Color(0xFF004A99),
                secondary = Color(0xFF9B2393),
                tertiary = Color(0xFF28A745),
                background = Color(0xFFFAFAFC),
                onBackground = Color(0xFF1C1C1E),
                surface = Color(0xFFF2F2F7),
                onSurface = Color(0xFF1C1C1E),
                surfaceVariant = Color(0xFFE5E5EA),
                onSurfaceVariant = Color(0xFF636366),
                outline = Color(0xFFD1D1D6),
                error = Color(0xFFFF3B30)
            )
        )
    }

    fun languageBadgeColor(lang: CodeLanguage): Color = when (lang) {
        CodeLanguage.HTML -> Color(0xFFF97316)
        CodeLanguage.CSS -> Color(0xFF38BDF8)
        CodeLanguage.SCSS -> Color(0xFFEC4899)
        CodeLanguage.JAVASCRIPT -> Color(0xFFFACC15)
        CodeLanguage.TYPESCRIPT -> Color(0xFF3B82F6)
        CodeLanguage.JSX, CodeLanguage.TSX -> Color(0xFF22D3EE)
        CodeLanguage.VUE -> Color(0xFF42B883)
        CodeLanguage.SVELTE -> Color(0xFFFF3E00)
        CodeLanguage.JSON -> Color(0xFFF59E0B)
        CodeLanguage.XML -> Color(0xFFFB923C)
        CodeLanguage.SVG -> Color(0xFFA855F7)
        CodeLanguage.MARKDOWN -> Color(0xFF94A3B8)
        CodeLanguage.YAML -> Color(0xFFCB171E)
        CodeLanguage.TOML -> Color(0xFF9C4121)
        CodeLanguage.INI -> Color(0xFF64748B)
        CodeLanguage.PYTHON -> Color(0xFF3B82F6)
        CodeLanguage.JAVA -> Color(0xFFEA580C)
        CodeLanguage.KOTLIN -> Color(0xFF8B5CF6)
        CodeLanguage.C -> Color(0xFF60A5FA)
        CodeLanguage.CPP -> Color(0xFF2563EB)
        CodeLanguage.CSHARP -> Color(0xFF22C55E)
        CodeLanguage.GO -> Color(0xFF06B6D4)
        CodeLanguage.RUST -> Color(0xFFEA580C)
        CodeLanguage.SWIFT -> Color(0xFFF97316)
        CodeLanguage.DART -> Color(0xFF0EA5E9)
        CodeLanguage.PHP -> Color(0xFF818CF8)
        CodeLanguage.RUBY -> Color(0xFFEF4444)
        CodeLanguage.SQL -> Color(0xFF14B8A6)
        CodeLanguage.GRAPHQL -> Color(0xFFE10098)
        CodeLanguage.SHELL -> Color(0xFF34D399)
        CodeLanguage.POWERSHELL -> Color(0xFF38BDF8)
        CodeLanguage.LUA -> Color(0xFF6366F1)
        CodeLanguage.R -> Color(0xFF60A5FA)
        CodeLanguage.SCALA -> Color(0xFFDC2626)
        CodeLanguage.ELIXIR -> Color(0xFFA855F7)
        CodeLanguage.DOCKERFILE -> Color(0xFF0EA5E9)
        CodeLanguage.MAKEFILE -> Color(0xFFF59E0B)
        CodeLanguage.DIFF -> Color(0xFF10B981)
        CodeLanguage.PLAIN_TEXT -> Color(0xFF64748B)
    }
}
