package com.pusula.service.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.hilt.navigation.compose.hiltViewModel
import com.pusula.service.ui.components.AppTopBar
import com.pusula.service.ui.settings.SettingsViewModel
import com.pusula.service.core.SessionManager
import com.pusula.service.core.featureGated
import com.pusula.service.core.featureLabelTr
import com.pusula.service.core.quotaNearOrExceededMessage
import com.pusula.service.ui.admin.AdminDashboardScreen
import com.pusula.service.ui.admin.AdminNotificationsScreen
import com.pusula.service.ui.admin.AdminViewModel
import com.pusula.service.ui.admin.CatalogScreen
import com.pusula.service.ui.finance.FinanceScreen
import com.pusula.service.ui.profile.ProfileScreen
import com.pusula.service.ui.proposal.ProposalScreen
import com.pusula.service.ui.settings.SettingsScreen
import com.pusula.service.ui.customer.CustomerScreen
import com.pusula.service.ui.technician.TicketListScreen
import com.pusula.service.ui.theme.BrandCyan
import com.pusula.service.ui.theme.BrandNavy
import com.pusula.service.ui.theme.Spacing
import java.util.Locale
import kotlinx.coroutines.delay

private val secondaryModuleTabs = setOf("Müşteriler", "Teklifler", "Stok", "Bakım takibi", "Satış")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTopBarActions(selectedTab: String, isAdmin: Boolean, unreadCount: Long, onNotifications: () -> Unit) {
    if (isAdmin) {
        BadgedBox(badge = { if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) } }) {
            IconButton(onClick = onNotifications) { Icon(Icons.Outlined.Notifications, contentDescription = "Bildirimler") }
        }
    }
    if (selectedTab == "Hesap" && isAdmin) {
        val viewModel: SettingsViewModel = hiltViewModel()
        val uiState by viewModel.uiState.collectAsState()
        IconButton(
            onClick = { viewModel.loadSettings(refresh = true) },
            enabled = !uiState.loading && !uiState.refreshing
        ) {
            if (uiState.refreshing) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.Refresh, contentDescription = "Yenile")
            }
        }
    }
}

