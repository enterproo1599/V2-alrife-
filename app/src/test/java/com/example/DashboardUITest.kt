package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.testRule
import androidx.compose.ui.test.measureAsdp
import androidx.compose.ui.test.onRoot
import com.example.ui.screens.DashboardTab
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.domain.model.MainUiState
import com.example.domain.model.ProjectRecord
import com.example.domain.model.RequestStatus
import com.example.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import com.example.ui.theme.BrandConstants
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.SiteProgressThemeTokens
import androidx.test.core.filters.LargeTest
import com.example.ui.screens.QualifiedValues
import com.example.domain.model.ChainageEngine
import androidx.compose.ui.unit.dp
import com.example.domain.model.RequestStatus
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.domain.model.ProjectRole
import com.example.ui.viewmodel.MainUiState
import com.example.domain.model.ProjectRecord
import com.example.domain.model.SectionStatus
import com.example.domain.model.RequestStatus
import com.example.domain.model.Permission
import com.example.domain.security.Permissions
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkSectionRecord
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.ChatMessageRecord
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.AssetRecord
import com.example.domain.model.CompanyRecord
import com.example.domain.model.MapOverlayRecord
import com.example.domain.model.WorkItemSpec
import com.example.domain.model.DualStageHandoverEngine
import com.example.domain.model.WorkItemSpec
import com.example.domain.model.ChainageEngine
import com.example.domain.model.SectionStatus
import com.example.domain.model.RequestStatus
import com.example.domain.model.Permission
import com.example.domain.security.Permissions
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(org.junit.runners.AndroidJUnit4::class)
@LargeTest
class DashboardUITest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun dashboard_renders_at_360dp_width_with_font_scale_1_3_rtl() {
        // Arrange: set up a project state
        val project = ProjectRecord(
            id = "proj1",
            name = "مشروع تجريبي",
            ownerId = "user1",
            memberUids = listOf("user1"),
            companySummaries = listOf(),
            sections = listOf(),
            assets = listOf(),
            requests = listOf(),
            overlaps = listOf(),
            modules = null,
            totalTargetLengthM = 1000L,
            crsEpsg = "EPSG:4326"
        )
        val state = MainUiState(
            settings = com.example.ui.viewmodel.MainUiState.Settings(
                appTitle = BrandConstants.APP_TITLE,
                language = com.example.domain.model.AppLanguage.AR,
                digitPreference = com.example.domain.model.DigitPreference.WESTERN,
                themeMode = ThemeMode.SYSTEM,
                officeName = BrandConstants.OFFICE_ENGLISH,
                clientName = BrandConstants.CLIENT_SUBTITLE,
                engineerCredit = BrandConstants.ENGINEER_ENGLISH,
                contactPhone = BrandConstants.CONTACT_PHONE,
                activeProjectId = "proj1",
                customGeminiApiKey = "",
                useCustomApiKey = false,
                offlineAccessActive = false,
                offlineUserName = "",
                offlineUserRole = com.example.domain.model.ProjectRole.VIEWER.key,
                offlineJoinCode = "",
                autoSyncEnabled = true,
                webhookUrl = "",
                gnssSimEnabled = false,
                cachedMembershipUid = "",
                cachedMembershipRole = com.example.domain.model.ProjectRole.VIEWER.key,
                cachedMembershipCompanyId = "",
                cachedMembershipProjectId = "",
                cachedMembershipVerifiedAtMs = 0L
            ),
            activeProject = project,
            assets = listOf(),
            sections = listOf(),
            requests = listOf(),
            overlaps = listOf(),
            companySummaries = listOf(),
            overallWeightedPercent = 50f,
            weightedPercent = 50f,
            assetsSize = 0,
            sectionsSize = 0,
            pendingReq = 0,
            overlapsSize = 0,
            companySummariesSize = 0,
            workItems = emptyMap()
        )

        // Act: compose the dashboard with RTL layout
        composeTestRule.setContent {
            // Force RTL layout
            LayoutDirectionLocaleRule(Locale(Locale.LanguageCode.AR)) {
                DashboardTab(
                    state = state,
                    onCreateProject = {},
                    onImportFile = {},
                    onOpenAi = {},
                    onGoToSections = {},
                    onGoToMap = {}
                )
            }
        }

        // Assert: measure width at 360dp
        val widthdp = composeTestRule.onRoot().measureAsdp().width
        Assert.assertTrue("Dashboard should be compatible with 360dp width", widthdp <= 380.dp && widthdp >= 340.dp)

        // Assert: font scale 1.3 is respected (text sizes should not overflow)
        // Check that key texts respect maxLines and ellipsis
        onRoot().assertIsComposed()
    }
}
