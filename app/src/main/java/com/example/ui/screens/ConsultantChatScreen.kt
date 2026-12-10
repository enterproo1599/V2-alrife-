package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.domain.model.ChatMessageRecord
import com.example.domain.security.Permissions
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConsultantChatScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onCreateProject: () -> Unit
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    val listState = rememberLazyListState()

    var textInput by remember { mutableStateOf("") }
    var isRecording by remember { mutableStateOf(false) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var activeAudioFile by remember { mutableStateOf<File?>(null) }

    val canAccess = Permissions.canAccessConsultantChat(state.currentRole, viewModel.actorEmail)
    val canModerate = Permissions.canModerateConsultantChat(state.currentRole, viewModel.actorEmail)

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startAudioRecording(context, { recorder, file ->
                mediaRecorder = recorder
                activeAudioFile = file
                isRecording = true
            }, { err ->
                viewModel.showToast(err)
            })
        } else {
            viewModel.showToast("يرجى منح صلاحية تسجيل الصوت لإرسال رسائل صوتية")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && state.activeProject != null) {
            viewModel.processAndAttachSitePhoto(
                context = context,
                sourceUri = uri,
                parentType = "chat",
                parentId = state.activeProject.id,
                assetCode = "CHAT"
            ) { att ->
                viewModel.sendChatMessage(
                    text = "📷 [صورة ميدانية مرفقة]",
                    imageLocalPath = att.localPath,
                    imageRemoteUrl = att.remoteUrl
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaRecorder?.stop()
                mediaRecorder?.release()
            }
        }
    }

    LaunchedEffect(state.chatMessages.size) {
        if (state.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.chatMessages.size - 1)
        }
    }

    if (!canAccess) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
                modifier = Modifier.padding(24.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("عذراً، محادثة الاستشاريين مخصصة لفريق الإشراف والاستشاريين والمالك.", color = scheme.onErrorContainer, fontWeight = FontWeight.Bold)
                    Text("صلاحية الحساب الحالي: ${state.currentRole.arabicLabel}", color = scheme.onErrorContainer)
                }
            }
        }
        return
    }

    if (state.activeProject == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Button(onClick = onCreateProject) { Text("أنشئ أو اختر مشروعاً لفتح محادثة الفريق") }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = scheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("محادثة الاستشاريين والفريق الهندسي", fontWeight = FontWeight.Bold)
                        Text("تواصل مباشر وموثق للموقع (${state.chatMessages.size} رسالة)", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    OutlinedButton(
                        onClick = { photoPickerLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("صورة")
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.chatMessages, key = { it.id }) { msg ->
                    ChatBubbleItem(
                        msg = msg,
                        isMe = msg.senderUid == viewModel.actorUid || msg.senderUid == "local_field_user",
                        canDelete = canModerate || msg.senderUid == viewModel.actorUid,
                        onDelete = { viewModel.deleteChatMessage(msg.id) }
                    )
                }
            }

            // Input Bar
            Surface(
                color = scheme.surface,
                border = BorderStroke(1.dp, scheme.outline),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (isRecording) {
                                runCatching {
                                    mediaRecorder?.stop()
                                    mediaRecorder?.release()
                                }
                                mediaRecorder = null
                                isRecording = false
                                activeAudioFile?.let { file ->
                                    viewModel.sendChatMessage(
                                        text = "🎤 [تسجيل صوتي ميداني]",
                                        audioLocalPath = file.absolutePath,
                                        audioDurationSec = 5
                                    )
                                }
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    startAudioRecording(context, { rec, file ->
                                        mediaRecorder = rec
                                        activeAudioFile = file
                                        isRecording = true
                                    }, { err ->
                                        viewModel.showToast(err)
                                    })
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .background(if (isRecording) brand.rejectedCrimson else scheme.surfaceVariant, CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "تسجيل صوتي",
                            tint = if (isRecording) Color.White else scheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text(if (isRecording) "جاري التسجيل الصوتي... اضغط للإيقاف والإرسال" else "اكتب رسالة للمهندسين والاستشاري...") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field"),
                        maxLines = 3
                    )

                    IconButton(
                        onClick = {
                            val txt = textInput.trim()
                            if (txt.isNotBlank()) {
                                viewModel.sendChatMessage(text = txt)
                                textInput = ""
                            }
                        },
                        enabled = textInput.isNotBlank() || isRecording,
                        modifier = Modifier
                            .size(48.dp)
                            .background(brand.gold, CircleShape)
                            .testTag("chat_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال", tint = Color(0xFF0F172A))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    msg: ChatMessageRecord,
    isMe: Boolean,
    canDelete: Boolean,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date(msg.createdAtMillis))

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (isMe) scheme.primaryContainer else scheme.surfaceVariant,
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isMe) 14.dp else 2.dp,
                bottomEnd = if (isMe) 2.dp else 14.dp
            ),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${msg.senderName} (${msg.senderRole})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isMe) scheme.onPrimaryContainer else scheme.primary
                    )
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = brand.rejectedCrimson, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (!msg.imageLocalPath.isNullOrBlank() || !msg.imageRemoteUrl.isNullOrBlank()) {
                    val imgModel: Any? = msg.imageLocalPath?.let { File(it).takeIf { f -> f.exists() } } ?: msg.imageRemoteUrl
                    if (imgModel != null) {
                        AsyncImage(
                            model = imgModel,
                            contentDescription = "صورة محادثة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }

                if (!msg.audioLocalPath.isNullOrBlank() || !msg.audioRemoteUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val path = msg.audioLocalPath ?: msg.audioRemoteUrl ?: return@runCatching
                                MediaPlayer().apply {
                                    setDataSource(path)
                                    prepare()
                                    start()
                                    setOnCompletionListener { release() }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = brand.gold)
                        Spacer(Modifier.width(6.dp))
                        Text("تشغيل الصوت (${msg.audioDurationSec}ث)")
                    }
                }

                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isMe) scheme.onPrimaryContainer else scheme.onSurface
                )

                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

private fun startAudioRecording(
    context: Context,
    onStarted: (MediaRecorder, File) -> Unit,
    onError: (String) -> Unit
) {
    runCatching {
        val audioDir = File(context.filesDir, "chat_audio").apply { mkdirs() }
        val audioFile = File(audioDir, "AUD_${System.currentTimeMillis()}.m4a")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(audioFile.absolutePath)
            prepare()
            start()
        }
        onStarted(recorder, audioFile)
    }.onFailure { err ->
        onError("تعذر بدء التسجيل الصوتي: ${err.localizedMessage ?: "خطأ"}")
    }
}
