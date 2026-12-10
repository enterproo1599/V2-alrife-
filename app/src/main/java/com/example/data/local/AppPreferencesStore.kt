package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.BrandConstants
import com.example.domain.model.DigitPreference
import com.example.domain.model.ProjectRole
import com.example.domain.security.Permissions
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class CachedMembership(
    val uid: String,
    val role: ProjectRole,
    val scopedCompanyId: String?,
    val projectId: String?,
    val verifiedAtMs: Long
)

private val Context.dataStore by preferencesDataStore(name = "platform_settings")

data class AppUserSettings(
    val appTitle: String = BrandConstants.APP_TITLE,
    val language: AppLanguage = AppLanguage.AR,
    val digitPreference: DigitPreference = DigitPreference.WESTERN,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val officeName: String = BrandConstants.OFFICE_ENGLISH,
    val clientName: String = BrandConstants.CLIENT_SUBTITLE,
    val engineerCredit: String = BrandConstants.ENGINEER_ENGLISH,
    val contactPhone: String = BrandConstants.CONTACT_PHONE,
    val activeProjectId: String = "",
    val customGeminiApiKey: String = "",
    val useCustomApiKey: Boolean = false,
    val offlineAccessActive: Boolean = false,
    val offlineUserName: String = "",
    val offlineUserRole: String = ProjectRole.SITE_ENG.key,
    val offlineJoinCode: String = "",
    val autoSyncEnabled: Boolean = true,
    val webhookUrl: String = "",
    val gnssSimEnabled: Boolean = false,
    val cachedMembershipUid: String = "",
    val cachedMembershipRole: String = ProjectRole.VIEWER.key,
    val cachedMembershipCompanyId: String = "",
    val cachedMembershipProjectId: String = "",
    val cachedMembershipVerifiedAtMs: Long = 0L
) {
    fun validCachedMembership(uid: String, nowMs: Long = System.currentTimeMillis()): CachedMembership? {
        if (!Permissions.isCachedMembershipValid(cachedMembershipUid, uid, cachedMembershipVerifiedAtMs, nowMs)) {
            return null
        }
        return CachedMembership(
            uid = uid,
            role = ProjectRole.fromKey(cachedMembershipRole),
            scopedCompanyId = cachedMembershipCompanyId.takeIf { it.isNotBlank() },
            projectId = cachedMembershipProjectId.takeIf { it.isNotBlank() },
            verifiedAtMs = cachedMembershipVerifiedAtMs
        )
    }
}

class AppPreferencesStore(private val context: Context) {

    private object Keys {
        val APP_TITLE = stringPreferencesKey("app_title")
        val LANGUAGE = stringPreferencesKey("language")
        val DIGITS = stringPreferencesKey("digits")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OFFICE_NAME = stringPreferencesKey("office_name")
        val CLIENT_NAME = stringPreferencesKey("client_name")
        val ENGINEER_CREDIT = stringPreferencesKey("engineer_credit")
        val CONTACT_PHONE = stringPreferencesKey("contact_phone")
        val MIGRATED_BRAND_V1 = booleanPreferencesKey("migrated_brand_v1")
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
        val CACHED_MEMBER_UID = stringPreferencesKey("cached_member_uid")
        val CACHED_MEMBER_ROLE = stringPreferencesKey("cached_member_role")
        val CACHED_MEMBER_COMPANY_ID = stringPreferencesKey("cached_member_company_id")
        val CACHED_MEMBER_PROJECT_ID = stringPreferencesKey("cached_member_project_id")
        val CACHED_MEMBER_VERIFIED_AT = longPreferencesKey("cached_member_verified_at")
    }

