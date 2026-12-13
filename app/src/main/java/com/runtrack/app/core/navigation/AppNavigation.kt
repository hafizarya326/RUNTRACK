package com.runtrack.app.core.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.runtrack.app.core.theme.RunTrackTheme

private val BottomBarHeight = 68.dp
private val PrimaryActionCircleSize = 38.dp
private val StandardIconSize = 24.dp
private val PrimaryActionIconSize = 22.dp

/**
 * Root navigation shell with 5 locked bottom tabs + sub-screen routes.
 * Accepts screen slots as lambdas so `core` never depends on `feature` (ATURAN.md Bagian 6.1).
 */
@Composable
fun AppNavigation(
    homeContent: @Composable (onStartRun: () -> Unit, onOpenHistory: () -> Unit, onOpenActivity: (Long) -> Unit) -> Unit,
    exploreContent: @Composable (onOpenActivity: (Long) -> Unit) -> Unit,
    runContent: @Composable (onOpenSummary: (Long) -> Unit) -> Unit,
    statsContent: @Composable (onOpenHistory: () -> Unit, onOpenActivity: (Long) -> Unit) -> Unit,
    profileContent: @Composable (onOpenSettings: () -> Unit) -> Unit,
    historyContent: @Composable (onBack: () -> Unit, onOpenActivity: (Long) -> Unit) -> Unit,
    activityDetailContent: @Composable (runId: Long, onBack: () -> Unit, onEdit: (Long) -> Unit, onShareCard: (Long) -> Unit) -> Unit,
    editActivityContent: @Composable (runId: Long, onBack: () -> Unit, onDeleted: () -> Unit) -> Unit,
    summaryContent: @Composable (runId: Long, onDoneToHome: () -> Unit, onShareCard: (Long) -> Unit) -> Unit,
    shareCardContent: @Composable (runId: Long, onBack: () -> Unit) -> Unit,
    settingsContent: @Composable (onBack: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.route in Screen.topLevelRoutes

    val navigateToTopLevel: (Screen) -> Unit = { screen ->
        navController.navigate(screen.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateHomeClearingStack: () -> Unit = {
        navController.navigate(Screen.Home.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                inclusive = false
            }
            launchSingleTop = true
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                RunTrackBottomBar(
                    items = Screen.bottomNavItems,
                    isSelected = { screen ->
                        currentDestination?.hierarchy?.any { it.route == screen.route } == true
                    },
                    onSelect = navigateToTopLevel
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(Screen.Home.route) {
                homeContent(
                    { navigateToTopLevel(Screen.Run) },
                    { navController.navigate(Screen.ROUTE_HISTORY) },
                    { runId -> navController.navigate(Screen.activityDetailRoute(runId)) }
                )
            }
            composable(Screen.Explore.route) {
                exploreContent { runId ->
                    navController.navigate(Screen.activityDetailRoute(runId))
                }
            }
            composable(Screen.Run.route) {
                runContent { runId ->
                    navController.navigate(Screen.summaryRoute(runId)) {
                        launchSingleTop = true
                    }
                }
            }
            composable(Screen.Stats.route) {
                statsContent(
                    { navController.navigate(Screen.ROUTE_HISTORY) },
                    { runId -> navController.navigate(Screen.activityDetailRoute(runId)) }
                )
            }
            composable(Screen.Profile.route) {
                profileContent {
                    navController.navigate(Screen.ROUTE_SETTINGS)
                }
            }
            composable(Screen.ROUTE_HISTORY) {
                historyContent(
                    { navController.popBackStack() },
                    { runId -> navController.navigate(Screen.activityDetailRoute(runId)) }
                )
            }
            composable(
                route = Screen.ROUTE_ACTIVITY_DETAIL,
                arguments = listOf(navArgument(Screen.ARG_RUN_ID) { type = NavType.LongType })
            ) { entry ->
                val runId = entry.arguments?.getLong(Screen.ARG_RUN_ID) ?: -1L
                activityDetailContent(
                    runId,
                    { navController.popBackStack() },
                    { id -> navController.navigate(Screen.editActivityRoute(id)) },
                    { id -> navController.navigate(Screen.shareCardRoute(id)) }
                )
            }
            composable(
                route = Screen.ROUTE_EDIT_ACTIVITY,
                arguments = listOf(navArgument(Screen.ARG_RUN_ID) { type = NavType.LongType })
            ) { entry ->
                val runId = entry.arguments?.getLong(Screen.ARG_RUN_ID) ?: -1L
                editActivityContent(
                    runId,
                    { navController.popBackStack() },
                    {
                        navController.popBackStack(
                            route = Screen.ROUTE_ACTIVITY_DETAIL,
                            inclusive = true
                        )
                    }
                )
            }
            composable(
                route = Screen.ROUTE_SUMMARY,
                arguments = listOf(navArgument(Screen.ARG_RUN_ID) { type = NavType.LongType })
            ) { entry ->
                val runId = entry.arguments?.getLong(Screen.ARG_RUN_ID) ?: -1L
                summaryContent(
                    runId,
                    navigateHomeClearingStack,
                    { id -> navController.navigate(Screen.shareCardRoute(id)) }
                )
            }
            composable(
                route = Screen.ROUTE_SHARE_CARD,
                arguments = listOf(navArgument(Screen.ARG_RUN_ID) { type = NavType.LongType })
            ) { entry ->
                val runId = entry.arguments?.getLong(Screen.ARG_RUN_ID) ?: -1L
                shareCardContent(runId) {
                    navController.popBackStack()
                }
            }
            composable(Screen.ROUTE_SETTINGS) {
                settingsContent {
                    navController.popBackStack()
                }
            }
        }
    }
}

@Composable
private fun RunTrackBottomBar(
    items: List<Screen>,
    isSelected: (Screen) -> Boolean,
    onSelect: (Screen) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BottomBarHeight)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { screen ->
                    val selected = isSelected(screen)
                    BottomNavItem(
                        screen = screen,
                        selected = selected,
                        onClick = { onSelect(screen) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    screen: Screen,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(id = screen.labelRes)
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (screen.isPrimaryAction) {
            val circleColor = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                RunTrackTheme.extendedColors.accentSubtle
            }
            val iconTint = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.primary
            }
            Box(
                modifier = Modifier
                    .size(PrimaryActionCircleSize)
                    .clip(CircleShape)
                    .background(circleColor)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = screen.selectedIcon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(PrimaryActionIconSize)
                )
            }
        } else {
            Icon(
                imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(StandardIconSize)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
