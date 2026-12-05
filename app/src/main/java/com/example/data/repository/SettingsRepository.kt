package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CodeLanguage
import com.example.data.model.CodeSnippet
import com.example.data.model.EditorFontChoice
import com.example.data.model.EditorSettings
import com.example.data.model.EditorThemeId
import com.example.data.model.GitHubAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.spckDataStore: DataStore<Preferences> by preferencesDataStore(name = "spck_studio_prefs")

data class PreferencesSnapshot(
    val settings: EditorSettings,
    val customSnippets: List<CodeSnippet>,
    val gitHubAccounts: List<GitHubAccount>,
    val activeGitHubAccountId: String?
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val FONT_CHOICE = stringPreferencesKey("font_choice")
        val FONT_SIZE = intPreferencesKey("font_size")
        val TAB_SIZE = intPreferencesKey("tab_size")
        val LINE_NUMBERS = booleanPreferencesKey("line_numbers")
        val WORD_WRAP = booleanPreferencesKey("word_wrap")
        val AUTO_INDENT = booleanPreferencesKey("auto_indent")
        val AUTO_CLOSE = booleanPreferencesKey("auto_close")
        val HIGHLIGHT_LINE = booleanPreferencesKey("highlight_line")
        val EXTRA_KEYBOARD = booleanPreferencesKey("extra_keyboard")
        val AUTOCOMPLETE = booleanPreferencesKey("autocomplete")
        val AUTO_SAVE_PREVIEW = booleanPreferencesKey("auto_save_preview")
        val TABLET_SPLIT = booleanPreferencesKey("tablet_split")
        val GIT_NAME = stringPreferencesKey("git_name")
        val GIT_EMAIL = stringPreferencesKey("git_email")
        val GIT_TOKEN = stringPreferencesKey("git_token")
        val ENABLE_CLOUD_FALLBACK = booleanPreferencesKey("enable_cloud_fallback")
        val CUSTOM_RUNNER_URL = stringPreferencesKey("custom_runner_url")
        val CUSTOM_SNIPPETS = stringPreferencesKey("custom_snippets_json")
        val LAST_PROJECT_ID = stringPreferencesKey("last_project_id")
        val GITHUB_ACCOUNTS = stringPreferencesKey("github_accounts_json")
        val ACTIVE_GITHUB_ACCOUNT_ID = stringPreferencesKey("active_github_account_id")
    }

    private fun parseSettings(prefs: Preferences): EditorSettings = EditorSettings(
        theme = prefs[Keys.THEME]?.let { runCatching { EditorThemeId.valueOf(it) }.getOrNull() }
            ?: EditorThemeId.SPCK_DARK,
        fontChoice = prefs[Keys.FONT_CHOICE]?.let { runCatching { EditorFontChoice.valueOf(it) }.getOrNull() }
            ?: EditorFontChoice.JETBRAINS_MONO,
        fontSizeSp = prefs[Keys.FONT_SIZE] ?: 14,
        tabSize = prefs[Keys.TAB_SIZE] ?: 2,
        showLineNumbers = prefs[Keys.LINE_NUMBERS] ?: true,
        wordWrap = prefs[Keys.WORD_WRAP] ?: false,
        autoIndent = prefs[Keys.AUTO_INDENT] ?: true,
        autoCloseBrackets = prefs[Keys.AUTO_CLOSE] ?: true,
        highlightActiveLine = prefs[Keys.HIGHLIGHT_LINE] ?: true,
        showExtraKeyboard = prefs[Keys.EXTRA_KEYBOARD] ?: true,
        showAutocomplete = prefs[Keys.AUTOCOMPLETE] ?: true,
        autoSaveOnPreview = prefs[Keys.AUTO_SAVE_PREVIEW] ?: true,
        tabletSplitMode = prefs[Keys.TABLET_SPLIT] ?: false,
        gitAuthorName = prefs[Keys.GIT_NAME] ?: "Developer",
        gitAuthorEmail = prefs[Keys.GIT_EMAIL] ?: "dev@spckstudio.local",
        gitToken = prefs[Keys.GIT_TOKEN] ?: "",
        enableCloudFallbackRunner = prefs[Keys.ENABLE_CLOUD_FALLBACK] ?: false,
        customRunnerUrl = prefs[Keys.CUSTOM_RUNNER_URL] ?: ""
    )

    private fun parseCustomSnippets(raw: String?): List<CodeSnippet> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val lang = runCatching {
                        CodeLanguage.valueOf(obj.getString("language"))
                    }.getOrDefault(CodeLanguage.JAVASCRIPT)
                    add(
                        CodeSnippet(
                            id = obj.getString("id"),
                            prefix = obj.getString("prefix"),
                            title = obj.getString("title"),
                            language = lang,
                            body = obj.getString("body"),
                            isCustom = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseGitHubAccounts(raw: String?): List<GitHubAccount> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        GitHubAccount(
                            id = obj.getString("id"),
                            label = obj.optString("label", ""),
                            username = obj.optString("username", ""),
                            displayName = obj.optString("displayName", ""),
                            email = obj.optString("email", ""),
                            avatarUrl = obj.optString("avatarUrl", ""),
                            token = obj.optString("token", ""),
                            addedAt = obj.optLong("addedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    val preferencesSnapshotFlow: Flow<PreferencesSnapshot> = context.spckDataStore.data
        .map { prefs ->
            PreferencesSnapshot(
                settings = parseSettings(prefs),
                customSnippets = parseCustomSnippets(prefs[Keys.CUSTOM_SNIPPETS]),
                gitHubAccounts = parseGitHubAccounts(prefs[Keys.GITHUB_ACCOUNTS]),
                activeGitHubAccountId = prefs[Keys.ACTIVE_GITHUB_ACCOUNT_ID]
            )
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    val settingsFlow: Flow<EditorSettings> = context.spckDataStore.data
        .map { parseSettings(it) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    val lastProjectIdFlow: Flow<String?> = context.spckDataStore.data
        .map { it[Keys.LAST_PROJECT_ID] }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    val customSnippetsFlow: Flow<List<CodeSnippet>> = context.spckDataStore.data
        .map { parseCustomSnippets(it[Keys.CUSTOM_SNIPPETS]) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    val gitHubAccountsFlow: Flow<List<GitHubAccount>> = context.spckDataStore.data
        .map { parseGitHubAccounts(it[Keys.GITHUB_ACCOUNTS]) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    val activeGitHubAccountIdFlow: Flow<String?> = context.spckDataStore.data
        .map { it[Keys.ACTIVE_GITHUB_ACCOUNT_ID] }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    suspend fun updateSettings(transform: (EditorSettings) -> EditorSettings) {
        context.spckDataStore.edit { prefs ->
            val current = EditorSettings(
                theme = prefs[Keys.THEME]?.let { runCatching { EditorThemeId.valueOf(it) }.getOrNull() }
                    ?: EditorThemeId.SPCK_DARK,
                fontChoice = prefs[Keys.FONT_CHOICE]?.let { runCatching { EditorFontChoice.valueOf(it) }.getOrNull() }
                    ?: EditorFontChoice.JETBRAINS_MONO,
                fontSizeSp = prefs[Keys.FONT_SIZE] ?: 14,
                tabSize = prefs[Keys.TAB_SIZE] ?: 2,
                showLineNumbers = prefs[Keys.LINE_NUMBERS] ?: true,
                wordWrap = prefs[Keys.WORD_WRAP] ?: false,
                autoIndent = prefs[Keys.AUTO_INDENT] ?: true,
                autoCloseBrackets = prefs[Keys.AUTO_CLOSE] ?: true,
                highlightActiveLine = prefs[Keys.HIGHLIGHT_LINE] ?: true,
                showExtraKeyboard = prefs[Keys.EXTRA_KEYBOARD] ?: true,
                showAutocomplete = prefs[Keys.AUTOCOMPLETE] ?: true,
                autoSaveOnPreview = prefs[Keys.AUTO_SAVE_PREVIEW] ?: true,
                tabletSplitMode = prefs[Keys.TABLET_SPLIT] ?: false,
                gitAuthorName = prefs[Keys.GIT_NAME] ?: "Developer",
                gitAuthorEmail = prefs[Keys.GIT_EMAIL] ?: "dev@spckstudio.local",
                gitToken = prefs[Keys.GIT_TOKEN] ?: "",
                enableCloudFallbackRunner = prefs[Keys.ENABLE_CLOUD_FALLBACK] ?: false,
                customRunnerUrl = prefs[Keys.CUSTOM_RUNNER_URL] ?: ""
            )
            val updated = transform(current)
            prefs[Keys.THEME] = updated.theme.name
            prefs[Keys.FONT_CHOICE] = updated.fontChoice.name
            prefs[Keys.FONT_SIZE] = updated.fontSizeSp.coerceIn(10, 26)
            prefs[Keys.TAB_SIZE] = updated.tabSize
            prefs[Keys.LINE_NUMBERS] = updated.showLineNumbers
            prefs[Keys.WORD_WRAP] = updated.wordWrap
            prefs[Keys.AUTO_INDENT] = updated.autoIndent
            prefs[Keys.AUTO_CLOSE] = updated.autoCloseBrackets
            prefs[Keys.HIGHLIGHT_LINE] = updated.highlightActiveLine
            prefs[Keys.EXTRA_KEYBOARD] = updated.showExtraKeyboard
            prefs[Keys.AUTOCOMPLETE] = updated.showAutocomplete
            prefs[Keys.AUTO_SAVE_PREVIEW] = updated.autoSaveOnPreview
            prefs[Keys.TABLET_SPLIT] = updated.tabletSplitMode
            prefs[Keys.GIT_NAME] = updated.gitAuthorName
            prefs[Keys.GIT_EMAIL] = updated.gitAuthorEmail
            prefs[Keys.GIT_TOKEN] = updated.gitToken
            prefs[Keys.ENABLE_CLOUD_FALLBACK] = updated.enableCloudFallbackRunner
            prefs[Keys.CUSTOM_RUNNER_URL] = updated.customRunnerUrl
        }
    }

    suspend fun saveLastProjectId(projectId: String) {
        context.spckDataStore.edit { it[Keys.LAST_PROJECT_ID] = projectId }
    }

    suspend fun saveCustomSnippets(snippets: List<CodeSnippet>) {
        val arr = JSONArray()
        snippets.filter { it.isCustom }.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("prefix", s.prefix)
                    put("title", s.title)
                    put("language", s.language.name)
                    put("body", s.body)
                }
            )
        }
        context.spckDataStore.edit { it[Keys.CUSTOM_SNIPPETS] = arr.toString() }
    }

    suspend fun saveGitHubAccounts(accounts: List<GitHubAccount>) {
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("id", acc.id)
                    put("label", acc.label)
                    put("username", acc.username)
                    put("displayName", acc.displayName)
                    put("email", acc.email)
                    put("avatarUrl", acc.avatarUrl)
                    put("token", acc.token)
                    put("addedAt", acc.addedAt)
                }
            )
        }
        context.spckDataStore.edit { it[Keys.GITHUB_ACCOUNTS] = arr.toString() }
    }

    suspend fun setActiveGitHubAccountId(accountId: String?) {
        context.spckDataStore.edit { prefs ->
            if (accountId == null) prefs.remove(Keys.ACTIVE_GITHUB_ACCOUNT_ID)
            else prefs[Keys.ACTIVE_GITHUB_ACCOUNT_ID] = accountId
        }
    }
}
