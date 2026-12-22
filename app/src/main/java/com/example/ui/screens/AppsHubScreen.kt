package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import kotlinx.coroutines.launch

enum class AppsSubTab {
    APP_CONTROL,
    APK_EXTRACTOR,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsHubScreen(
    selectedTab: AppsSubTab,
    onSelectTab: (AppsSubTab) -> Unit,
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val strings = LocalAppStrings.current
    val tabs = listOf(
        AppsSubTab.APP_CONTROL to strings.appControlTitle,
        AppsSubTab.APK_EXTRACTOR to strings.apkExtractorTitle,
    )
    val pagerState = rememberPagerState(
        initialPage = selectedTab.ordinal,
        pageCount = { tabs.size },
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedTab) {
        if (pagerState.currentPage != selectedTab.ordinal) {
            pagerState.animateScrollToPage(selectedTab.ordinal)
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        val settled = tabs[pagerState.settledPage].first
        if (settled != selectedTab) {
            onSelectTab(settled)
            if (settled == AppsSubTab.APK_EXTRACTOR) {
                viewModel.loadExtractedApks()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = MaterialTheme.colorScheme.background,
            divider = {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
            },
        ) {
            tabs.forEachIndexed { index, (tab, label) ->
                val selected = pagerState.currentPage == index
                Tab(
                    selected = selected,
                    onClick = {
                        onSelectTab(tab)
                        if (tab == AppsSubTab.APK_EXTRACTOR) {
                            viewModel.loadExtractedApks()
                        }
                        scope.launch { pagerState.animateScrollToPage(index) }
                    },
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { page ->
            when (tabs[page].first) {
                AppsSubTab.APP_CONTROL -> AppControlScreen(
                    state = state,
                    onSearchChange = viewModel::setAppSearchQuery,
                    onSortChange = viewModel::setAppSortOrder,
                    onToggleSystemApps = viewModel::setIncludeSystemApps,
                    onRefresh = viewModel::loadAppControlApps,
                    onLaunchApp = viewModel::launchApp,
                    onOpenInfo = viewModel::openAppInfo,
                    onExportApk = viewModel::extractSingleApk,
                    onUninstallApp = viewModel::uninstallApp,
                    onExcludeApp = { app ->
                        viewModel.addExclusion(app.packageName, "PACKAGE", "AppControl")
                    },
                    onForceStopShizuku = viewModel::forceStopAppViaShizuku,
                    onClearCacheShizuku = viewModel::clearAppCacheViaShizuku,
                    onClearDataShizuku = viewModel::clearAppDataViaShizuku,
                    onToggleEnabledShizuku = viewModel::toggleAppEnabledViaShizuku,
                )
                AppsSubTab.APK_EXTRACTOR -> ApkExtractorScreen(
                    state = state,
                    onSearchChange = viewModel::setAppSearchQuery,
                    onToggleSystemApps = viewModel::setIncludeSystemApps,
                    onToggleSelectApp = viewModel::toggleAppForExtract,
                    onSelectAllVisible = viewModel::setAllExtractSelected,
                    onExtractSingle = viewModel::extractSingleApk,
                    onExtractSelected = viewModel::extractSelectedApks,
                    onRefreshExtracted = viewModel::loadExtractedApks,
                    onShareExtracted = viewModel::shareExtractedApk,
                    onInstallExtracted = viewModel::installExtractedApk,
                    onDeleteExtracted = viewModel::deleteExtractedApk,
                    onOpenFolder = viewModel::openExtractedApksFolder,
                )
            }
        }
    }
}
