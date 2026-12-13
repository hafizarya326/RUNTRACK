package com.runtrack.app.core.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.vector.ImageVector
import com.runtrack.app.R

/**
 * Tepat 5 destinasi utama bottom navigation sesuai ATURAN.md Bagian 10.1 & 10.4.
 * Sub-layar (History, Activity Detail, Edit Activity, Summary, Settings) tanpa menambah tab ke-6.
 */
sealed class Screen(
    val route: String,
    @param:StringRes @get:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val isPrimaryAction: Boolean = false
) {
    data object Home : Screen(
        route = "home",
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home
    )

    data object Explore : Screen(
        route = "explore",
        labelRes = R.string.nav_explore,
        selectedIcon = Icons.Rounded.Map,
        unselectedIcon = Icons.Outlined.Map
    )

    data object Run : Screen(
        route = "run",
        labelRes = R.string.nav_run,
        selectedIcon = Icons.AutoMirrored.Rounded.DirectionsRun,
        unselectedIcon = Icons.AutoMirrored.Rounded.DirectionsRun,
        isPrimaryAction = true
    )

    data object Stats : Screen(
        route = "stats",
        labelRes = R.string.nav_stats,
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart
    )

    data object Profile : Screen(
        route = "profile",
        labelRes = R.string.nav_profile,
        selectedIcon = Icons.Rounded.Person,
        unselectedIcon = Icons.Outlined.Person
    )

    companion object {
        const val ARG_RUN_ID = "runId"
        const val ROUTE_HISTORY = "history"
        const val ROUTE_ACTIVITY_DETAIL = "activity_detail/{$ARG_RUN_ID}"
        const val ROUTE_EDIT_ACTIVITY = "edit_activity/{$ARG_RUN_ID}"
        const val ROUTE_SUMMARY = "summary/{$ARG_RUN_ID}"
        const val ROUTE_SHARE_CARD = "share_card/{$ARG_RUN_ID}"
        const val ROUTE_SETTINGS = "settings"

        fun activityDetailRoute(runId: Long): String = "activity_detail/$runId"
        fun editActivityRoute(runId: Long): String = "edit_activity/$runId"
        fun summaryRoute(runId: Long): String = "summary/$runId"
        fun shareCardRoute(runId: Long): String = "share_card/$runId"

        val bottomNavItems: List<Screen> = listOf(Home, Explore, Run, Stats, Profile)
        val topLevelRoutes: Set<String> = bottomNavItems.map { it.route }.toSet()
    }
}
