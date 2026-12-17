package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bedrockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bedrock_hub_prefs"
)

data class UserPreferences(
    val autoLaunchMinecraft: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val preferredBedrockVersion: String = "1.21+",
    val googleApkUrl: String = DEFAULT_GOOGLE_APK_URL
) {
    companion object {
        const val DEFAULT_GOOGLE_APK_URL =
            "https://www.google.com/search?q=BedrockHub+Minecraft+Bedrock+Addons+APK"
    }
}

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val AUTO_LAUNCH = booleanPreferencesKey("auto_launch_minecraft")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BEDROCK_VERSION = stringPreferencesKey("preferred_bedrock_version")
        val GOOGLE_APK_URL = stringPreferencesKey("google_apk_url")
    }

    val preferencesFlow: Flow<UserPreferences> = context.bedrockDataStore.data.map { prefs ->
        UserPreferences(
            autoLaunchMinecraft = prefs[Keys.AUTO_LAUNCH] ?: true,
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            preferredBedrockVersion = prefs[Keys.BEDROCK_VERSION] ?: "1.21+",
            googleApkUrl = prefs[Keys.GOOGLE_APK_URL]?.takeIf { it.isNotBlank() }
                ?: UserPreferences.DEFAULT_GOOGLE_APK_URL
        )
    }

    suspend fun setAutoLaunchMinecraft(enabled: Boolean) {
        context.bedrockDataStore.edit { it[Keys.AUTO_LAUNCH] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.bedrockDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setPreferredBedrockVersion(version: String) {
        context.bedrockDataStore.edit { it[Keys.BEDROCK_VERSION] = version }
    }

    suspend fun setGoogleApkUrl(url: String) {
        val cleaned = url.trim().ifBlank { UserPreferences.DEFAULT_GOOGLE_APK_URL }
        context.bedrockDataStore.edit { it[Keys.GOOGLE_APK_URL] = cleaned }
    }
}
