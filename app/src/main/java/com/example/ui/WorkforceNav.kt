package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class WorkforceDestination(
    val route: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val section: String
) {
    DASHBOARD("dashboard", "Dashboard", "Home", Icons.Outlined.SpaceDashboard, "Command"),
    MANAGER("manager", "AI Manager", "Manager", Icons.Outlined.AutoAwesome, "Command"),
    AGENT_LIBRARY("agent_library", "Agent Library", "Library", Icons.Outlined.GridView, "Agents"),
    AGENT_REGISTRY("agent_registry", "Agent Registry", "Agents", Icons.Outlined.SmartToy, "Agents"),
    AGENT_TEAMS("agent_teams", "Agent Teams", "Teams", Icons.Outlined.Groups, "Agents"),
    TASK_MANAGER("task_manager", "Task Manager", "Tasks", Icons.Outlined.TaskAlt, "Execution"),
    COMMUNICATION("communication", "Communication Centre", "Comms", Icons.Outlined.Forum, "Execution"),
    SHARED_MEMORY("shared_memory", "Shared Memory", "Memory", Icons.Outlined.Psychology, "Execution"),
    WORKFLOWS("workflows", "Workflow Automation", "Flows", Icons.Outlined.AccountTree, "Execution"),
    MONITOR("monitor", "Execution Monitor", "Monitor", Icons.Outlined.Analytics, "Oversight"),
    APPROVALS("approvals", "Approval Centre", "Approvals", Icons.Outlined.VerifiedUser, "Oversight"),
    CONNECT_HUB("connect_hub", "App Connect Hub", "Connect", Icons.Outlined.AddLink, "Infrastructure"),
    CONNECTORS("connectors", "Tools & Connectors", "Tools", Icons.Outlined.Extension, "Infrastructure"),
    TOKEN_MANAGER("token_manager", "Token Manager", "Tokens", Icons.Outlined.Key, "Infrastructure"),
    PROJECTS_FILES("projects_files", "Projects & Files", "Projects", Icons.Outlined.FolderOpen, "Workspace"),
    REPORTS("reports", "Reports", "Reports", Icons.Outlined.Description, "Workspace"),
    PROVIDERS("providers", "AI Providers", "Providers", Icons.Outlined.Hub, "Infrastructure"),
    SETTINGS("settings", "Settings", "Settings", Icons.Outlined.Settings, "System"),
}

val primaryBottomDestinations = listOf(
    WorkforceDestination.DASHBOARD,
    WorkforceDestination.MANAGER,
    WorkforceDestination.TASK_MANAGER,
    WorkforceDestination.APPROVALS,
    WorkforceDestination.AGENT_REGISTRY
)
