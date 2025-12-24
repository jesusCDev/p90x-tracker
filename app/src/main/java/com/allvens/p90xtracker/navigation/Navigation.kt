package com.allvens.p90xtracker.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.allvens.p90xtracker.data.SettingsManager
import com.allvens.p90xtracker.data.repository.WorkoutRepository
import com.allvens.p90xtracker.ui.screens.calendar.CalendarViewScreen
import com.allvens.p90xtracker.ui.screens.home.HomeScreen
import com.allvens.p90xtracker.ui.screens.planselection.PlanSelectionScreen
import com.allvens.p90xtracker.ui.screens.settings.SettingsScreen

sealed class Screen(val route: String) {
    data object PlanSelection : Screen("plan_selection")
    data object Home : Screen("home")
    data object Journey : Screen("journey")
    data object Settings : Screen("settings")
    data object Workout : Screen("workout/{dayNumber}") {
        fun createRoute(dayNumber: Int) = "workout/$dayNumber"
    }
}

@Composable
fun AppNavigation(
    navController: NavHostController,
    repository: WorkoutRepository,
    settingsManager: SettingsManager,
    hasActivePlan: Boolean
) {
    NavHost(
        navController = navController,
        startDestination = if (hasActivePlan) Screen.Home.route else Screen.PlanSelection.route
    ) {
        composable(Screen.PlanSelection.route) {
            PlanSelectionScreen(
                repository = repository,
                onPlanSelected = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.PlanSelection.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Home.route) {
            HomeScreen(
                repository = repository,
                settingsManager = settingsManager,
                onNavigateToWorkout = { dayNumber ->
                    navController.navigate(Screen.Workout.createRoute(dayNumber))
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onChangePlan = {
                    navController.navigate(Screen.PlanSelection.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                    }
                },
                onNavigateToCalendar = {
                    navController.navigate(Screen.Journey.route)
                }
            )
        }
        
        composable(Screen.Journey.route) {
            CalendarViewScreen(
                repository = repository,
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateToHome = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Home.route) { inclusive = false }
                    }
                }
            )
        }
        
        composable(Screen.Settings.route) {
            SettingsScreen(
                settingsManager = settingsManager,
                repository = repository,
                onBack = { navController.popBackStack() },
                onChangePlan = {
                    navController.navigate(Screen.PlanSelection.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                    }
                }
            )
        }
    }
}