@Composable
fun MainScreen(
    sessionManager: SessionManager,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    onUpgrade: () -> Unit,
    onOpenTicket: (Long) -> Unit,
    onNavigateFieldRadar: () -> Unit = {},
    onNavigateProfitAnalysis: () -> Unit = {},
    onNavigateCatalog: () -> Unit = {},
    onNavigateServiceQuality: () -> Unit = {}
) {
    val session by sessionManager.state.collectAsState()

    // Token restores before /auth/feature-context — role was empty → wrong tabs + TicketList SIGSEGV race.
    if (session.isAuthenticated && session.role.isBlank()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val adminViewModel: AdminViewModel = hiltViewModel()
    val adminState by adminViewModel.uiState.collectAsState()
    LaunchedEffect(session.isAdmin) {
        while (session.isAdmin) {
            adminViewModel.loadNotificationCount()
            delay(60_000)
        }
    }
    val tabs = remember(session.isAdmin, session.features,session.isReadOnly,session.isTechnician) {
        if (session.isAdmin) {
            listOf(
                MainTab("Özet", Icons.Default.Summarize),
                MainTab("Operasyon", Icons.AutoMirrored.Filled.ListAlt),
                MainTab("Finans", Icons.Default.Analytics, featureKey = "FINANCE_MODULE"),
                MainTab("Hesap", Icons.Default.Settings)
            )
        } else {
            buildList {
                add(MainTab("İşlerim", Icons.AutoMirrored.Filled.ListAlt))
                if(session.isTechnician && session.features["BASIC_INVENTORY"]==true)add(MainTab("Stok",Icons.Default.Inventory2))
                if(session.isTechnician && !session.isReadOnly && session.features["COMMERCIAL_DEVICES"]==true)add(MainTab("Satış",Icons.Default.RequestQuote))
                add(MainTab("Hesap", Icons.Default.Person))
            }
        }
    }
    var selectedTab by remember(session.isAdmin) { mutableStateOf(tabs.first().title) }
    val homeTab = tabs.first().title
    var lastMainTab by remember(session.isAdmin) { mutableStateOf(homeTab) }
    val canGoBack = selectedTab != homeTab
    val goBack: () -> Unit = {
        selectedTab = if (selectedTab in secondaryModuleTabs) lastMainTab else homeTab
    }

    BackHandler(enabled = canGoBack, onBack = goBack)

    LaunchedEffect(selectedTab) {
        if (selectedTab !in secondaryModuleTabs) {
            lastMainTab = selectedTab
        }
    }
    LaunchedEffect(session.isAuthenticated, session.isAdmin, selectedTab) {
        if (session.isAuthenticated && session.isAdmin && selectedTab == "Özet") {
            adminViewModel.loadDashboard(refresh = true)
        }
    }
    var showQuickActions by remember { mutableStateOf(false) }
    var operationRequestedFilter by remember { mutableStateOf<String?>(null) }
    val quickSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var lockedFeatureKey by remember { mutableStateOf<String?>(null) }
    var quotaDialogText by remember { mutableStateOf<String?>(null) }
    var suppressedQuotaReminder by remember { mutableStateOf(false) }

    LaunchedEffect(session.companyId) {
        suppressedQuotaReminder = false
        quotaDialogText = null
    }

    LaunchedEffect(session.quota, suppressedQuotaReminder) {
        if (!suppressedQuotaReminder) {
            session.quota?.let { quotaNearOrExceededMessage(it) }?.let { quotaDialogText = it }
        }
    }
    val quickActions = listOf(
        MainTab("Müşteriler", Icons.Default.Group),
        MainTab("Teklifler", Icons.Default.RequestQuote),
        MainTab("Satış", Icons.Default.RequestQuote,featureKey="COMMERCIAL_DEVICES"),
        MainTab("Bakım takibi", Icons.Default.RequestQuote, featureKey = "SERVICE_TICKETS"),
        MainTab("Stok", Icons.Default.Inventory2, featureKey = "BASIC_INVENTORY"),
        MainTab("Servis Görselleri", Icons.Default.PhotoLibrary)
    ).filter { tab ->
        (tab.title!="Satış" || !session.isReadOnly) && (tab.featureKey == null || (session.features[tab.featureKey] ?: false))
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = selectedTab,
                onBack = if (canGoBack) goBack else null,
                actions = { MainTopBarActions(selectedTab = selectedTab, isAdmin = session.isAdmin,
                    unreadCount = adminState.unreadNotificationCount, onNotifications = {
                        lastMainTab = selectedTab; selectedTab = "Bildirimler"
                    }) }
            )
        },
        bottomBar = {
            BottomAppBar {
                if (session.isAdmin && tabs.size == 4) {
                    val leftTabs = tabs.take(2)
                    val rightTabs = tabs.drop(2)
                    leftTabs.forEach { tab ->
                        val selected = selectedTab == tab.title
                        val tabModifier = if (tab.featureKey != null) {
                            Modifier
                                .weight(1f)
                                .featureGated(
                                    sessionManager = sessionManager,
                                    featureKey = tab.featureKey,
                                    onLockedTap = { lockedFeatureKey = tab.featureKey }
                                )
                        } else {
                            Modifier.weight(1f)
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (canOpenMainModule(tab.featureKey, session.features)) selectedTab = tab.title
                                else lockedFeatureKey = tab.featureKey
                            },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.title,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.title,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = tabModifier
                        )
                    }

                    NavigationBarItem(
                        selected = false,
                        onClick = { showQuickActions = true },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Diğer Modüller",
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Diğer",
                                maxLines = 1,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )

                    rightTabs.forEach { tab ->
                        val selected = selectedTab == tab.title
                        val tabModifier = if (tab.featureKey != null) {
                            Modifier
                                .weight(1f)
                                .featureGated(
                                    sessionManager = sessionManager,
                                    featureKey = tab.featureKey,
                                    onLockedTap = { lockedFeatureKey = tab.featureKey }
                                )
                        } else {
                            Modifier.weight(1f)
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (canOpenMainModule(tab.featureKey, session.features)) selectedTab = tab.title
                                else lockedFeatureKey = tab.featureKey
                            },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.title,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.title,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = tabModifier
                        )
                    }
                } else {
                    tabs.forEach { tab ->
                        val selected = selectedTab == tab.title
                        val tabModifier = if (tab.featureKey != null) {
                            Modifier
                                .weight(1f)
                                .featureGated(
                                    sessionManager = sessionManager,
                                    featureKey = tab.featureKey,
                                    onLockedTap = { lockedFeatureKey = tab.featureKey }
                                )
                        } else {
                            Modifier.weight(1f)
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (canOpenMainModule(tab.featureKey, session.features)) selectedTab = tab.title
                                else lockedFeatureKey = tab.featureKey
                            },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.title,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.title,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = tabModifier
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val trialRemaining = session.trialDaysRemaining
            val isTopPlan =
                session.planType.trim().uppercase(Locale.ROOT) == "PATRON"
            trialRemaining?.let { days ->
                if (!isTopPlan && days in 0..7) {
                    val trialText = if (days == 0) {
                        "Ücretsiz deneme süreniz bugün sona eriyor."
                    } else {
                        "Ücretsiz deneme süreniz $days gün içinde sona erecek."
                    }
                    TrialBanner(message = trialText, onUpgrade = onUpgrade)
                    Spacer(modifier = Modifier.height(Spacing.xs))
                }
            }
            if (session.isReadOnly) {
                ReadOnlyBanner()
                Spacer(modifier = Modifier.height(Spacing.xs))
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    "İşlerim", "Operasyon", "İş Emirleri" -> TicketListScreen(
                        onOpenTicket = onOpenTicket,
                        requestedFilter = operationRequestedFilter,
                        onRequestedFilterApplied = { operationRequestedFilter = null }
                    )
                    "Hesap" -> if (session.isAdmin) {
                        SettingsScreen(
                            sessionManager = sessionManager,
                            onLogout = onLogout,
                            onDeleteAccount = onDeleteAccount,
                            onManagePlan = onUpgrade
                        )
                    } else {
                        ProfileScreen(
                            sessionManager = sessionManager,
                            onLogout = onLogout,
                            onDeleteAccount = onDeleteAccount
                        )
                    }
                    "Özet" -> if (session.isAdmin) {
                        AdminDashboardScreen(
                            onLogout = onLogout,
                            onOpenRadar = onNavigateFieldRadar,
                            onOpenOperationFilter = { filter ->
                                selectedTab = "Operasyon"
                                operationRequestedFilter = filter
                            },
                            viewModel = adminViewModel,
                            embedded = true
                        )
                    } else {
                        PlaceholderPanel(title = selectedTab)
                    }
                    "Bildirimler" -> if (session.isAdmin) {
                        AdminNotificationsScreen(viewModel = adminViewModel, onOpenTicket = onOpenTicket)
                    } else PlaceholderPanel(title = selectedTab)
                    "Finans" -> if (session.isAdmin) {
                        FinanceScreen()
                    } else {
                        PlaceholderPanel(title = selectedTab)
                    }
                    "Müşteriler" -> if (session.isAdmin) {
                        CustomerScreen()
                    } else {
                        PlaceholderPanel(title = selectedTab)
                    }
                    "Bakım takibi" -> if(session.isAdmin) com.pusula.service.ui.maintenance.Office(session.isReadOnly) else PlaceholderPanel(title=selectedTab)
                    "Teklifler" -> if (session.isAdmin) {
                        ProposalScreen()
                    } else {
                        PlaceholderPanel(title = selectedTab)
                    }
                    "Satış" -> com.pusula.service.ui.proposal.SaleEntry()
                    "Stok" -> if (session.isAdmin) {
                        CatalogScreen(viewModel = adminViewModel)
                    } else if(session.isTechnician && session.features["BASIC_INVENTORY"]==true) com.pusula.service.ui.proposal.FieldStock()
                    else -> PlaceholderPanel(title = selectedTab)
                }
            }
        }
    }

    lockedFeatureKey?.let { featureKey ->
        AlertDialog(
            onDismissRequest = { lockedFeatureKey = null },
            title = { Text("Modül kullanılamıyor") },
            text = {
                Text(
                    "${featureLabelTr(featureKey)} bu paket kapsamında değil. " +
                        "Kullanmak için daha üst bir plana geçebilirsiniz."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        lockedFeatureKey = null
                        onUpgrade()
                    }
                ) { Text("Planları gör") }
            },
            dismissButton = {
                TextButton(onClick = { lockedFeatureKey = null }) { Text("Kapat") }
            }
        )
    }

    quotaDialogText?.let { body ->
        AlertDialog(
            onDismissRequest = {
                quotaDialogText = null
                suppressedQuotaReminder = true
            },
            title = { Text("Paket / kota") },
            text = { Text(body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        quotaDialogText = null
                        suppressedQuotaReminder = true
                        onUpgrade()
                    }
                ) { Text("Paketleri gör") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        quotaDialogText = null
                        suppressedQuotaReminder = true
                    }
                ) { Text("Tamam") }
            }
        )
    }

    if (showQuickActions) {
        ModalBottomSheet(
            onDismissRequest = { showQuickActions = false },
            sheetState = quickSheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = "Diğer Modüller",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Hızlı erişim için bir modül seçin",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                if (quickActions.isEmpty()) {
                    Text("Ek modül bulunmuyor.")
                } else {
                    quickActions.forEach { tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    shape = MaterialTheme.shapes.medium
                                )
                                .clickable {
                                    if (tab.title in secondaryModuleTabs) {
                                        lastMainTab = selectedTab
                                    }
                                    if (tab.title == "Servis Görselleri" && session.isAdmin) {
                                        onNavigateServiceQuality()
                                    } else {
                                        selectedTab = tab.title
                                    }
                                    showQuickActions = false
                                }
                                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Icon(tab.icon, contentDescription = tab.title, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tab.title, style = MaterialTheme.typography.bodyLarge)
                                Text("Modülü aç", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { showQuickActions = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Kapat")
                }
            }
        }
    }
}

@Composable
private fun TrialBanner(message: String, onUpgrade: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandCyan.copy(alpha = 0.08f))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            modifier = Modifier.weight(1f),
            color = BrandNavy,
            style = MaterialTheme.typography.bodyMedium
        )
        Button(
            onClick = onUpgrade,
            colors = ButtonDefaults.buttonColors(
                containerColor = BrandCyan,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text("Yükselt")
        }
    }
}

@Composable
internal fun ReadOnlyBanner() {
    Text(
        text = "Hesabınız yalnızca görüntüleme modunda.",
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        color = MaterialTheme.colorScheme.onErrorContainer,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun PlaceholderPanel(title: String) {
    Box(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "$title ekranı hazırlanıyor",
            modifier = Modifier.padding(16.dp)
        )
    }
}

private data class MainTab(
    val title: String,
    val icon: ImageVector,
    val featureKey: String? = null
)
