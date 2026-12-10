package com.example.domain.security

import com.example.domain.model.AssetRecord
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.BrandConstants
import com.example.domain.model.CompanyProgressSummary
import com.example.domain.model.CompanyRecord
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.ProjectRole
import com.example.domain.model.WorkSectionRecord

enum class Permission {
    MANAGE_USERS_CODES_REQUESTS_BRANDING_EXPORT,
    VIEW_ALL_CONTRACTORS_DATA,
    ADD_SECTOR_MANUALLY,
    ADD_SECTOR_AI,
    SUBMIT_HANDOVER,
    REVIEW_VISUAL,
    REVIEW_ELEVATION,
    CONSULTANT_CHAT,
    AI_QUESTIONS
}

data class PermissionContext(
    val scopedCompanyId: String? = null,
    val entityCompanyId: String? = null,
    val entityCompanyName: String? = null
)

object Permissions {
    const val OWNER_EMAIL: String = BrandConstants.OWNER_EMAIL
    const val ALLOW_ANON_CODE_LOGIN: Boolean = false
    const val MEMBERSHIP_CACHE_TTL_MS: Long = 14L * 24L * 60L * 60L * 1000L

    fun isSuperAdmin(email: String?): Boolean =
        email?.trim()?.equals(OWNER_EMAIL, ignoreCase = true) == true

    fun effectiveRole(role: ProjectRole, email: String?): ProjectRole =
        if (isSuperAdmin(email)) ProjectRole.OWNER else role

    fun isCachedMembershipValid(
        cachedUid: String,
        currentUid: String,
        verifiedAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (currentUid.isBlank() || cachedUid != currentUid) return false
        if (verifiedAtMs <= 0L) return false
        val age = nowMs - verifiedAtMs
        return age in 0L..MEMBERSHIP_CACHE_TTL_MS
    }

    fun companyIdForName(companyName: String): String {
        val clean = companyName.trim().ifBlank { "عام" }
        return "co_${clean.hashCode().and(0xFFFFFF)}"
    }

