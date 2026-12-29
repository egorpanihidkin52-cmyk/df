package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.performSignOut
import com.example.data.model.NotificationFrequency
import com.example.data.model.SearchHistoryEntry
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.EfMonogramBadge
import com.example.ui.components.NeonPrimaryButton
import com.example.ui.components.NeonSurfaceCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SpBgPrimary
import com.example.ui.theme.SpError
import com.example.ui.theme.SpErrorContainer
import com.example.ui.theme.SpPurpleGlow
import com.example.ui.theme.SpPurplePrimary
import com.example.ui.theme.SpSurfaceBorder
import com.example.ui.theme.SpSurfaceCard
import com.example.ui.theme.SpTextSecondary

@Composable
fun ProfileScreen(
    displayNameFallback: String,
    emailFallback: String,
    profileState: UiState<UserProfile?>,
    searchHistoryState: UiState<List<SearchHistoryEntry>>,
    favoritesCount: Int,
    isAdmin: Boolean,
    onUpdateSettings: (Boolean, Boolean, Boolean, String, Boolean, Boolean) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenStores: () -> Unit,
    onOpenAdmin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = CredentialManager.create(context)

    val profile = (profileState as? UiState.Success)?.data
    val history = (searchHistoryState as? UiState.Success)?.data.orEmpty()

    val priceDrop = profile?.priceDropAlerts ?: true
    val newOffer = profile?.newOfferAlerts ?: true
    val recAlerts = profile?.recommendationAlerts ?: true
    val freq = profile?.notificationFrequency ?: "daily"
    val saveHistory = profile?.saveSearchHistory ?: true
    val shareDiagnostics = profile?.shareUsageDiagnostics ?: false

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SpBgPrimary)
            .testTag("profile_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Личный кабинет", style = MaterialTheme.typography.headlineMedium, color = Color.White)
        }

        // User card
        item {
            NeonSurfaceCard(glow = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    EfMonogramBadge(size = 58.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = profile?.displayName?.ifBlank { displayNameFallback } ?: displayNameFallback,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = profile?.email?.ifBlank { emailFallback } ?: emailFallback,
                            style = MaterialTheme.typography.bodySmall,
                            color = SpTextSecondary
                        )
                        StatusPill(
                            label = if (isAdmin) "Администратор" else "Пользователь",
                            isSuccess = isAdmin
                        )
                    }
                }
            }
        }

        // Quick navigation links
        item {
            NeonSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    ProfileNavRow(
                        icon = Icons.Outlined.FavoriteBorder,
                        title = "Избранные товары",
                        subtitle = "Сохранено: $favoritesCount",
                        onClick = onOpenFavorites
                    )
                    HorizontalDivider(color = SpSurfaceBorder)
                    ProfileNavRow(
                        icon = Icons.Outlined.Storefront,
                        title = "Статус магазинов",
                        subtitle = "DNS, Эльдорадо, М.Видео, Ozon, WB, Яндекс Маркет",
                        onClick = onOpenStores
                    )
                    if (isAdmin) {
                        HorizontalDivider(color = SpSurfaceBorder)
                        ProfileNavRow(
                            icon = Icons.Outlined.AdminPanelSettings,
                            title = "Административная панель",
                            subtitle = "Рекомендации, категории, товары, логи",
                            highlight = true,
                            onClick = onOpenAdmin,
                            modifier = Modifier.testTag("open_admin_panel_button")
                        )
                    }
                }
            }
        }

        // Notification settings
        item {
            NeonSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Настройки уведомлений", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    SettingSwitchRow("Снижение цены", priceDrop) {
                        onUpdateSettings(it, newOffer, recAlerts, freq, saveHistory, shareDiagnostics)
                    }
                    SettingSwitchRow("Новые предложения", newOffer) {
                        onUpdateSettings(priceDrop, it, recAlerts, freq, saveHistory, shareDiagnostics)
                    }
                    SettingSwitchRow("Обновления рекомендаций", recAlerts) {
                        onUpdateSettings(priceDrop, newOffer, it, freq, saveHistory, shareDiagnostics)
                    }
                    Text("Частота уведомлений", style = MaterialTheme.typography.labelLarge, color = SpPurpleGlow)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NotificationFrequency.entries.forEach { f ->
                            FilterChip(
                                selected = freq == f.key,
                                onClick = {
                                    onUpdateSettings(priceDrop, newOffer, recAlerts, f.key, saveHistory, shareDiagnostics)
                                },
                                label = { Text(f.labelRu, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SpPurplePrimary,
                                    selectedLabelColor = Color.White,
                                    containerColor = SpSurfaceCard,
                                    labelColor = SpTextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }

        // Privacy settings
        item {
            NeonSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Приватность", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    SettingSwitchRow("Сохранять историю поиска", saveHistory) {
                        onUpdateSettings(priceDrop, newOffer, recAlerts, freq, it, shareDiagnostics)
                    }
                    SettingSwitchRow("Отправлять диагностику ошибок", shareDiagnostics) {
                        onUpdateSettings(priceDrop, newOffer, recAlerts, freq, saveHistory, it)
                    }
                }
            }
        }

        // Search history
        if (history.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.History, null, tint = SpPurpleGlow)
                    Text("История поиска (${history.size})", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
            }
            items(history.take(10), key = { it.id }) { entry ->
                NeonSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.query, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            if (entry.category.isNotBlank()) {
                                Text(entry.category, style = MaterialTheme.typography.labelSmall, color = SpPurpleGlow)
                            }
                        }
                        IconButton(onClick = { onDeleteHistory(entry.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, "Удалить запрос", tint = SpTextSecondary)
                        }
                    }
                }
            }
        }

        // Sign out button
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SpErrorContainer,
                border = BorderStroke(1.dp, SpError.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { performSignOut(credentialManager, scope) }
                    .testTag("sign_out_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 15.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = SpError)
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text("Выйти из аккаунта", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ProfileNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = if (highlight) SpPurpleGlow else Color.White, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (highlight) SpPurpleGlow else Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SpTextSecondary)
        }
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = SpTextSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SpPurplePrimary)
        )
    }
}
