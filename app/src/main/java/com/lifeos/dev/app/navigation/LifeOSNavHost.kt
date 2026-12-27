package com.lifeos.dev.app.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lifeos.dev.core.common.EmptyState
import com.lifeos.dev.feature.assistant.AssistantScreen
import com.lifeos.dev.feature.automation.AutomationScreen
import com.lifeos.dev.feature.dashboard.DashboardScreen
import com.lifeos.dev.feature.devops.DevOpsScreen
import com.lifeos.dev.feature.knowledge.KnowledgeScreen
import com.lifeos.dev.feature.monitoring.MonitoringScreen
import com.lifeos.dev.feature.music.MusicScreen
import com.lifeos.dev.feature.notes.NoteEditorScreen
import com.lifeos.dev.feature.notes.NotesScreen
import com.lifeos.dev.feature.reminders.RemindersScreen
import com.lifeos.dev.feature.settings.SettingsScreen
import com.lifeos.dev.feature.tasks.TasksScreen
import com.lifeos.dev.feature.tv.TvScreen

private const val EDITOR_ROUTE = "notes/edit?id={id}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeOSNavHost() {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val current = Destination.entries.firstOrNull { it.route == entry?.destination?.route }
        ?: Destination.DASHBOARD
    val editing = entry?.destination?.route == EDITOR_ROUTE
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (editing) "Note" else current.title) },
                navigationIcon = {
                    if (editing || current != Destination.DASHBOARD) {
                        // Goes through the back dispatcher so the editor can warn about unsaved text
                        TextButton(onClick = {
                            if (navController.previousBackStackEntry != null) back?.onBackPressed()
                        }) { Text("Back") }
                    }
                }
            )
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.DASHBOARD.route,
            modifier = Modifier.padding(padding)
        ) {
            Destination.entries.forEach { destination ->
                composable(destination.route) {
                    if (destination == Destination.DASHBOARD) {
                        DashboardScreen(onOpen = { target ->
                            navController.navigate(target.route) { launchSingleTop = true }
                        })
                    } else if (destination == Destination.NOTES) {
                        NotesScreen(onOpen = { id ->
                            val route = if (id == null) "notes/edit" else "notes/edit?id=$id"
                            navController.navigate(route) { launchSingleTop = true }
                        })
                    } else if (destination == Destination.TASKS) {
                        TasksScreen()
                    } else if (destination == Destination.REMINDERS) {
                        RemindersScreen()
                    } else if (destination == Destination.KNOWLEDGE) {
                        KnowledgeScreen()
                    } else if (destination == Destination.ASSISTANT) {
                        AssistantScreen()
                    } else if (destination == Destination.SETTINGS) {
                        SettingsScreen()
                    } else if (destination == Destination.AUTOMATION) {
                        AutomationScreen()
                    } else if (destination == Destination.DEVOPS) {
                        DevOpsScreen()
                    } else if (destination == Destination.MONITORING) {
                        MonitoringScreen()
                    } else if (destination == Destination.MUSIC) {
                        MusicScreen()
                    } else if (destination == Destination.TV) {
                        TvScreen()
                    } else {
                        EmptyState("${destination.title} is not built yet.")
                    }
                }
            }
            composable(
                EDITOR_ROUTE,
                arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true })
            ) { backStackEntry ->
                NoteEditorScreen(
                    id = backStackEntry.arguments?.getString("id"),
                    onDone = { navController.popBackStack(Destination.NOTES.route, inclusive = false) }
                )
            }
        }
    }
}
