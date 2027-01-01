package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiProviderEngine
import com.example.core.AssistantIntent
import com.example.core.AutoApiDiscoveryEngine
import com.example.core.WorkforceNotifier
import com.example.core.configureAppCheck
import com.example.data.*
import com.example.ui.WorkforceDestination
import com.example.ui.WorkforceViewModel
import com.example.ui.components.AiHeadOverlay
import com.example.ui.components.ErrorBanner
import com.example.ui.primaryBottomDestinations
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent BEFORE UI or ViewModels.
        configureAppCheck(this, intent)
        WorkforceNotifier.ensureChannel(this)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            AIWorkforceTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgCharcoal
                ) {
                    WorkforceRoot()
                }
            }
        }
    }
}

@Composable
private fun WorkforceRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            val context = LocalContext.current
            val vm: WorkforceViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        WorkforceViewModel(
                            repository = WorkforceRepository(context.applicationContext),
                            aiEngine = AiProviderEngine(),
                            appContext = context.applicationContext
                        )
                    }
                }
            )
            WorkforceAppShell(vm = vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkforceAppShell(vm: WorkforceViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var activeDest by remember { mutableStateOf(WorkforceDestination.DASHBOARD) }
    var showClassicConsoles by remember { mutableStateOf(false) }
    var hubInitialSearch by remember { mutableStateOf("") }

    // Back button returns to Dashboard from sub-screens, or back to Spatial Voice Live OS
    BackHandler(enabled = showClassicConsoles) {
        if (activeDest != WorkforceDestination.DASHBOARD) {
            activeDest = WorkforceDestination.DASHBOARD
        } else {
            showClassicConsoles = false
        }
    }

    val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()
    LaunchedEffect(toastMsg) {
        if (!toastMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(toastMsg!!)
            vm.clearToast()
        }
    }

    val agentsState by vm.agentsState.collectAsStateWithLifecycle()
    val teamsState by vm.teamsState.collectAsStateWithLifecycle()
    val projectsState by vm.projectsState.collectAsStateWithLifecycle()
    val filesState by vm.filesState.collectAsStateWithLifecycle()
    val tasksState by vm.tasksState.collectAsStateWithLifecycle()
    val messagesState by vm.messagesState.collectAsStateWithLifecycle()
    val memoriesState by vm.memoriesState.collectAsStateWithLifecycle()
    val workflowsState by vm.workflowsState.collectAsStateWithLifecycle()
    val approvalsState by vm.approvalsState.collectAsStateWithLifecycle()
    val connectorsState by vm.connectorsState.collectAsStateWithLifecycle()
    val providersState by vm.providersState.collectAsStateWithLifecycle()
    val reportsState by vm.reportsState.collectAsStateWithLifecycle()
    val eventsState by vm.eventsState.collectAsStateWithLifecycle()
    val managerState by vm.managerState.collectAsStateWithLifecycle()
    val factoryState by vm.factoryState.collectAsStateWithLifecycle()
    val aiHeadState by vm.aiHeadState.collectAsStateWithLifecycle()

    val agents = (agentsState as? LoadableState.Success)?.data.orEmpty()
    val teams = (teamsState as? LoadableState.Success)?.data.orEmpty()
    val projects = (projectsState as? LoadableState.Success)?.data.orEmpty()
    val files = (filesState as? LoadableState.Success)?.data.orEmpty()
    val tasks = (tasksState as? LoadableState.Success)?.data.orEmpty()
    val messages = (messagesState as? LoadableState.Success)?.data.orEmpty()
    val memories = (memoriesState as? LoadableState.Success)?.data.orEmpty()
    val workflows = (workflowsState as? LoadableState.Success)?.data.orEmpty()
    val approvals = (approvalsState as? LoadableState.Success)?.data.orEmpty()
    val connectors = (connectorsState as? LoadableState.Success)?.data.orEmpty()
    val providers = (providersState as? LoadableState.Success)?.data.orEmpty()
    val reports = (reportsState as? LoadableState.Success)?.data.orEmpty()
    val events = (eventsState as? LoadableState.Success)?.data.orEmpty()

    val pendingApprovalsCount = approvals.count { it.status == ApprovalStatus.PENDING.name }
    val activeAgentsCount = agents.count { it.enabled }
    val queuedTasksCount = tasks.count { it.status == TaskStatus.QUEUED.name || it.status == TaskStatus.PENDING.name }
    val runningTasksCount = tasks.count { it.status == TaskStatus.RUNNING.name }
    val connectedAppsCount = connectors.count { it.status == ConnectorStatus.CONNECTED.name }
    val firstSyncError = listOf(agentsState, tasksState, approvalsState, providersState)
        .filterIsInstance<LoadableState.Error>()
        .firstOrNull()?.message

    val groupedDestinations = remember {
        WorkforceDestination.entries.groupBy { it.section }
    }

    if (!showClassicConsoles) {
        Box(modifier = Modifier.fillMaxSize()) {
            SpatialWorkforceOs(
                aiHeadState = aiHeadState,
                tasks = tasks,
                approvals = approvals,
                connectors = connectors,
                events = events,
                onSendGeminiMessage = vm::sendAiHeadMessage,
                onAutoCreateAgent = vm::autoCreateTestAndRegisterAgent,
                onAutoCreateTeam = vm::autoCreateTeamAndDelegate,
                onRunMeeting = vm::runAgentCoordinationMeeting,
                onRunQueuedTasks = vm::runQueuedTasks,
                onDecideApproval = vm::decideApproval,
                onOpenClassicConsole = { dest ->
                    activeDest = dest
                    showClassicConsoles = true
                },
                onOpenEmailDraft = { body ->
                    val ok = AutoApiDiscoveryEngine.openEmailDraft(context, "", "Draft from AI Workforce", body)
                    vm.notify(if (ok) "Email draft opened." else "No email app available.")
                },
                onOpenCalendarDraft = { title ->
                    val ok = AutoApiDiscoveryEngine.openCalendarEventDraft(context, title.take(60), managerState.objectiveInput, "")
                    vm.notify(if (ok) "Calendar draft opened." else "No calendar app available.")
                },
                onNotify = vm::notify
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.TopCenter)
                    .padding(top = 74.dp, start = 16.dp, end = 16.dp)
            )
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = SurfaceObsidian,
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Text("AI WORKFORCE", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text("One Intelligence. Unlimited Possibilities.", style = MaterialTheme.typography.bodySmall, color = BrandBlueBright)
                    }
                    HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                    groupedDestinations.forEach { (section, items) ->
                        Text(
                            text = section.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                        items.forEach { dest ->
                            NavigationDrawerItem(
                                label = { Text(dest.label, style = MaterialTheme.typography.bodyMedium) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                badge = if (dest == WorkforceDestination.APPROVALS && pendingApprovalsCount > 0) {
                                    { Badge(containerColor = StatusWarning) { Text("$pendingApprovalsCount") } }
                                } else null,
                                selected = activeDest == dest,
                                onClick = {
                                    activeDest = dest
                                    scope.launch { drawerState.close() }
                                },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = BrandBlueDim.copy(alpha = 0.5f),
                                    selectedIconColor = BrandBlueBright,
                                    selectedTextColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                                    .testTag("drawer_${dest.route}")
                            )
                        }
                    }
                }
            }
        }
    ) {
        Scaffold(
            containerColor = BgCharcoal,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(activeDest.label, style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("open_drawer_button")
                        ) {
                            Icon(Icons.Outlined.Menu, contentDescription = "Open navigation menu")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { showClassicConsoles = false },
                            modifier = Modifier.testTag("return_to_spatial_os")
                        ) {
                            Text("Voice Live", color = BrandBlueBright)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = BgVoid,
                        titleContentColor = TextPrimary,
                        navigationIconContentColor = TextPrimary
                    )
                )
            },
            bottomBar = {
                NavigationBar(containerColor = BgVoid, tonalElevation = 0.dp) {
                    primaryBottomDestinations.forEach { dest ->
                        NavigationBarItem(
                            selected = activeDest == dest,
                            onClick = { activeDest = dest },
                            icon = {
                                if (dest == WorkforceDestination.APPROVALS && pendingApprovalsCount > 0) {
                                    BadgedBox(badge = { Badge(containerColor = StatusWarning) { Text("$pendingApprovalsCount") } }) {
                                        Icon(dest.icon, contentDescription = dest.label)
                                    }
                                } else {
                                    Icon(dest.icon, contentDescription = dest.label)
                                }
                            },
                            label = { Text(dest.shortLabel, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BrandBlueBright,
                                selectedTextColor = BrandBlueBright,
                                indicatorColor = BrandBlueDim.copy(alpha = 0.55f),
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextMuted
                            ),
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!firstSyncError.isNullOrBlank()) {
                    ErrorBanner(firstSyncError, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                when (activeDest) {
                    WorkforceDestination.DASHBOARD -> DashboardScreen(
                        agents = agents, projects = projects, tasks = tasks,
                        approvals = approvals, providers = providers, events = events,
                        onNavigate = { activeDest = it }
                    )
                    WorkforceDestination.MANAGER -> ManagerScreen(
                        state = managerState, projects = projects, agents = agents, tasks = tasks,
                        onObjectiveChange = vm::updateObjective,
                        onSelectProject = vm::selectProject,
                        onPlan = vm::planObjective,
                        onRunQueue = vm::runQueuedTasks,
                        onCancelRun = vm::cancelActiveExecution,
                        onRunTask = vm::runTask,
                        onOpenApprovals = { activeDest = WorkforceDestination.APPROVALS },
                        onAssistantIntent = { intent ->
                            when (intent) {
                                is AssistantIntent.OpenConnectHub -> {
                                    hubInitialSearch = intent.searchQuery
                                    activeDest = WorkforceDestination.CONNECT_HUB
                                }
                                AssistantIntent.OpenTokenManager -> activeDest = WorkforceDestination.TOKEN_MANAGER
                                AssistantIntent.OpenSettings -> activeDest = WorkforceDestination.SETTINGS
                                AssistantIntent.OpenWorkflows -> activeDest = WorkforceDestination.WORKFLOWS
                                AssistantIntent.OpenApprovals -> activeDest = WorkforceDestination.APPROVALS
                                AssistantIntent.OpenProjectsFiles -> activeDest = WorkforceDestination.PROJECTS_FILES
                                AssistantIntent.OpenEmailDraft -> {
                                    val ok = AutoApiDiscoveryEngine.openEmailDraft(context, "", "Draft from AI Workforce", managerState.objectiveInput)
                                    vm.notify(if (ok) "Email draft opened." else "No email app available.")
                                }
                                AssistantIntent.OpenCalendarDraft -> {
                                    val ok = AutoApiDiscoveryEngine.openCalendarEventDraft(context, "AI Workforce Event", managerState.objectiveInput, "")
                                    vm.notify(if (ok) "Calendar draft opened." else "No calendar app available.")
                                }
                                is AssistantIntent.ExplainBuildApk -> vm.notify(intent.message)
                                is AssistantIntent.ExplainFeature -> vm.notify(intent.message)
                                is AssistantIntent.SendToManagerAi -> Unit
                            }
                        }
                    )
                    WorkforceDestination.AGENT_LIBRARY -> AgentLibraryScreen(
                        agents = agents, factoryState = factoryState,
                        onGenerateAgent = vm::generateAgentWithFactory,
                        onActivateDraft = vm::saveAgent,
                        onClearFactory = vm::clearFactory,
                        onCloneAgent = vm::cloneAgent,
                        onTestAgent = vm::testAgentIndependently
                    )
                    WorkforceDestination.AGENT_REGISTRY -> AgentRegistryScreen(
                        agents = agents, onSaveAgent = vm::saveAgent,
                        onToggleAgent = vm::toggleAgent, onDeleteAgent = vm::deleteAgent
                    )
                    WorkforceDestination.AGENT_TEAMS -> AgentTeamsScreen(
                        teams = teams, agents = agents,
                        onSaveTeam = vm::saveTeam, onDeleteTeam = vm::deleteTeam
                    )
                    WorkforceDestination.TASK_MANAGER -> TaskManagerScreen(
                        tasks = tasks, agents = agents,
                        onRunTask = vm::runTask, onRunQueue = vm::runQueuedTasks,
                        onCreateTask = vm::createManualTask,
                        onCancelTask = vm::cancelTask, onDeleteTask = vm::deleteTask
                    )
                    WorkforceDestination.COMMUNICATION -> CommunicationScreen(messages = messages)
                    WorkforceDestination.SHARED_MEMORY -> SharedMemoryScreen(
                        memories = memories, onSaveMemory = vm::saveMemory, onDeleteMemory = vm::deleteMemory
                    )
                    WorkforceDestination.WORKFLOWS -> WorkflowsScreen(
                        workflows = workflows, onSaveWorkflow = vm::saveWorkflow,
                        onRunWorkflow = vm::runWorkflowManually, onDeleteWorkflow = vm::deleteWorkflow
                    )
                    WorkforceDestination.MONITOR -> MonitorScreen(
                        agents = agents, tasks = tasks, providers = providers, events = events
                    )
                    WorkforceDestination.APPROVALS -> ApprovalsScreen(
                        approvals = approvals, onDecide = vm::decideApproval
                    )
                    WorkforceDestination.CONNECT_HUB -> ConnectHubScreen(
                        connectors = connectors,
                        initialSearch = hubInitialSearch,
                        onOpenTokenManager = { activeDest = WorkforceDestination.TOKEN_MANAGER },
                        onOpenProjectsFiles = { activeDest = WorkforceDestination.PROJECTS_FILES },
                        onUpdateConnectorStatus = vm::updateConnector,
                        onNotify = vm::notify
                    )
                    WorkforceDestination.CONNECTORS -> ConnectorsScreen(
                        connectors = connectors, agents = agents, onUpdateConnector = vm::updateConnector
                    )
                    WorkforceDestination.TOKEN_MANAGER -> TokenManagerScreen(
                        onOpenSettings = { activeDest = WorkforceDestination.SETTINGS },
                        onNotify = vm::notify
                    )
                    WorkforceDestination.PROJECTS_FILES -> ProjectsFilesScreen(
                        projects = projects, files = files,
                        onCreateProject = vm::createProject, onDeleteProject = vm::deleteProject,
                        onImportFile = { uri, pid -> vm.importFileFromUri(context, uri, pid) },
                        onDeleteFile = vm::deleteFile
                    )
                    WorkforceDestination.REPORTS -> ReportsScreen(
                        reports = reports, onGenerateReport = vm::generateReportFromCurrentState,
                        onExportMarkdown = vm::exportReportMarkdown, onExportCsv = vm::exportTasksCsv,
                        onDeleteReport = vm::deleteReport
                    )
                    WorkforceDestination.PROVIDERS -> ProvidersScreen(
                        providers = providers, onUpdateProvider = vm::updateProvider, onTestProvider = vm::testProvider
                    )
                    WorkforceDestination.SETTINGS -> SettingsScreen(onExportTasksCsv = vm::exportTasksCsv)
                }
            }
        }
    }

        // Persistent JARVIS-style floating AI HEAD accessible over all 18 consoles
        AiHeadOverlay(
            aiHeadState = aiHeadState,
            activeAgentsCount = activeAgentsCount,
            queuedTasksCount = queuedTasksCount,
            runningTasksCount = runningTasksCount,
            pendingApprovalsCount = pendingApprovalsCount,
            connectedAppsCount = connectedAppsCount,
            isQueueExecuting = managerState.isExecutingQueue,
            briefingSummary = vm.buildVoiceBriefingSummary(),
            onSendMessage = vm::sendAiHeadMessage,
            onClearChat = vm::clearAiHeadChat,
            onAutoCreateAgent = vm::autoCreateTestAndRegisterAgent,
            onAutoCreateTeam = vm::autoCreateTeamAndDelegate,
            onRunMeeting = vm::runAgentCoordinationMeeting,
            onPlanAndQueueObjective = vm::planObjective,
            onRunQueuedTasks = vm::runQueuedTasks,
            onNavigate = { activeDest = it },
            onOpenConnectHub = { query ->
                hubInitialSearch = query
                activeDest = WorkforceDestination.CONNECT_HUB
            },
            onOpenEmailDraft = { body ->
                val ok = AutoApiDiscoveryEngine.openEmailDraft(context, "", "Draft from AI Workforce", body)
                vm.notify(if (ok) "Email draft opened." else "No email app available.")
            },
            onOpenCalendarDraft = { title ->
                val ok = AutoApiDiscoveryEngine.openCalendarEventDraft(context, title.take(60), managerState.objectiveInput, "")
                vm.notify(if (ok) "Calendar draft opened." else "No calendar app available.")
            },
            onNotify = vm::notify
        )
    }
}