    fun canManageAdminSettings(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role == ProjectRole.OWNER

    fun canManageProjects(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role in setOf(ProjectRole.OWNER, ProjectRole.OWNER_ENGINEER, ProjectRole.CONSULTANT)

    fun canManageAccessAndInvites(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role == ProjectRole.OWNER

    fun canEditSections(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role in setOf(
            ProjectRole.OWNER,
            ProjectRole.OWNER_ENGINEER,
            ProjectRole.CONSULTANT,
            ProjectRole.CONTRACTOR
        )

    fun canDeleteSection(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role in setOf(ProjectRole.OWNER, ProjectRole.OWNER_ENGINEER, ProjectRole.CONSULTANT)

    fun canReviewVisual(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role in setOf(ProjectRole.OWNER, ProjectRole.OWNER_ENGINEER, ProjectRole.CONSULTANT)

    fun canReviewElevation(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role in setOf(ProjectRole.OWNER, ProjectRole.SURVEYOR)

    fun canSubmitRequest(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role == ProjectRole.CONTRACTOR

    fun canViewSurveyPoints(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role != ProjectRole.CONTRACTOR

    fun canAccessConsultantChat(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role == ProjectRole.CONSULTANT

    fun canModerateConsultantChat(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role == ProjectRole.OWNER

    fun canUseAiActionProposals(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role in setOf(
            ProjectRole.OWNER,
            ProjectRole.OWNER_ENGINEER,
            ProjectRole.CONSULTANT,
            ProjectRole.SITE_ENG,
            ProjectRole.SURVEYOR,
            ProjectRole.CONTRACTOR // read-only at UI layer
        )

    fun canUseAiSectorCreation(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role == ProjectRole.CONSULTANT

    fun canViewAiQuestions(role: ProjectRole, email: String?): Boolean =
        isSuperAdmin(email) || role != ProjectRole.VIEWER

    fun can(
        role: ProjectRole,
        email: String?,
        permission: Permission,
        @Suppress("UNUSED_PARAMETER") ctx: PermissionContext = PermissionContext()
    ): Boolean = when (permission) {
        Permission.MANAGE_USERS_CODES_REQUESTS_BRANDING_EXPORT -> canManageAdminSettings(role, email)
        Permission.VIEW_ALL_CONTRACTORS_DATA -> !isContractorScoped(role, email)
        Permission.ADD_SECTOR_MANUALLY -> canEditSections(role, email)
        Permission.ADD_SECTOR_AI -> canUseAiSectorCreation(role, email)
        Permission.SUBMIT_HANDOVER -> canSubmitRequest(role, email)
        Permission.REVIEW_VISUAL -> canReviewVisual(role, email)
        Permission.REVIEW_ELEVATION -> canReviewElevation(role, email)
        Permission.CONSULTANT_CHAT -> canAccessConsultantChat(role, email)
        Permission.AI_QUESTIONS -> canViewAiQuestions(role, email)
    }

    fun isContractorScoped(role: ProjectRole, email: String?): Boolean =
        !isSuperAdmin(email) && role == ProjectRole.CONTRACTOR

    fun matchesScopedCompany(
        entityCompanyId: String?,
        entityCompanyName: String?,
        scopedCompanyId: String?,
        scopedCompanyName: String? = null
    ): Boolean {
        val cleanScopeId = scopedCompanyId?.trim().orEmpty()
        if (cleanScopeId.isBlank()) return false
        if (!entityCompanyId.isNullOrBlank() && entityCompanyId.equals(cleanScopeId, ignoreCase = true)) {
            return true
        }
        val expectedName = scopedCompanyName?.trim()?.takeIf { it.isNotBlank() } ?: cleanScopeId
        if (!entityCompanyName.isNullOrBlank() && entityCompanyName.trim().equals(expectedName, ignoreCase = true)) {
            return true
        }
        return false
    }

    fun filterCompaniesForUser(
        companies: List<CompanyRecord>,
        role: ProjectRole,
        email: String?,
        scopedCompanyId: String?
    ): List<CompanyRecord> {
        if (!isContractorScoped(role, email)) return companies
        if (scopedCompanyId.isNullOrBlank()) return emptyList()
        return companies.filter {
            it.id.equals(scopedCompanyId, ignoreCase = true) ||
                it.canonicalName.equals(scopedCompanyId, ignoreCase = true)
        }
    }

    fun resolveScopedCompanyName(companies: List<CompanyRecord>, scopedCompanyId: String?): String? {
        if (scopedCompanyId.isNullOrBlank()) return null
        return companies.firstOrNull {
            it.id.equals(scopedCompanyId, ignoreCase = true) ||
                it.canonicalName.equals(scopedCompanyId, ignoreCase = true)
        }?.canonicalName ?: scopedCompanyId
    }

    fun filterSectionsForUser(
        sections: List<WorkSectionRecord>,
        role: ProjectRole,
        email: String?,
        scopedCompanyId: String?,
        scopedCompanyName: String? = null
    ): List<WorkSectionRecord> {
        if (!isContractorScoped(role, email)) return sections
        if (scopedCompanyId.isNullOrBlank()) return emptyList()
        return sections.filter {
            matchesScopedCompany(it.companyId, it.companyName, scopedCompanyId, scopedCompanyName)
        }
    }

    fun filterRequestsForUser(
        requests: List<InspectionRequestRecord>,
        role: ProjectRole,
        email: String?,
        scopedCompanyId: String?,
        scopedCompanyName: String? = null
    ): List<InspectionRequestRecord> {
        if (!isContractorScoped(role, email)) return requests
        if (scopedCompanyId.isNullOrBlank()) return emptyList()
        return requests.filter {
            matchesScopedCompany(it.companyId, it.companyName, scopedCompanyId, scopedCompanyName)
        }
    }

    fun filterAssetsForUser(
        assets: List<AssetRecord>,
        visibleSections: List<WorkSectionRecord>,
        visibleRequests: List<InspectionRequestRecord>,
        role: ProjectRole,
        email: String?,
        scopedCompanyId: String?
    ): List<AssetRecord> {
        if (!isContractorScoped(role, email)) return assets
        if (scopedCompanyId.isNullOrBlank()) return emptyList()
        val referencedAssetCodes = (visibleSections.map { it.assetCode } + visibleRequests.map { it.assetCode })
            .map { it.trim().uppercase() }
            .toSet()
        return assets.filter { asset ->
            (!asset.companyId.isNullOrBlank() && asset.companyId.equals(scopedCompanyId, ignoreCase = true)) ||
                asset.code.trim().uppercase() in referencedAssetCodes
        }
    }

    fun filterSummariesForUser(
        summaries: List<CompanyProgressSummary>,
        role: ProjectRole,
        email: String?,
        scopedCompanyId: String?,
        scopedCompanyName: String? = null
    ): List<CompanyProgressSummary> {
        if (!isContractorScoped(role, email)) return summaries
        if (scopedCompanyId.isNullOrBlank()) return emptyList()
        return summaries.filter {
            matchesScopedCompany(null, it.companyName, scopedCompanyId, scopedCompanyName)
        }
    }

    fun filterAttachmentsForUser(
        attachments: List<AttachmentRecord>,
        role: ProjectRole,
        email: String?,
        scopedCompanyId: String?,
        scopedCompanyName: String? = null
    ): List<AttachmentRecord> {
        if (!isContractorScoped(role, email)) return attachments
        if (scopedCompanyId.isNullOrBlank()) return emptyList()
        return attachments.filter {
            matchesScopedCompany(it.companyId, null, scopedCompanyId, scopedCompanyName)
        }
    }
}
