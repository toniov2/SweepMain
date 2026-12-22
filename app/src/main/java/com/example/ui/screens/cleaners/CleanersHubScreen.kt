package com.example.ui.screens.cleaners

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

enum class CleanerSubTab {
    CORPSE_FINDER,
    SYSTEM_CLEANER,
    APP_CLEANER,
    DEDUPLICATOR,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanersHubScreen(
    selectedTab: CleanerSubTab,
    onSelectTab: (CleanerSubTab) -> Unit,
    state: MainUiState,
    viewModel: MainViewModel,
    onOpenSetup: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val tabs = listOf(
        CleanerSubTab.CORPSE_FINDER to strings.corpseTabShort,
        CleanerSubTab.SYSTEM_CLEANER to strings.systemTabShort,
        CleanerSubTab.APP_CLEANER to strings.appCleanerTabShort,
        CleanerSubTab.DEDUPLICATOR to strings.dedupTabShort,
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
            tabs.forEachIndexed { index, (tab, title) ->
                val selected = pagerState.currentPage == index
                Tab(
                    selected = selected,
                    onClick = {
                        onSelectTab(tab)
                        scope.launch { pagerState.animateScrollToPage(index) }
                    },
                    text = {
                        Text(
                            text = title,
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
                CleanerSubTab.CORPSE_FINDER -> CorpseFinderTab(
                    state = state,
                    onScan = viewModel::scanCorpseFinder,
                    onToggleItem = viewModel::toggleCorpseSelection,
                    onSelectAll = viewModel::setAllCorpseSelected,
                    onClean = viewModel::cleanCorpseFinder,
                    onExcludePath = { corpse ->
                        viewModel.addExclusion(corpse.packageName, "PACKAGE", "CorpseFinder")
                    },
                    onOpenSetup = onOpenSetup,
                )
                CleanerSubTab.SYSTEM_CLEANER -> SystemCleanerTab(
                    state = state,
                    onScan = viewModel::scanSystemCleaner,
                    onToggleItem = viewModel::toggleSystemItem,
                    onSelectAll = viewModel::setAllSystemSelected,
                    onClean = viewModel::cleanSystemCleaner,
                    onExcludeItem = { item ->
                        viewModel.addExclusion(item.target.displayPath, "PATH", "SystemCleaner")
                    },
                    onToggleBuiltInFilter = viewModel::toggleBuiltInFilter,
                    onAddCustomFilter = viewModel::addCustomFilter,
                    onToggleCustomFilter = viewModel::setCustomFilterEnabled,
                    onDeleteCustomFilter = viewModel::deleteCustomFilter,
                    onOpenSetup = onOpenSetup,
                )
                CleanerSubTab.APP_CLEANER -> AppCleanerTab(
                    state = state,
                    onScan = viewModel::scanAppCleaner,
                    onToggleApp = viewModel::toggleAppCleanerSelection,
                    onSelectAll = viewModel::setAllAppCleanerSelected,
                    onCleanDirect = viewModel::cleanAppCachesDirectly,
                    onCleanViaShizuku = viewModel::cleanAppCachesViaShizuku,
                    onStartAutoClean = viewModel::startAccessibilityCacheClean,
                    onStopAutoClean = viewModel::stopAccessibilityCacheClean,
                    onOpenSetup = onOpenSetup,
                    onOpenAppInfo = viewModel::openAppInfo,
                )
                CleanerSubTab.DEDUPLICATOR -> DeduplicatorTab(
                    state = state,
                    onScan = viewModel::scanDeduplicator,
                    onSetSimilarityMode = viewModel::setDuplicateSimilarityMode,
                    onToggleFile = viewModel::toggleDuplicateFile,
                    onApplyRule = viewModel::applyDuplicateSelectionRule,
                    onSelectAllDuplicates = viewModel::selectAllDuplicatesInClusters,
                    onClean = viewModel::cleanDuplicates,
                    onOpenSetup = onOpenSetup,
                )
            }
        }
    }
}
