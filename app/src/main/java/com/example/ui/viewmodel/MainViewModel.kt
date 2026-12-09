package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalEntityMappers.toDomain
import com.example.data.local.LocalEntityMappers.toEntity
import com.example.data.sync.AutoSyncCoordinator
import com.example.domain.model.AiActionProposal
import com.example.domain.model.AssetKind
import com.example.domain.model.AssetRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.CompanyRecord
import com.example.domain.model.DigitPreference
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.InviteCodeRecord
import com.example.domain.model.OverlapConflict
import com.example.domain.model.ProjectModulesConfig
import com.example.domain.model.ProjectRecord
import com.example.domain.model.ProjectRole
import com.example.domain.model.RequestStatus
import com.example.domain.model.SectionStatus
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkItemSpec
import com.example.domain.model.WorkSectionRecord
import com.example.domain.parser.GeoCoordinateConverter
import com.example.domain.parser.KmzAudienceMode
import com.example.domain.parser.KmzGenerator
import com.example.domain.parser.SmartFileImporter
import com.example.domain.parser.SmartImportResult
import com.example.services.AiAssistantService
import com.example.services.GnssNmeaAdapter
import com.example.services.PdfReportExporter
import com.example.services.ProjectAiContextSnapshot
import com.example.services.WebPortalExporter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val sync: AutoSyncCoordinator,
    private val aiService: AiAssistantService,
    private val gnssAdapter: GnssNmeaAdapter,
    val cloudUid: String?,
    val actorDisplayName: String,
    val actorEmail: String
) : ViewModel() {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val workItemListType = Types.newParameterizedType(List::class.java, WorkItemSpec::class.java)
    private val workItemAdapter = moshi.adapter<List<WorkItemSpec>>(workItemListType)
    private val modulesAdapter = moshi.adapter(ProjectModulesConfig::class.java)

    private val _pendingImport = MutableStateFlow<SmartImportResult?>(null)
    private val _aiState = MutableStateFlow(AiDialogState())
    private val _toast = MutableStateFlow<String?>(null)

    private data class AiDialogState(
        val loading: Boolean = false,
        val error: String? = null,
        val proposal: AiActionProposal? = null,
        val messages: List<Pair<String, String>> = emptyList()
    )

    private val actorUid: String
        get() = cloudUid?.takeIf { it.isNotBlank() } ?: "local_field_user"

    private val projectsFlow = sync.db.projectDao().observeAll()
        .map { list -> list.map { it.toDomain() } }

    private val activeProjectFlow = combine(
        projectsFlow,
        sync.prefs.settingsFlow
    ) { projects, settings ->
        val found = projects.firstOrNull { it.id == settings.activeProjectId } ?: projects.firstOrNull()
        found
    }

    private val projectDataFlow = activeProjectFlow.flatMapLatest { project ->
        if (project == null) {
            flowOf(ProjectBundle())
        } else {
            if (!cloudUid.isNullOrBlank()) {
                sync.ensureProjectCloudMirror(project.id, cloudUid)
            }
            combine(
                sync.db.companyDao().observeByProject(project.id).map { it.map { e -> e.toDomain() } },
                sync.db.assetDao().observeByProject(project.id).map { it.map { e -> e.toDomain() } },
                sync.db.sectionDao().observeByProject(project.id).map { it.map { e -> e.toDomain() } },
                sync.db.requestDao().observeByProject(project.id).map { it.map { e -> e.toDomain() } },
                sync.db.surveyPointDao().observeByProject(project.id).map { it.map { e -> e.toDomain() } }
            ) { co, ast, sec, req, pts ->
                ProjectBundle(project, co, ast, sec, req, pts)
            }
        }
    }

    private val extrasFlow = combine(
        sync.db.inviteCodeDao().observeAll().map { it.map { e -> e.toDomain() } },
        sync.syncStatus,
        gnssAdapter.fixState,
        _pendingImport,
        _aiState,
        _toast
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        ExtrasBundle(
            invites = arr[0] as List<InviteCodeRecord>,
            syncUi = arr[1] as com.example.data.sync.SyncStatusUi,
            gnss = arr[2] as com.example.services.GnssFixState,
            pendingImport = arr[3] as SmartImportResult?,
            ai = arr[4] as AiDialogState,
            toast = arr[5] as String?
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        sync.prefs.settingsFlow,
        projectsFlow,
        projectDataFlow,
        extrasFlow
    ) { settings, projects, bundle, extras ->
        val proj = bundle.project
        val items = parseWorkItems(proj?.workItemsJson)
        val mods = parseModules(proj?.modulesJson)
        val overlaps = ChainageEngine.detectOverlaps(bundle.sections)
        val (overallPct, coSummaries) = ChainageEngine.computeWeightedProgress(
            assets = bundle.assets,
            sections = bundle.sections,
            workItems = items
        )

        MainUiState(
            settings = settings,
            projects = projects,
            activeProject = proj,
            workItems = items,
            modules = mods,
            companies = bundle.companies,
            assets = bundle.assets,
            sections = bundle.sections,
            requests = bundle.requests,
            surveyPoints = bundle.points,
            inviteCodes = extras.invites,
            overlaps = overlaps,
            companySummaries = coSummaries,
            overallWeightedPercent = overallPct,
            syncStatus = extras.syncUi,
            gnssFix = extras.gnss,
            pendingImportPreview = extras.pendingImport,
            aiLoading = extras.ai.loading,
            aiError = extras.ai.error,
            aiProposal = extras.ai.proposal,
            aiMessages = extras.ai.messages,
            toastMessage = extras.toast
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MainUiState()
    )

    private data class ProjectBundle(
        val project: ProjectRecord? = null,
        val companies: List<CompanyRecord> = emptyList(),
        val assets: List<AssetRecord> = emptyList(),
        val sections: List<WorkSectionRecord> = emptyList(),
        val requests: List<InspectionRequestRecord> = emptyList(),
        val points: List<SurveyPointRecord> = emptyList()
    )

    private data class ExtrasBundle(
        val invites: List<InviteCodeRecord>,
        val syncUi: com.example.data.sync.SyncStatusUi,
        val gnss: com.example.services.GnssFixState,
        val pendingImport: SmartImportResult?,
        val ai: AiDialogState,
        val toast: String?
    )

    init {
        if (!cloudUid.isNullOrBlank()) {
            viewModelScope.launch {
                runCatching {
                    sync.cloudRepo.upsertUserProfile(
                        displayName = actorDisplayName,
                        email = actorEmail,
                        activeProjectId = null
                    )
                }
            }
            viewModelScope.launch {
                runCatching { sync.syncFromCloudToLocal(cloudUid) }
            }
            viewModelScope.launch {
                runCatching {
                    sync.cloudRepo.observeOwnerInviteCodes(cloudUid).collect { list ->
                        sync.db.inviteCodeDao().upsertAll(list.map { it.toEntity() })
                    }
                }
            }
        }
    }

    fun clearToast() { _toast.value = null }

    fun showToast(message: String) { _toast.value = message }

    fun selectProject(projectId: String) {
        viewModelScope.launch { sync.prefs.setActiveProjectId(projectId) }
    }

    fun createProject(
        name: String,
        assetKind: AssetKind,
        crsEpsg: String,
        targetLengthKm: Double,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val s = uiState.value.settings
            val pid = "proj_${UUID.randomUUID().toString().take(8)}"
            val itemsJson = workItemAdapter.toJson(ChainageEngine.DEFAULT_ROAD_WORK_ITEMS)
            val modsJson = modulesAdapter.toJson(ProjectModulesConfig())
            val proj = ProjectRecord(
                id = pid,
                ownerId = actorUid,
                memberUids = listOf(actorUid),
                name = name.trim(),
                assetKind = assetKind.key,
                crsEpsg = crsEpsg.trim().ifBlank { "EPSG:32636" },
                clientName = s.clientName,
                consultantName = s.officeName,
                engineerCredit = s.engineerCredit,
                contactPhone = s.contactPhone,
                workItemsJson = itemsJson,
                defaultWeightsJson = itemsJson,
                modulesJson = modsJson,
                totalTargetLengthM = (targetLengthKm * 1000.0).toLong().coerceAtLeast(0L)
            )
            sync.saveProject(proj, actorDisplayName)
            sync.prefs.setActiveProjectId(pid)
            _toast.value = "تم إنشاء المشروع ومزامنته: ${proj.name}"
            onCreated(pid)
        }
    }

    fun inspectSharedContent(context: Context, uri: Uri?, sharedText: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val active = uiState.value.activeProject
            val pid = active?.id ?: "temp_preview"
            val members = active?.memberUids ?: listOf(actorUid)
            val crs = active?.crsEpsg ?: "EPSG:32636"

            val res = try {
                if (uri != null) {
                    val fileName = resolveFileName(context, uri)
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes == null) {
                        _toast.value = "تعذر قراءة الملف المختار"
                        return@launch
                    }
                    SmartFileImporter.importBytes(bytes, fileName, pid, members, actorUid, crs)
                } else if (!sharedText.isNullOrBlank()) {
                    SmartFileImporter.importText(sharedText, "whatsapp_message.txt", pid, members, actorUid, crs)
                } else return@launch
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _toast.value = "تعذر تحليل الملف: ${e.localizedMessage ?: "صيغة غير صالحة"}"
                return@launch
            }

            _pendingImport.value = res
        }
    }

    fun dismissImportPreview() {
        _pendingImport.value = null
    }

    fun commitImportPreview(newProjectNameIfNone: String?) {
        val preview = _pendingImport.value ?: return
        viewModelScope.launch {
            var proj = uiState.value.activeProject
            val s = uiState.value.settings
            if (proj == null) {
                val pid = "proj_${UUID.randomUUID().toString().take(8)}"
                val finalName = newProjectNameIfNone?.takeIf { it.isNotBlank() }
                    ?: preview.suggestedProjectName.ifBlank { "مشروع مستورد" }
                val totalM = preview.assets.sumOf { it.targetLengthM }
                val itemsJson = workItemAdapter.toJson(ChainageEngine.DEFAULT_ROAD_WORK_ITEMS)
                proj = ProjectRecord(
                    id = pid,
                    ownerId = actorUid,
                    memberUids = listOf(actorUid),
                    name = finalName,
                    assetKind = if (preview.assets.any { it.assetKind == AssetKind.BASIN.key }) AssetKind.BASIN.key else AssetKind.ROAD.key,
                    crsEpsg = "EPSG:32636",
                    clientName = s.clientName,
                    consultantName = s.officeName,
                    engineerCredit = s.engineerCredit,
                    contactPhone = s.contactPhone,
                    workItemsJson = itemsJson,
                    defaultWeightsJson = itemsJson,
                    modulesJson = modulesAdapter.toJson(ProjectModulesConfig()),
                    totalTargetLengthM = totalM
                )
                sync.saveProject(proj, actorDisplayName)
                sync.prefs.setActiveProjectId(pid)
            }

            val pid = proj.id
            val members = (proj.memberUids + actorUid).distinct()

            val palette = listOf("#D97706", "#2563EB", "#059669", "#7C3AED", "#DC2626", "#0D9488")
            preview.companies.forEachIndexed { i, co ->
                sync.saveCompany(
                    CompanyRecord(
                        id = "co_${co.hashCode().and(0xFFFFFF)}",
                        projectId = pid,
                        memberUids = members,
                        canonicalName = co,
                        colorHex = palette[i % palette.size]
                    )
                )
            }

            val existingAssets = uiState.value.assets.associateBy { ChainageEngine.normalizeRoadCode(it.code) }
            val mergedAssets = preview.assets.map { a ->
                val prev = existingAssets[ChainageEngine.normalizeRoadCode(a.code)]
                val useGeom = if (a.geometryWgs84Json != "[]" && a.geometryWgs84Json.isNotBlank()) a.geometryWgs84Json else prev?.geometryWgs84Json ?: "[]"
                val useLen = maxOf(a.targetLengthM, prev?.targetLengthM ?: 0L)
                a.copy(
                    id = prev?.id ?: a.id,
                    projectId = pid,
                    memberUids = members,
                    targetLengthM = useLen,
                    geometryWgs84Json = useGeom
                )
            }
            sync.saveAssets(mergedAssets)

            val resolvedAssetIds = mergedAssets.associate {
                ChainageEngine.normalizeRoadCode(it.code) to it.id
            }
            var importedSections = 0
            val fixedSections = mutableListOf<WorkSectionRecord>()
            for (sec in preview.sections) {
                val hash = ChainageEngine.computeDedupHash(pid, sec.companyName, sec.assetCode, sec.workItemKey, sec.fromM, sec.toM, sec.workDate)
                val existing = sync.db.sectionDao().findByHash(pid, hash)
                if (existing == null) {
                    val targetAssetId = resolvedAssetIds[ChainageEngine.normalizeRoadCode(sec.assetCode)]
                        ?: ChainageEngine.assetIdFor(sec.assetCode)
                    fixedSections.add(
                        sec.copy(
                            id = "sec_${hash.take(12)}",
                            projectId = pid,
                            memberUids = members,
                            assetId = targetAssetId,
                            dedupHash = hash,
                            updatedBy = actorUid
                        )
                    )
                    importedSections++
                }
            }
            sync.saveSections(fixedSections)
            sync.saveRequests(preview.requests.map { it.copy(projectId = pid, memberUids = members, requestedBy = actorUid) })
            sync.saveSurveyPoints(preview.surveyPoints.mapIndexed { idx, pt ->
                pt.copy(id = "pt_${pid}_${pt.pointNo}_$idx", projectId = pid, memberUids = members)
            })

            _pendingImport.value = null
            _toast.value = "تم استيراد ${mergedAssets.size} أصل و $importedSections قطاع جديد ومزامنتها"
        }
    }

    fun addOrUpdateSection(
        assetCode: String,
        companyName: String,
        workItemKey: String,
        fromStr: String,
        toStr: String,
        status: SectionStatus,
        note: String
    ) {
        val proj = uiState.value.activeProject ?: return
        val fromM = ChainageEngine.parseChainageToMeters(fromStr) ?: 0L
        val toM = ChainageEngine.parseChainageToMeters(toStr) ?: fromM
        val lo = minOf(fromM, toM)
        val hi = maxOf(fromM, toM)
        if (hi <= lo) {
            _toast.value = "يجب أن تكون المحطة النهائية أكبر من الابتدائية"
            return
        }
        val cleanRoad = ChainageEngine.normalizeRoadCode(assetCode)
        val cleanComp = ChainageEngine.normalizeCompanyName(companyName)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val hash = ChainageEngine.computeDedupHash(proj.id, cleanComp, cleanRoad, workItemKey, lo, hi, today)

        viewModelScope.launch {
            val assetId = ChainageEngine.assetIdFor(cleanRoad)
            val assetExists = uiState.value.assets.any { ChainageEngine.normalizeRoadCode(it.code) == cleanRoad }
            if (!assetExists) {
                sync.saveAssets(
                    listOf(
                        AssetRecord(
                            id = assetId,
                            projectId = proj.id,
                            memberUids = (proj.memberUids + actorUid).distinct(),
                            code = cleanRoad,
                            assetKind = proj.assetKind,
                            targetLengthM = hi.coerceAtLeast(1000L)
                        )
                    )
                )
            }
            sync.saveCompany(
                CompanyRecord(
                    id = "co_${cleanComp.hashCode().and(0xFFFFFF)}",
                    projectId = proj.id,
                    memberUids = (proj.memberUids + actorUid).distinct(),
                    canonicalName = cleanComp
                )
            )
            sync.saveSections(
                listOf(
                    WorkSectionRecord(
                        id = "sec_${UUID.randomUUID().toString().take(10)}",
                        projectId = proj.id,
                        memberUids = (proj.memberUids + actorUid).distinct(),
                        assetId = assetId,
                        assetCode = cleanRoad,
                        companyName = cleanComp,
                        workItemKey = workItemKey,
                        fromM = lo,
                        toM = hi,
                        status = status.key,
                        workDate = today,
                        dedupHash = hash,
                        note = note.ifBlank { null },
                        updatedBy = actorUid
                    )
                )
            )
            _toast.value = "تم تسجيل القطاع ومزامنته تلقائياً"
        }
    }

    fun deleteSection(section: WorkSectionRecord) {
        val proj = uiState.value.activeProject ?: return
        viewModelScope.launch {
            sync.deleteSection(proj.id, section.id)
            _toast.value = "تم حذف القطاع ومزامنته"
        }
    }

    fun resolveOverlap(conflict: OverlapConflict, mode: OverlapResolutionMode) {
        val proj = uiState.value.activeProject ?: return
        viewModelScope.launch {
            when (mode) {
                OverlapResolutionMode.MERGE -> {
                    val merged = conflict.sectionA.copy(
                        fromM = minOf(conflict.sectionA.fromM, conflict.sectionB.fromM),
                        toM = maxOf(conflict.sectionA.toM, conflict.sectionB.toM),
                        note = listOfNotNull(conflict.sectionA.note, conflict.sectionB.note).joinToString(" | ").ifBlank { null },
                        updatedBy = actorUid
                    )
                    sync.saveSections(listOf(merged))
                    sync.deleteSection(proj.id, conflict.sectionB.id)
                }
                OverlapResolutionMode.KEEP_NEWER -> {
                    sync.deleteSection(proj.id, conflict.sectionA.id)
                }
                OverlapResolutionMode.SPLIT -> {
                    val a = conflict.sectionA
                    val b = conflict.sectionB
                    val adjustedA = if (a.fromM < b.fromM) a.copy(toM = b.fromM, updatedBy = actorUid) else a.copy(fromM = b.toM, updatedBy = actorUid)
                    if (adjustedA.toM > adjustedA.fromM) {
                        sync.saveSections(listOf(adjustedA))
                    } else {
                        sync.deleteSection(proj.id, a.id)
                    }
                }
            }
            _toast.value = "تم حل التداخل على ${conflict.assetCode}"
        }
    }

    fun submitInspectionRequest(
        assetCode: String,
        companyName: String,
        workItemKey: String,
        fromStr: String,
        toStr: String,
        notes: String,
        checklistSummary: String,
        photoSummary: String?
    ) {
        val proj = uiState.value.activeProject ?: return
        val fromM = ChainageEngine.parseChainageToMeters(fromStr) ?: 0L
        val toM = ChainageEngine.parseChainageToMeters(toStr) ?: fromM
        val lo = minOf(fromM, toM)
        val hi = maxOf(fromM, toM)
        val cleanRoad = ChainageEngine.normalizeRoadCode(assetCode)
        val cleanComp = ChainageEngine.normalizeCompanyName(companyName)
        val fix = uiState.value.gnssFix

        viewModelScope.launch {
            sync.saveRequests(
                listOf(
                    InspectionRequestRecord(
                        id = "req_${UUID.randomUUID().toString().take(10)}",
                        projectId = proj.id,
                        memberUids = (proj.memberUids + actorUid).distinct(),
                        assetId = ChainageEngine.assetIdFor(cleanRoad),
                        assetCode = cleanRoad,
                        companyName = cleanComp,
                        workItemKey = workItemKey,
                        fromM = lo,
                        toM = hi,
                        status = RequestStatus.PENDING.key,
                        checklistJson = checklistSummary,
                        notes = notes.ifBlank { null },
                        gpsLat = fix.lat.takeIf { it != 0.0 },
                        gpsLng = fix.lng.takeIf { it != 0.0 },
                        photoSummary = photoSummary,
                        requestedBy = actorUid
                    )
                )
            )
            _toast.value = "تم إرسال طلب الفحص الموقعي"
        }
    }

    fun updateRequestStatus(req: InspectionRequestRecord, newStatus: RequestStatus) {
        val proj = uiState.value.activeProject ?: return
        viewModelScope.launch {
            val updated = req.copy(status = newStatus.key, reviewedBy = actorUid)
            sync.saveRequests(listOf(updated))
            if (newStatus == RequestStatus.ACCEPTED && req.toM > req.fromM) {
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val hash = ChainageEngine.computeDedupHash(proj.id, req.companyName, req.assetCode, req.workItemKey, req.fromM, req.toM, today)
                sync.saveSections(
                    listOf(
                        WorkSectionRecord(
                            id = "sec_${hash.take(12)}",
                            projectId = proj.id,
                            memberUids = (proj.memberUids + actorUid).distinct(),
                            assetId = req.assetId.ifBlank { ChainageEngine.assetIdFor(req.assetCode) },
                            assetCode = req.assetCode,
                            companyName = req.companyName,
                            workItemKey = req.workItemKey,
                            fromM = req.fromM,
                            toM = req.toM,
                            status = SectionStatus.DONE.key,
                            workDate = today,
                            dedupHash = hash,
                            note = req.notes,
                            updatedBy = actorUid
                        )
                    )
                )
            }
            _toast.value = "تم تحديث حالة الطلب: ${newStatus.arabicLabel}"
        }
    }

    fun addManualSurveyPoint(pointNo: String, eastStr: String, northStr: String, elevStr: String, code: String) {
        val proj = uiState.value.activeProject ?: return
        val e = eastStr.toDoubleOrNull() ?: return
        val n = northStr.toDoubleOrNull() ?: return
        val z = elevStr.toDoubleOrNull() ?: 0.0
        viewModelScope.launch {
            sync.saveSurveyPoints(
                listOf(
                    SurveyPointRecord(
                        id = "pt_${UUID.randomUUID().toString().take(8)}",
                        projectId = proj.id,
                        memberUids = (proj.memberUids + actorUid).distinct(),
                        pointNo = pointNo.ifBlank { "P-${uiState.value.surveyPoints.size + 1}" },
                        eastX = e,
                        northY = n,
                        elevZ = z,
                        code = code.ifBlank { null },
                        source = "manual"
                    )
                )
            )
            _toast.value = "تم حفظ النقطة المساحية"
        }
    }

    fun askAi(prompt: String) {
        if (prompt.isBlank()) return
        val st = uiState.value
        val s = st.settings
        _aiState.value = _aiState.value.copy(
            loading = true,
            error = null,
            messages = _aiState.value.messages + ("أنت" to prompt)
        )
        viewModelScope.launch {
            val ctx = ProjectAiContextSnapshot(
                activeProject = st.activeProject,
                assets = st.assets,
                sections = st.sections,
                requests = st.requests,
                overlaps = st.overlaps,
                companySummaries = st.companySummaries,
                overallWeightedPercent = st.overallWeightedPercent,
                workItems = st.workItems,
                allProjectsCount = st.projects.size
            )
            val res = aiService.askOrPropose(
                userPrompt = prompt,
                contextSnapshot = ctx,
                customApiKey = s.customGeminiApiKey,
                useCustomKey = s.useCustomApiKey
            )
            res.onSuccess { prop ->
                _aiState.value = _aiState.value.copy(
                    loading = false,
                    proposal = if (prop.actionType != "none") prop else null,
                    messages = _aiState.value.messages + ("المساعد الهندسي" to prop.answerArabic)
                )
            }.onFailure { err ->
                _aiState.value = _aiState.value.copy(
                    loading = false,
                    error = err.localizedMessage ?: "تعذر الاتصال بالمساعد الذكي"
                )
            }
        }
    }

    fun applyAiProposal(proposal: AiActionProposal) {
        when (proposal.actionType) {
            "add_section" -> {
                addOrUpdateSection(
                    assetCode = proposal.assetCode.ifBlank { "SR1" },
                    companyName = proposal.companyName.ifBlank { "عام" },
                    workItemKey = proposal.workItemKey,
                    fromStr = proposal.fromM.toString(),
                    toStr = proposal.toM.toString(),
                    status = SectionStatus.fromKey(proposal.status),
                    note = proposal.note
                )
            }
            "add_request" -> {
                submitInspectionRequest(
                    assetCode = proposal.assetCode.ifBlank { "SR1" },
                    companyName = proposal.companyName.ifBlank { "عام" },
                    workItemKey = proposal.workItemKey,
                    fromStr = proposal.fromM.toString(),
                    toStr = proposal.toM.toString(),
                    notes = proposal.note,
                    checklistSummary = "من المساعد الذكي",
                    photoSummary = null
                )
            }
        }
        _aiState.value = _aiState.value.copy(proposal = null)
    }

    fun dismissAiProposal() {
        _aiState.value = _aiState.value.copy(proposal = null)
    }

    fun generateInviteCode(role: ProjectRole, label: String, scopedCompanyId: String?) {
        val proj = uiState.value.activeProject ?: run {
            _toast.value = "أنشئ مشروعاً أولاً لتوليد أكواد الفريق"
            return
        }
        val code = "${role.key.take(3).uppercase()}-${(1000..9999).random()}"
        viewModelScope.launch {
            val inv = InviteCodeRecord(
                id = code,
                ownerId = actorUid,
                projectId = proj.id,
                projectName = proj.name,
                role = role.key,
                scopedCompanyId = scopedCompanyId?.takeIf { it.isNotBlank() },
                label = label.ifBlank { role.arabicLabel },
                active = true
            )
            sync.saveInviteCode(inv)
            _toast.value = "تم توليد الكود: $code (${role.arabicLabel})"
        }
    }

    fun redeemCloudInviteCode(code: String) {
        if (cloudUid.isNullOrBlank()) {
            _toast.value = "سجّل بحساب Google لتفعيل كود الدعوة السحابي"
            return
        }
        viewModelScope.launch {
            val res = sync.cloudRepo.redeemInviteCode(code, actorDisplayName)
            res.onSuccess { inv ->
                sync.prefs.setActiveProjectId(inv.projectId)
                sync.syncFromCloudToLocal(cloudUid)
                _toast.value = "تم الانضمام للمشروع: ${inv.projectName} بصلاحية ${ProjectRole.fromKey(inv.role).arabicLabel}"
            }.onFailure { err ->
                _toast.value = err.localizedMessage ?: "تعذر تفعيل الكود"
            }
        }
    }

    // --- Settings Controls ---
    fun saveBranding(appTitle: String, office: String, client: String, engineer: String, phone: String) {
        viewModelScope.launch {
            sync.prefs.updateBranding(appTitle, office, client, engineer, phone)
            uiState.value.activeProject?.let { proj ->
                sync.saveProject(
                    proj.copy(
                        consultantName = office,
                        clientName = client,
                        engineerCredit = engineer,
                        contactPhone = phone
                    ),
                    actorDisplayName
                )
            }
            _toast.value = "تم تحديث الهوية وإعدادات المكتب"
        }
    }

    fun setLanguage(lang: com.example.domain.model.AppLanguage) {
        viewModelScope.launch { sync.prefs.setLanguage(lang) }
    }

    fun setDigitPreference(pref: DigitPreference) {
        viewModelScope.launch { sync.prefs.setDigitPreference(pref) }
    }

    fun setCustomGeminiKey(key: String, enabled: Boolean) {
        viewModelScope.launch {
            sync.prefs.setCustomGeminiConfig(key, enabled)
            _toast.value = if (enabled && key.isNotBlank()) "تم تفعيل مفتاح Gemini المخصص" else "تم استخدام الذكاء السحابي المدمج"
        }
    }

    fun setWebhookUrl(url: String) {
        viewModelScope.launch {
            sync.prefs.setWebhookUrl(url)
            _toast.value = "تم حفظ رابط مزامنة الموقع الخارجي"
        }
    }

    fun updateWorkItemWeight(key: String, newWeight: Double) {
        val proj = uiState.value.activeProject ?: return
        val items = uiState.value.workItems.map {
            if (it.key == key) it.copy(weightPercent = newWeight.coerceIn(0.0, 100.0)) else it
        }
        val json = workItemAdapter.toJson(items)
        viewModelScope.launch {
            sync.saveProject(proj.copy(workItemsJson = json, defaultWeightsJson = json), actorDisplayName)
        }
    }

    fun toggleModule(updated: ProjectModulesConfig) {
        val proj = uiState.value.activeProject ?: return
        viewModelScope.launch {
            sync.saveProject(proj.copy(modulesJson = modulesAdapter.toJson(updated)), actorDisplayName)
        }
    }

    // --- GNSS & Exports ---
    fun listBluetoothDevices(): List<Pair<String, String>> = gnssAdapter.listPairedBluetoothDevices()

    fun connectGnssDevice(mac: String) {
        val zone = GeoCoordinateConverter.parseUtmZoneFromEpsg(uiState.value.activeProject?.crsEpsg ?: "EPSG:32636")
        gnssAdapter.connectBluetoothDevice(mac, zone, uiState.value.assets)
    }

    fun toggleGnssSimulation(enabled: Boolean) {
        viewModelScope.launch { sync.prefs.setGnssSimEnabled(enabled) }
        val zone = GeoCoordinateConverter.parseUtmZoneFromEpsg(uiState.value.activeProject?.crsEpsg ?: "EPSG:32636")
        if (enabled) gnssAdapter.startCalibrationSimulation(zone, uiState.value.assets)
        else gnssAdapter.stopAll()
    }

    suspend fun exportKmzFileUri(context: Context, mode: KmzAudienceMode, filterCompany: String?): Uri? =
        withContext(Dispatchers.IO) {
            val st = uiState.value
            val proj = st.activeProject ?: return@withContext null
            val bytes = KmzGenerator.generateKmzBytes(proj, st.assets, st.sections, st.workItems, mode, filterCompany)
            val dir = java.io.File(context.cacheDir, "reports").apply { mkdirs() }
            val file = java.io.File(dir, "SiteProgress_${proj.name.take(18).replace(" ", "_")}.kmz")
            file.writeBytes(bytes)
            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }

    suspend fun exportPdfUri(context: Context, footerNote: String): Uri? = withContext(Dispatchers.IO) {
        val st = uiState.value
        val proj = st.activeProject ?: return@withContext null
        PdfReportExporter.exportExecutivePdf(
            context = context,
            project = proj,
            assets = st.assets,
            summaries = st.companySummaries,
            overallPercent = st.overallWeightedPercent,
            workItems = st.workItems,
            digitPref = st.settings.digitPreference,
            footerNote = footerNote
        )
    }

    fun buildLivePortalHtml(context: Context): String {
        val s = uiState.value.settings
        return WebPortalExporter.buildLiveHtmlPortal(context, s.appTitle, s.officeName, s.clientName, s.engineerCredit)
    }

    suspend fun exportLivePortalHtmlUri(context: Context): Uri = withContext(Dispatchers.IO) {
        val s = uiState.value.settings
        WebPortalExporter.exportHtmlFileUri(context, s.appTitle, s.officeName, s.clientName, s.engineerCredit)
    }

    private fun parseWorkItems(json: String?): List<WorkItemSpec> {
        if (json.isNullOrBlank()) return ChainageEngine.DEFAULT_ROAD_WORK_ITEMS
        return runCatching { workItemAdapter.fromJson(json).orEmpty() }
            .getOrDefault(ChainageEngine.DEFAULT_ROAD_WORK_ITEMS)
            .ifEmpty { ChainageEngine.DEFAULT_ROAD_WORK_ITEMS }
    }

    private fun parseModules(json: String?): ProjectModulesConfig {
        if (json.isNullOrBlank()) return ProjectModulesConfig()
        return runCatching { modulesAdapter.fromJson(json) }.getOrNull() ?: ProjectModulesConfig()
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
        }
        return uri.lastPathSegment ?: "imported_file"
    }

    override fun onCleared() {
        super.onCleared()
        gnssAdapter.stopAll()
    }
}