    val settingsFlow: Flow<AppUserSettings> = context.dataStore.data.map { prefs ->
        val migrated = prefs[Keys.MIGRATED_BRAND_V1] ?: false
        val rawTitle = prefs[Keys.APP_TITLE]
        val rawOffice = prefs[Keys.OFFICE_NAME]
        val rawClient = prefs[Keys.CLIENT_NAME]
        val rawEng = prefs[Keys.ENGINEER_CREDIT]

        val resolvedTitle = when {
            rawTitle.isNullOrBlank() -> BrandConstants.APP_TITLE
            !migrated && (rawTitle == BrandConstants.LEGACY_APP_TITLE || rawTitle == BrandConstants.LEGACY_APP_TITLE_KING) -> BrandConstants.APP_TITLE
            rawTitle == BrandConstants.LEGACY_APP_TITLE -> BrandConstants.APP_TITLE
            else -> rawTitle
        }
        val resolvedOffice = when {
            rawOffice.isNullOrBlank() -> BrandConstants.OFFICE_ENGLISH
            !migrated && rawOffice == BrandConstants.LEGACY_OFFICE_AR -> BrandConstants.OFFICE_ENGLISH
            else -> rawOffice
        }
        val resolvedClient = when {
            rawClient.isNullOrBlank() -> BrandConstants.CLIENT_SUBTITLE
            !migrated && rawClient == BrandConstants.LEGACY_CLIENT_AR -> BrandConstants.CLIENT_SUBTITLE
            else -> rawClient
        }
        val resolvedEng = when {
            rawEng.isNullOrBlank() -> BrandConstants.ENGINEER_ENGLISH
            !migrated && rawEng == BrandConstants.LEGACY_ENGINEER_AR -> BrandConstants.ENGINEER_ENGLISH
            else -> rawEng
        }

        AppUserSettings(
            appTitle = resolvedTitle,
            language = if (prefs[Keys.LANGUAGE] == AppLanguage.EN.key) AppLanguage.EN else AppLanguage.AR,
            digitPreference = if (prefs[Keys.DIGITS] == DigitPreference.ARABIC_INDIC.key) {
                DigitPreference.ARABIC_INDIC
            } else {
                DigitPreference.WESTERN
            },
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            officeName = resolvedOffice,
            clientName = resolvedClient,
            engineerCredit = resolvedEng,
            contactPhone = prefs[Keys.CONTACT_PHONE]?.takeIf { it.isNotBlank() } ?: BrandConstants.CONTACT_PHONE,
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID] ?: "",
            customGeminiApiKey = prefs[Keys.CUSTOM_GEMINI_KEY] ?: "",
            useCustomApiKey = prefs[Keys.USE_CUSTOM_API_KEY] ?: false,
            offlineAccessActive = Permissions.ALLOW_ANON_CODE_LOGIN && (prefs[Keys.OFFLINE_ACCESS_ACTIVE] ?: false),
            offlineUserName = prefs[Keys.OFFLINE_USER_NAME] ?: "",
            offlineUserRole = prefs[Keys.OFFLINE_USER_ROLE] ?: ProjectRole.SITE_ENG.key,
            offlineJoinCode = prefs[Keys.OFFLINE_JOIN_CODE] ?: "",
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            webhookUrl = prefs[Keys.WEBHOOK_URL] ?: "",
            gnssSimEnabled = prefs[Keys.GNSS_SIM_ENABLED] ?: false,
            cachedMembershipUid = prefs[Keys.CACHED_MEMBER_UID] ?: "",
            cachedMembershipRole = prefs[Keys.CACHED_MEMBER_ROLE] ?: ProjectRole.VIEWER.key,
            cachedMembershipCompanyId = prefs[Keys.CACHED_MEMBER_COMPANY_ID] ?: "",
            cachedMembershipProjectId = prefs[Keys.CACHED_MEMBER_PROJECT_ID] ?: "",
            cachedMembershipVerifiedAtMs = prefs[Keys.CACHED_MEMBER_VERIFIED_AT] ?: 0L
        )
    }

    suspend fun migrateLegacyBrandingIfNeeded() {
        context.dataStore.edit { p ->
            val title = p[Keys.APP_TITLE]
            if (title.isNullOrBlank() || title == BrandConstants.LEGACY_APP_TITLE || title == BrandConstants.LEGACY_APP_TITLE_KING) {
                p[Keys.APP_TITLE] = BrandConstants.APP_TITLE
            }
            val office = p[Keys.OFFICE_NAME]
            if (office.isNullOrBlank() || office == BrandConstants.LEGACY_OFFICE_AR) {
                p[Keys.OFFICE_NAME] = BrandConstants.OFFICE_ENGLISH
            }
            val client = p[Keys.CLIENT_NAME]
            if (client.isNullOrBlank() || client == BrandConstants.LEGACY_CLIENT_AR) {
                p[Keys.CLIENT_NAME] = BrandConstants.CLIENT_SUBTITLE
            }
            val eng = p[Keys.ENGINEER_CREDIT]
            if (eng.isNullOrBlank() || eng == BrandConstants.LEGACY_ENGINEER_AR) {
                p[Keys.ENGINEER_CREDIT] = BrandConstants.ENGINEER_ENGLISH
            }
            if (p[Keys.CONTACT_PHONE].isNullOrBlank()) {
                p[Keys.CONTACT_PHONE] = BrandConstants.CONTACT_PHONE
            }
            p[Keys.MIGRATED_BRAND_V1] = true
        }
    }

    suspend fun updateBranding(
        appTitle: String,
        officeName: String,
        clientName: String,
        engineerCredit: String,
        phone: String
    ) {
        context.dataStore.edit { p ->
            p[Keys.APP_TITLE] = appTitle.trim().ifBlank { BrandConstants.APP_TITLE }
            p[Keys.OFFICE_NAME] = officeName.trim().ifBlank { BrandConstants.OFFICE_ENGLISH }
            p[Keys.CLIENT_NAME] = clientName.trim().ifBlank { BrandConstants.CLIENT_SUBTITLE }
            p[Keys.ENGINEER_CREDIT] = engineerCredit.trim().ifBlank { BrandConstants.ENGINEER_ENGLISH }
            p[Keys.CONTACT_PHONE] = phone.trim().ifBlank { BrandConstants.CONTACT_PHONE }
            p[Keys.MIGRATED_BRAND_V1] = true
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.key }
    }

    suspend fun setDigitPreference(pref: DigitPreference) {
        context.dataStore.edit { it[Keys.DIGITS] = pref.key }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.key }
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
            p[Keys.OFFLINE_ACCESS_ACTIVE] = Permissions.ALLOW_ANON_CODE_LOGIN && active
            p[Keys.OFFLINE_USER_NAME] = userName.trim()
            p[Keys.OFFLINE_USER_ROLE] = roleKey
            p[Keys.OFFLINE_JOIN_CODE] = joinCode.trim()
        }
    }

    suspend fun saveVerifiedMembership(
        uid: String,
        roleKey: String,
        companyId: String?,
        projectId: String?,
        nowMs: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { p ->
            p[Keys.CACHED_MEMBER_UID] = uid
            p[Keys.CACHED_MEMBER_ROLE] = roleKey
            p[Keys.CACHED_MEMBER_COMPANY_ID] = companyId.orEmpty()
            p[Keys.CACHED_MEMBER_PROJECT_ID] = projectId.orEmpty()
            p[Keys.CACHED_MEMBER_VERIFIED_AT] = nowMs
        }
    }

    suspend fun clearCachedMembership() {
        context.dataStore.edit { p ->
            p.remove(Keys.CACHED_MEMBER_UID)
            p.remove(Keys.CACHED_MEMBER_ROLE)
            p.remove(Keys.CACHED_MEMBER_COMPANY_ID)
            p.remove(Keys.CACHED_MEMBER_PROJECT_ID)
            p.remove(Keys.CACHED_MEMBER_VERIFIED_AT)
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
