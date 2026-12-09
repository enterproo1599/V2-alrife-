package com.example.ui.viewmodel

import com.example.data.local.AppUserSettings
import com.example.data.sync.SyncStatusUi
import com.example.domain.model.AiActionProposal
import com.example.domain.model.AssetRecord
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.CompanyProgressSummary
import com.example.domain.model.CompanyRecord
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.InviteCodeRecord
import com.example.domain.model.OverlapConflict
import com.example.domain.model.ProjectModulesConfig
import com.example.domain.model.ProjectRecord
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkItemSpec
import com.example.domain.model.WorkSectionRecord
import com.example.domain.parser.SmartImportResult
import com.example.services.GnssFixState

enum class OverlapResolutionMode {
    MERGE,
    KEEP_NEWER,
    SPLIT
}

data class MainUiState(
    val settings: AppUserSettings = AppUserSettings(),
    val projects: List<ProjectRecord> = emptyList(),
    val activeProject: ProjectRecord? = null,
    val workItems: List<WorkItemSpec> = ChainageEngine.DEFAULT_ROAD_WORK_ITEMS,
    val modules: ProjectModulesConfig = ProjectModulesConfig(),
    val companies: List<CompanyRecord> = emptyList(),
    val assets: List<AssetRecord> = emptyList(),
    val sections: List<WorkSectionRecord> = emptyList(),
    val requests: List<InspectionRequestRecord> = emptyList(),
    val surveyPoints: List<SurveyPointRecord> = emptyList(),
    val inviteCodes: List<InviteCodeRecord> = emptyList(),
    val auditLogs: List<AuditLogRecord> = emptyList(),
    val overlaps: List<OverlapConflict> = emptyList(),
    val companySummaries: List<CompanyProgressSummary> = emptyList(),
    val overallWeightedPercent: Double = 0.0,
    val syncStatus: SyncStatusUi = SyncStatusUi(),
    val gnssFix: GnssFixState = GnssFixState(),
    val pendingImportPreview: SmartImportResult? = null,
    val aiLoading: Boolean = false,
    val aiError: String? = null,
    val aiProposal: AiActionProposal? = null,
    val aiMessages: List<Pair<String, String>> = emptyList(),
    val toastMessage: String? = null
)
