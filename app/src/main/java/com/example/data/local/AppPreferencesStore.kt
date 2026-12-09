package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.DigitPreference
import com.example.domain.model.ProjectRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "platform_settings")

data class AppUserSettings(
    val appTitle: String = "متابعة التنفيذ",
    val language: AppLanguage = AppLanguage.AR,
    val digitPreference: DigitPreference = DigitPreference.WESTERN,
    val officeName: String = "مكتب أ.د/ حسن مهدى للإستشارات الهندسية",
    val clientName: String = "شركة الريف المصرى للتنمية",
    val engineerCredit: String = "تنفيذ م/ عمرو حسين عيسى",
    val contactPhone: String = "01032258579",
    val activeProjectId: String = "",
    val customGeminiApiKey: String = "",
    val useCustomApiKey: Boolean = false,
    val offlineAccessActive: Boolean = false,
    val offlineUserName: String = "",
    val offlineUserRole: String = ProjectRole.SITE_ENG.key,
    val offlineJoinCode: String = "",
    val autoSyncEnabled: Boolean = true,
    val webhookUrl: String = "",
    val gnssSimEnabled: Boolean = false
)

class AppPreferencesStore(private val context: Context) {

    private object Keys {
        val APP_TITLE = stringPreferencesKey("app_title")
        val LANGUAGE = stringPreferencesKey("language")
        val DIGITS = stringPreferencesKey("digits")
        val OFFICE_NAME = stringPreferencesKey("office_name")
        val CLIENT_NAME = stringPreferencesKey("client_name")
        val ENGINEER_CREDIT = stringPreferencesKey("engineer_credit")
        val CONTACT_PHONE = stringPreferencesKey("contact_phone")
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
        val CUSTOM_GEMINI_KEY = stringPreferencesKey("custom_gemini_api_key")
        val USE_CUSTOM_API_KEY = booleanPreferencesKey("use_custom_api_key")
        val OFFLINE_ACCESS_ACTIVE = booleanPreferencesKey("offline_access_active")
        val OFFLINE_USER_NAME = stringPreferencesKey("offline_user_name")
        val OFFLINE_USER_ROLE = stringPreferencesKey("offline_user_role")
        val OFFLINE_JOIN_CODE = stringPreferencesKey("offline_join_code")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val WEBHOOK_URL = stringPreferencesKey("webhook_url")
        val GNSS_SIM_ENABLED = booleanPreferencesKey("gnss_sim_enabled")
    }

    val settingsFlow: Flow<AppUserSettings> = context.dataStore.data.map { prefs ->
        AppUserSettings(
            appTitle = prefs[Keys.APP_TITLE] ?: "متابعة التنفيذ",
            language = if (prefs[Keys.LANGUAGE] == AppLanguage.EN.key) AppLanguage.EN else AppLanguage.AR,
            digitPreference = if (prefs[Keys.DIGITS] == DigitPreference.ARABIC_INDIC.key) {
                DigitPreference.ARABIC_INDIC
            } else {
                DigitPreference.WESTERN
            },
            officeName = prefs[Keys.OFFICE_NAME] ?: "مكتب أ.د/ حسن مهدى للإستشارات الهندسية",
            clientName = prefs[Keys.CLIENT_NAME] ?: "شركة الريف المصرى للتنمية",
            engineerCredit = prefs[Keys.ENGINEER_CREDIT] ?: "تنفيذ م/ عمرو حسين عيسى",
            contactPhone = prefs[Keys.CONTACT_PHONE] ?: "01032258579",
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID] ?: "",
            customGeminiApiKey = prefs[Keys.CUSTOM_GEMINI_KEY] ?: "",
            useCustomApiKey = prefs[Keys.USE_CUSTOM_API_KEY] ?: false,
            offlineAccessActive = prefs[Keys.OFFLINE_ACCESS_ACTIVE] ?: false,
            offlineUserName = prefs[Keys.OFFLINE_USER_NAME] ?: "",
            offlineUserRole = prefs[Keys.OFFLINE_USER_ROLE] ?: ProjectRole.SITE_ENG.key,
            offlineJoinCode = prefs[Keys.OFFLINE_JOIN_CODE] ?: "",
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            webhookUrl = prefs[Keys.WEBHOOK_URL] ?: "",
            gnssSimEnabled = prefs[Keys.GNSS_SIM_ENABLED] ?: false
        )
    }

    suspend fun updateBranding(
        appTitle: String,
        officeName: String,
        clientName: String,
        engineerCredit: String,
        phone: String
    ) {
        context.dataStore.edit { p ->
            p[Keys.APP_TITLE] = appTitle.trim().ifBlank { "متابعة التنفيذ" }
            p[Keys.OFFICE_NAME] = officeName.trim()
            p[Keys.CLIENT_NAME] = clientName.trim()
            p[Keys.ENGINEER_CREDIT] = engineerCredit.trim()
            p[Keys.CONTACT_PHONE] = phone.trim()
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.key }
    }

    suspend fun setDigitPreference(pref: DigitPreference) {
        context.dataStore.edit { it[Keys.DIGITS] = pref.key }
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.dataStore.edit { it[Keys.ACTIVE_PROJECT_ID] = projectId }
    }

    suspend fun setCustomGeminiConfig(apiKey: String, enabled: Boolean) {
        context.dataStore.edit { p ->
            p[Keys.CUSTOM_GEMINI_KEY] = apiKey.trim()
            p[Keys.USE_CUSTOM_API_KEY] = enabled && apiKey.isNotBlank()
        }
    }

    suspend fun setOfflineSession(active: Boolean, userName: String, roleKey: String, joinCode: String) {
        context.dataStore.edit { p ->
            p[Keys.OFFLINE_ACCESS_ACTIVE] = active
            p[Keys.OFFLINE_USER_NAME] = userName.trim()
            p[Keys.OFFLINE_USER_ROLE] = roleKey
            p[Keys.OFFLINE_JOIN_CODE] = joinCode.trim()
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun setWebhookUrl(url: String) {
        context.dataStore.edit { it[Keys.WEBHOOK_URL] = url.trim() }
    }

    suspend fun setGnssSimEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GNSS_SIM_ENABLED] = enabled }
    }
}
