package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.ui.components.EfMonogramBadge
import com.example.ui.components.NeonPrimaryButton
import com.example.ui.components.NeonSurfaceCard
import com.example.ui.theme.SpBgPrimary
import com.example.ui.theme.SpError
import com.example.ui.theme.SpErrorContainer
import com.example.ui.theme.SpPurpleDim
import com.example.ui.theme.SpPurpleGlow
import com.example.ui.theme.SpPurplePrimary
import com.example.ui.theme.SpSuccess
import com.example.ui.theme.SpTextSecondary

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                isCheckingSession = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingSession = false
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SpPurpleDim.copy(alpha = 0.28f), SpBgPrimary, SpBgPrimary)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("auth_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            EfMonogramBadge(size = 86.dp)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "SmartPrice by EF",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Интеллектуальный поиск товаров, честное сравнение цен, история стоимости и анализ отзывов с помощью AI.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = SpTextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            NeonSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                glow = true
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AuthFeatureRow(
                        icon = Icons.Outlined.CompareArrows,
                        title = "Честное сравнение магазинов",
                        subtitle = "DNS, Эльдорадо, М.Видео, Ozon, Wildberries и Яндекс Маркет — без вымышленных цен"
                    )
                    AuthFeatureRow(
                        icon = Icons.Outlined.AutoAwesome,
                        title = "SmartPrice AI",
                        subtitle = "Подбор под бюджет, сравнение моделей и отделение реальных отзывов от выводов AI"
                    )
                    AuthFeatureRow(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "Защищённый вход и роли",
                        subtitle = "Вход через Google с проверкой прав пользователя и администратора на сервере"
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SpErrorContainer,
                    border = BorderStroke(1.dp, SpError.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            if (isCheckingSession || isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    CircularProgressIndicator(
                        color = SpPurpleGlow,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = if (isCheckingSession) "Проверка сохранённой сессии..." else "Выполняется вход через Google...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpTextSecondary
                    )
                }
            }

            NeonPrimaryButton(
                text = "Войти через Google",
                enabled = !isLoading && !isCheckingSession,
                icon = Icons.Outlined.VerifiedUser,
                onClick = {
                    errorMessage = null
                    isLoading = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        onAuthCancelled = {
                            isLoading = false
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("google_sign_in_button")
            )

            Text(
                text = "Вход и регистрация выполняются автоматически через Google Identity (без хранения паролей). Сессия сохраняется на устройстве. Восстановление доступа управляется аккаунтом Google.",
                style = MaterialTheme.typography.bodySmall,
                color = SpTextSecondary.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Права администратора проверяются исключительно на сервере Firestore",
                style = MaterialTheme.typography.labelSmall,
                color = SpSuccess.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SpPurplePrimary.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, SpPurpleGlow.copy(alpha = 0.25f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SpPurpleGlow,
                modifier = Modifier
                    .padding(8.dp)
                    .size(20.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SpTextSecondary
            )
        }
    }
}
