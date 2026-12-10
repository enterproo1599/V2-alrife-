package com.example.domain.security

import com.example.domain.model.AiActionProposal
import com.example.domain.model.AssetRecord
import com.example.domain.model.CompanyProgressSummary
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.OverlapConflict
import com.example.domain.model.ProjectRecord
import com.example.domain.model.ProjectRole
import com.example.domain.model.WorkItemSpec
import com.example.domain.model.WorkSectionRecord
import com.example.services.ProjectAiContextSnapshot

object AiContextBuilder {

    fun buildSnapshot(
        activeProject: ProjectRecord?,
        assets: List<AssetRecord>,
        sections: List<WorkSectionRecord>,
        requests: List<InspectionRequestRecord>,
        overlaps: List<OverlapConflict>,
        companySummaries: List<CompanyProgressSummary>,
        overallWeightedPercent: Double,
        workItems: List<WorkItemSpec>,
        allProjectsCount: Int,
        role: ProjectRole,
        email: String?,
        scopedCompanyId: String?,
        scopedCompanyName: String?
    ): ProjectAiContextSnapshot {
        val filteredSections = Permissions.filterSectionsForUser(sections, role, email, scopedCompanyId, scopedCompanyName)
        val filteredRequests = Permissions.filterRequestsForUser(requests, role, email, scopedCompanyId, scopedCompanyName)
        val filteredAssets = Permissions.filterAssetsForUser(assets, filteredSections, filteredRequests, role, email, scopedCompanyId)
        val filteredSummaries = Permissions.filterSummariesForUser(companySummaries, role, email, scopedCompanyId, scopedCompanyName)
        val filteredOverlaps = if (Permissions.isContractorScoped(role, email)) {
            overlaps.filter {
                Permissions.matchesScopedCompany(it.sectionA.companyId, it.companyName, scopedCompanyId, scopedCompanyName)
            }
        } else {
            overlaps
        }

        return ProjectAiContextSnapshot(
            activeProject = activeProject,
            assets = filteredAssets,
            sections = filteredSections,
            requests = filteredRequests,
            overlaps = filteredOverlaps,
            companySummaries = filteredSummaries,
            overallWeightedPercent = if (Permissions.isContractorScoped(role, email)) {
                filteredSummaries.firstOrNull()?.weightedPercent ?: 0.0
            } else {
                overallWeightedPercent
            },
            workItems = workItems,
            allProjectsCount = allProjectsCount,
            allowActionProposals = Permissions.canUseAiActionProposals(role, email)
        )
    }

    fun sanitizeProposalForRole(
        proposal: AiActionProposal,
        role: ProjectRole,
        email: String?
    ): AiActionProposal {
        if (!Permissions.canUseAiActionProposals(role, email)) {
            return proposal.copy(actionType = "none")
        }
        return proposal
    }
}
