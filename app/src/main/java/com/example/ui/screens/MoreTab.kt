package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.security.Permissions
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel

@Composable
fun MoreTab(
    state: MainUiState,
    viewModel: MainViewModel,
    onNavigateToChat: () -> Unit,
    onOpenAi: () -> Unit,
    onSignOut: () -> Unit,
    onLinkGoogle: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    val canAccessChat = Permissions.canAccessConsultantChat(state.currentRole, viewModel.actorEmail)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    border = BorderStroke(1.dp, scheme.outline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("مركز الخدمات الإضافية والمزيد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                        if (canAccessChat) {
                            OutlinedButton(
                                onClick = onNavigateToChat,
                                modifier = Modifier.fillMaxWidth().testTag("more_chat_button")
                            ) {
                                Icon(Icons.Rounded.Chat, contentDescription = null, tint = brand.gold)
                                Spacer(Modifier.width(8.dp))
                                Text("محادثة الاستشاريين والفريق الهندسي", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (state.modules.aiEnabled) {
                            OutlinedButton(
                                onClick = onOpenAi,
                                modifier = Modifier.fillMaxWidth().testTag("more_ai_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = brand.subgradeBlue)
                                Spacer(Modifier.width(8.dp))
                                Text("المساعد الذكي (Gemini AI Logic)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                SettingsTab(
                    state = state,
                    viewModel = viewModel,
                    onSignOut = onSignOut,
                    onLinkGoogle = onLinkGoogle
                )
            }
        }
    }
}
