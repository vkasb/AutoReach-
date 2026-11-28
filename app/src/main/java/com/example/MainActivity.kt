package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.ActiveCampaignBanner
import com.example.ui.components.OutreachTopBar
import com.example.ui.navigation.Routes
import com.example.ui.screens.CampaignsScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.GroupDetailScreen
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.theme.AutoVoiceTheme
import com.example.util.AppStrings
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AutoVoiceTheme {
                AutoVoiceRootApp()
            }
        }
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun AutoVoiceRootApp(
    viewModel: MainViewModel = viewModel()
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val appLang by viewModel.appLang.collectAsStateWithLifecycle()
    val strings = remember(appLang) { AppStrings(appLang) }

    val contactsWithGroups by viewModel.contactsWithGroups.collectAsStateWithLifecycle()
    val groupsWithContacts by viewModel.groupsWithContacts.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val voiceClips by viewModel.voiceClips.collectAsStateWithLifecycle()
    val campaignState by viewModel.campaignState.collectAsStateWithLifecycle()
    val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()

    val deviceContacts by viewModel.deviceContacts.collectAsStateWithLifecycle()
    val isLoadingDeviceContacts by viewModel.isLoadingDeviceContacts.collectAsStateWithLifecycle()
    val parsedSpreadsheet by viewModel.parsedSpreadsheet.collectAsStateWithLifecycle()
    val isParsingSpreadsheet by viewModel.isParsingSpreadsheet.collectAsStateWithLifecycle()

    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordingElapsedSec by viewModel.recordingElapsedSec.collectAsStateWithLifecycle()
    val playingClipId by viewModel.playingClipId.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()

    val selectedCampaignTab by viewModel.selectedCampaignTab.collectAsStateWithLifecycle()
    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val customSelectedContactIds by viewModel.customSelectedContactIds.collectAsStateWithLifecycle()
    val whatsAppQueue by viewModel.whatsAppQueue.collectAsStateWithLifecycle()

    // Observe ON_RESUME to refresh permissions and advance WhatsApp queue automatically
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val bottomTabs = remember(strings) {
        listOf(
            BottomNavTab(Routes.ROUTE_CONTACTS, strings.navContacts, Icons.Filled.Contacts, Icons.Outlined.Contacts),
            BottomNavTab(Routes.ROUTE_GROUPS, strings.navGroups, Icons.Filled.FolderShared, Icons.Outlined.FolderShared),
            BottomNavTab(Routes.ROUTE_CAMPAIGNS, strings.navCampaigns, Icons.Filled.Campaign, Icons.Outlined.Campaign),
            BottomNavTab(Routes.ROUTE_LOGS, strings.navLogs, Icons.Filled.History, Icons.Outlined.History)
        )
    }

    val showBottomBar = currentRoute in setOf(
        Routes.ROUTE_CONTACTS,
        Routes.ROUTE_GROUPS,
        Routes.ROUTE_CAMPAIGNS,
        Routes.ROUTE_LOGS
    )

    val grantedCount = remember(permissionStatuses) {
        permissionStatuses.count { !it.isApplicable || it.isGranted }
    }

    val topTitle = when {
        currentRoute == Routes.ROUTE_PERMISSIONS -> strings.permissionsTitle
        currentRoute?.startsWith("group_detail") == true -> if (strings.isHi) "ग्रुप विवरण" else "Group Details"
        currentRoute == Routes.ROUTE_GROUPS -> strings.navGroups
        currentRoute == Routes.ROUTE_CAMPAIGNS -> strings.navCampaigns
        currentRoute == Routes.ROUTE_LOGS -> strings.navLogs
        else -> strings.appTitle
    }

    Scaffold(
        topBar = {
            OutreachTopBar(
                title = topTitle,
                grantedCount = grantedCount,
                totalPermissions = permissionStatuses.size,
                appLang = appLang,
                showBack = !showBottomBar,
                onBack = { navController.popBackStack() },
                onOpenPermissions = {
                    if (currentRoute != Routes.ROUTE_PERMISSIONS) {
                        navController.navigate(Routes.ROUTE_PERMISSIONS)
                    }
                },
                onToggleLanguage = { viewModel.toggleLanguage() }
            )
        },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_tab_${tab.route}")
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ActiveCampaignBanner(
                state = campaignState,
                onPause = { viewModel.pauseCampaign() },
                onResume = { viewModel.resumeCampaign() },
                onStop = { viewModel.stopCampaign() }
            )

            NavHost(
                navController = navController,
                startDestination = Routes.ROUTE_CONTACTS,
                modifier = Modifier.weight(1f)
            ) {
                composable(Routes.ROUTE_CONTACTS) {
                    ContactsScreen(
                        contactsWithGroups = contactsWithGroups,
                        groupsWithContacts = groupsWithContacts,
                        deviceContacts = deviceContacts,
                        isLoadingDeviceContacts = isLoadingDeviceContacts,
                        parsedSpreadsheet = parsedSpreadsheet,
                        isParsingSpreadsheet = isParsingSpreadsheet,
                        strings = strings,
                        onSaveContact = { id, name, phone, notes, gids, onOk ->
                            viewModel.saveContact(id, name, phone, notes, gids, onOk)
                        },
                        onDeleteContact = { viewModel.deleteContact(it) },
                        onLoadDeviceContacts = { viewModel.loadDevicePhoneContacts() },
                        onImportDeviceContacts = { list, gid, newGrp, onOk ->
                            viewModel.importSelectedDeviceContacts(list, gid, newGrp, onOk)
                        },
                        onParseSpreadsheetUri = { viewModel.parseSpreadsheetUri(it) },
                        onClearSpreadsheet = { viewModel.clearParsedSpreadsheet() },
                        onImportSpreadsheetRows = { n, p, g, notes, dg, ng, onOk ->
                            viewModel.importSpreadsheetRows(n, p, g, notes, dg, ng, onOk)
                        },
                        onDownloadSampleTemplate = { viewModel.downloadSampleCsvTemplate() },
                        onRequestPermissionMessage = { msg -> viewModel.emitMessage(msg) }
                    )
                }

                composable(Routes.ROUTE_GROUPS) {
                    GroupsScreen(
                        groupsWithContacts = groupsWithContacts,
                        strings = strings,
                        onCreateGroup = { name, desc, onOk ->
                            viewModel.createGroup(name, desc) { onOk() }
                        },
                        onRenameGroup = { grp, name, desc, onOk ->
                            viewModel.renameGroup(grp, name, desc, onOk)
                        },
                        onDeleteGroup = { viewModel.deleteGroup(it) },
                        onOpenGroupDetail = { groupId ->
                            navController.navigate(Routes.groupDetail(groupId))
                        },
                        onLaunchGroupCampaign = { groupId, modeTab ->
                            viewModel.launchCampaignForGroup(groupId, modeTab)
                            navController.navigate(Routes.ROUTE_CAMPAIGNS) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                composable(
                    route = Routes.ROUTE_GROUP_DETAIL,
                    arguments = listOf(navArgument("groupId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val groupId = backStackEntry.arguments?.getLong("groupId") ?: -1L
                    val groupDetail by viewModel.observeGroup(groupId).collectAsStateWithLifecycle(null)
                    val allContacts = remember(contactsWithGroups) { contactsWithGroups.map { it.contact } }

                    GroupDetailScreen(
                        groupWithContacts = groupDetail,
                        allContacts = allContacts,
                        onAddContactsToGroup = { gid, cids -> viewModel.addContactsToGroup(gid, cids) },
                        onRemoveContactFromGroup = { gid, cid -> viewModel.removeContactFromGroup(gid, cid) },
                        onLaunchCampaign = { gid, modeTab ->
                            viewModel.launchCampaignForGroup(gid, modeTab)
                            navController.navigate(Routes.ROUTE_CAMPAIGNS) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                composable(Routes.ROUTE_CAMPAIGNS) {
                    val allContacts = remember(contactsWithGroups) { contactsWithGroups.map { it.contact } }
                    CampaignsScreen(
                        selectedTab = selectedCampaignTab,
                        onSelectTab = { viewModel.setCampaignTab(it) },
                        groupsWithContacts = groupsWithContacts,
                        allContacts = allContacts,
                        selectedGroupId = selectedGroupId,
                        customSelectedContactIds = customSelectedContactIds,
                        onSelectGroup = { viewModel.selectTargetGroup(it) },
                        onSetCustomSelectedContacts = { viewModel.setCustomSelectedContacts(it) },
                        voiceClips = voiceClips,
                        selectedClipId = selectedClipId,
                        playingClipId = playingClipId,
                        isRecording = isRecording,
                        recordingElapsedSec = recordingElapsedSec,
                        audioHelper = viewModel.audioHelper,
                        campaignState = campaignState,
                        whatsAppQueue = whatsAppQueue,
                        strings = strings,
                        onStartRecording = { viewModel.startVoiceRecording() },
                        onStopAndSaveRecording = { viewModel.stopAndSaveRecording() },
                        onCancelRecording = { viewModel.cancelRecording() },
                        onImportAudioUri = { viewModel.importAudioFile(it) },
                        onSelectClip = { viewModel.selectClip(it) },
                        onTogglePlayClip = { viewModel.togglePlayClip(it) },
                        onDeleteClip = { viewModel.deleteClip(it) },
                        onStartVoiceCampaign = { a, r, c -> viewModel.startVoiceCallCampaign(a, r, c) },
                        onStartSmsCampaign = { text, delay -> viewModel.startSmsCampaign(text, delay) },
                        onPauseCampaign = { viewModel.pauseCampaign() },
                        onResumeCampaign = { viewModel.resumeCampaign() },
                        onStopCampaign = { viewModel.stopCampaign() },
                        onWhatsAppMessageChange = { viewModel.setWhatsAppMessage(it) },
                        onPickWhatsAppAttachment = { viewModel.pickWhatsAppAttachment(it) },
                        onClearWhatsAppAttachment = { viewModel.clearWhatsAppAttachment() },
                        onSendCurrentWhatsApp = { viewModel.sendCurrentWhatsApp() },
                        onSkipWhatsAppNext = { viewModel.skipWhatsAppNext() },
                        onPreviousWhatsApp = { viewModel.previousWhatsApp() },
                        onResetWhatsAppQueue = { viewModel.resetWhatsAppQueue() },
                        onDismissWhatsAppPrompt = { viewModel.dismissAutoAdvancePrompt() },
                        onRefreshPermissions = { viewModel.refreshPermissions() },
                        onNotify = { viewModel.emitMessage(it) }
                    )
                }

                composable(Routes.ROUTE_LOGS) {
                    LogsScreen(
                        logs = logs,
                        strings = strings,
                        onExportCsv = { viewModel.exportLogsToCsv(it) },
                        onClearLogs = { viewModel.clearAllLogs() }
                    )
                }

                composable(Routes.ROUTE_PERMISSIONS) {
                    PermissionsScreen(
                        statuses = permissionStatuses,
                        strings = strings,
                        onRefreshPermissions = { viewModel.refreshPermissions() }
                    )
                }
            }
        }
    }
}
