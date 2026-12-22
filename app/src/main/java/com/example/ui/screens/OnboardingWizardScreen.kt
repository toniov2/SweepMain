package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.IconButton
import com.example.ui.components.ExpressiveBrandHeroArt
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphTonalButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import com.example.R
import com.example.data.prefs.AppLanguage
import com.example.domain.model.PermissionStatus
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusPositive
import com.example.ui.theme.StatusSky
import com.example.ui.theme.StatusViolet
import kotlinx.coroutines.launch

@Composable
fun OnboardingWizardScreen(
    status: PermissionStatus,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onGrantAllFiles: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantUsageStats: () -> Unit,
    onGrantAccessibility: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (Uri) -> Unit,
    onFinish: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val step = pagerState.currentPage

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            // Top bar with step indicators & Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { idx ->
                        val width by animateDpAsState(
                            targetValue = if (idx == step) 28.dp else 8.dp,
                            animationSpec = spring(stiffness = 380f),
                            label = "step_dot",
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(
                                    if (idx <= step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                        )
                    }
                }
                TextButton(
                    onClick = onFinish,
                    modifier = Modifier.testTag("onboarding_skip_button"),
                ) {
                    Text(text = strings.onboardingSkip)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Swipeable Pager Step Content
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { activeStep ->
                when (activeStep) {
                    0 -> WelcomeStepContent(
                        currentLanguage = currentLanguage,
                        onLanguageChange = onLanguageChange,
                    )
                    1 -> CorePermissionsStepContent(
                        status = status,
                        onGrantAllFiles = onGrantAllFiles,
                        onGrantOverlay = onGrantOverlay,
                        onGrantUsageStats = onGrantUsageStats,
                        onGrantAccessibility = onGrantAccessibility,
                    )
                    else -> AdvancedShizukuSafStepContent(
                        status = status,
                        onRequestShizuku = onRequestShizuku,
                        onOpenShizukuApp = onOpenShizukuApp,
                        onAddSafFolder = onAddSafFolder,
                        onRemoveSafFolder = onRemoveSafFolder,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom Navigation Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    ExpressiveMorphTonalButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage(step - 1) } },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("onboarding_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.onboardingBack)
                    }
                }
                ExpressiveMorphButton(
                    onClick = {
                        if (step < 2) scope.launch { pagerState.animateScrollToPage(step + 1) } else onFinish()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag(if (step < 2) "onboarding_next_button" else "onboarding_finish_button"),
                ) {
                    Text(
                        text = if (step < 2) strings.onboardingNext else strings.onboardingFinish,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (step < 2) Icons.AutoMirrored.Outlined.ArrowForward else Icons.Outlined.CheckCircle,
                        contentDescription = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeStepContent(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ExpressiveBrandHeroArt(
            title = strings.onboardingWelcomeTitle,
            badgeText = strings.allUnlockedBadge,
        )

        Text(
            text = strings.onboardingWelcomeSubtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Quick Language Switcher
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.languageLabel + ":",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(
                AppLanguage.RU to "Русский",
                AppLanguage.EN to "English",
            ).forEach { (lang, label) ->
                FilterChip(
                    selected = currentLanguage == lang || (currentLanguage == AppLanguage.AUTO &&
                        ((lang == AppLanguage.RU && strings.isRussian) || (lang == AppLanguage.EN && !strings.isRussian))),
                    onClick = { onLanguageChange(lang) },
                    label = { Text(label) },
                )
            }
        }

        FeatureHighlightRow(
            icon = Icons.Outlined.AutoAwesome,
            accent = MaterialTheme.colorScheme.primary,
            title = if (strings.isRussian) "Все модули очистки и разбор фото" else "Full Cleaner Suite & Photo Swipe",
            subtitle = if (strings.isRussian) "Остатки, система, кэш, дубликаты, анализ памяти и свайп-сессии" else "Leftovers, system clean, caches, duplicates, analyzer & photo swipe",
        )
        FeatureHighlightRow(
            icon = Icons.Outlined.Terminal,
            accent = StatusSky,
            title = if (strings.isRussian) "Поддержка Shizuku и автоочистки ACS" else "Shizuku & ACS Cache Automation",
            subtitle = if (strings.isRussian) "Доступ к Android/data, pm trim-caches, остановка и заморозка ПО" else "Android/data scanning, pm trim-caches, force-stop & app freeze",
        )
        FeatureHighlightRow(
            icon = Icons.Outlined.Memory,
            accent = StatusViolet,
            title = if (strings.isRussian) "APK-экстрактор (включая split-APK)" else "APK & Split-APK Extractor",
            subtitle = if (strings.isRussian) "Сохраняйте и делитесь APK или .apks пакетами в один тап" else "Batch export single APKs or .apks bundles to Downloads",
        )
    }
}

@Composable
private fun CorePermissionsStepContent(
    status: PermissionStatus,
    onGrantAllFiles: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantUsageStats: () -> Unit,
    onGrantAccessibility: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val grantedCount = listOf(
        status.hasAllFilesAccess,
        status.hasOverlayAccess,
        status.hasUsageStatsAccess,
        status.hasAccessibilityEnabled,
    ).count { it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.onboardingPermsTitle,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = if (grantedCount == 4) StatusPositive.copy(alpha = 0.2f) else StatusAmber.copy(alpha = 0.2f),
            ) {
                Text(
                    text = "$grantedCount / 4",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (grantedCount == 4) StatusPositive else StatusAmber,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Text(
            text = strings.onboardingPermsSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OnboardingPermissionCard(
            icon = Icons.Outlined.Shield,
            accent = MaterialTheme.colorScheme.primary,
            title = strings.allFilesAccess,
            description = strings.allFilesAccessDesc,
            granted = status.hasAllFilesAccess,
            onAction = onGrantAllFiles,
            testTag = "onboard_all_files_btn",
        )

        OnboardingPermissionCard(
            icon = Icons.Outlined.Layers,
            accent = StatusSky,
            title = strings.overlayAccess,
            description = strings.overlayAccessDesc,
            granted = status.hasOverlayAccess,
            onAction = onGrantOverlay,
            testTag = "onboard_overlay_btn",
        )

        OnboardingPermissionCard(
            icon = Icons.Outlined.Analytics,
            accent = StatusAmber,
            title = strings.usageStatsAccess,
            description = strings.usageStatsAccessDesc,
            granted = status.hasUsageStatsAccess,
            onAction = onGrantUsageStats,
            testTag = "onboard_usage_btn",
        )

        OnboardingPermissionCard(
            icon = Icons.Outlined.AccessibilityNew,
            accent = StatusViolet,
            title = strings.accessibilityAccess,
            description = strings.accessibilityAccessDesc,
            granted = status.hasAccessibilityEnabled,
            onAction = onGrantAccessibility,
            testTag = "onboard_accessibility_btn",
        )
    }
}

@Composable
private fun AdvancedShizukuSafStepContent(
    status: PermissionStatus,
    onRequestShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (Uri) -> Unit,
) {
    val strings = LocalAppStrings.current
    val shizuku = status.shizukuStatus

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = strings.onboardingAdvancedTitle,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = strings.onboardingAdvancedSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Shizuku / Sui / Root Live Card
        val badgeColor = when {
            shizuku.isPrivilegedReady -> StatusPositive
            shizuku.isRunning || shizuku.hasRootBinary -> StatusAmber
            else -> MaterialTheme.colorScheme.secondary
        }
        val statusText = when {
            shizuku.isPrivilegedReady -> "${strings.shizukuReady} • ${
                when {
                    shizuku.isRootMode -> "ROOT"
                    shizuku.isSui -> "Sui"
                    else -> "ADB"
                }
            }"
            shizuku.isRunning -> strings.notGranted
            shizuku.hasRootBinary -> if (strings.isRussian) "Доступен su (Root)" else "Root (su) detected"
            shizuku.isInstalled -> strings.shizukuNotRunning
            else -> strings.shizukuNotInstalled
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(badgeColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = strings.shizukuTitle, style = MaterialTheme.typography.titleMedium)
                        Surface(shape = CircleShape, color = badgeColor.copy(alpha = 0.16f)) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                Text(
                    text = strings.shizukuDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (shizuku.isRunning && !shizuku.isGranted) {
                        Button(
                            onClick = onRequestShizuku,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("onboard_shizuku_request_btn"),
                        ) {
                            Text(strings.shizukuConnect)
                        }
                    }
                    FilledTonalButton(
                        onClick = onOpenShizukuApp,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("onboard_shizuku_open_btn"),
                    ) {
                        Text(
                            text = if (shizuku.isInstalled) strings.shizukuOpenApp else "shizuku.rikka.app",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // SAF Folder Picker Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StatusAmber.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = StatusAmber)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.safFolders, style = MaterialTheme.typography.titleMedium)
                        Text(
                            strings.safFoldersDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onAddSafFolder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("onboard_saf_add_btn"),
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.addFolder)
                }
                status.safTreeUris.forEach { uri ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = uri.lastPathSegment?.substringAfterLast(':') ?: uri.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onRemoveSafFolder(uri) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = strings.delete,
                                tint = StatusCoral,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accent)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OnboardingPermissionCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit,
    testTag: String,
) {
    val strings = LocalAppStrings.current
    val stateColor = if (granted) StatusPositive else accent
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (granted) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(stateColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (granted) Icons.Outlined.CheckCircle else icon,
                    contentDescription = null,
                    tint = stateColor,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Surface(
                    shape = CircleShape,
                    color = StatusPositive.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = strings.granted,
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusPositive,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            } else {
                Button(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent.copy(alpha = 0.2f),
                        contentColor = accent,
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(testTag),
                ) {
                    Text(text = strings.grant, maxLines = 1)
                }
            }
        }
    }
}
