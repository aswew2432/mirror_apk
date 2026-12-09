package com.mirrorstore.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mirrorstore.app.R
import com.mirrorstore.app.domain.model.AppSummary
import com.mirrorstore.app.domain.model.StoreContentType
import com.mirrorstore.app.ui.screens.detail.AppDetailScreen
import com.mirrorstore.app.ui.screens.home.HomeScreen
import com.mirrorstore.app.ui.screens.library.LibraryScreen
import com.mirrorstore.app.ui.screens.search.SearchScreen
import com.mirrorstore.app.ui.screens.settings.SettingsScreen

enum class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    APPS("apps", R.string.nav_apps, Icons.Filled.Apps, Icons.Outlined.Apps),
    GAMES("games", R.string.nav_games, Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports),
    SEARCH("search", R.string.nav_search, Icons.Filled.Search, Icons.Outlined.Search),
    LIBRARY("library", R.string.nav_library, Icons.Filled.FolderSpecial, Icons.Outlined.FolderSpecial)
}

@Composable
fun MirrorStoreAppShell(
    widthSizeClass: WindowWidthSizeClass,
    initialDeepLinkUrl: String? = null
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var lastSelectedSummary by remember { mutableStateOf<AppSummary?>(null) }

    val useNavigationRail = widthSizeClass != WindowWidthSizeClass.Compact
    val showTopLevelBar = currentRoute in TopLevelDestination.entries.map { it.route }

    val navigateToTopLevel: (TopLevelDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateToDetail: (AppSummary) -> Unit = { summary ->
        lastSelectedSummary = summary
        val encodedUrl = Uri.encode(summary.pageUrl)
        navController.navigate("detail?url=$encodedUrl")
    }

    SharedTransitionLayout {
        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail && showTopLevelBar) {
                NavigationRail {
                    TopLevelDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTopLevel(dest) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) }
                        )
                    }
                }
            }

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useNavigationRail && showTopLevelBar) {
                        NavigationBar {
                            TopLevelDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTopLevel(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = if (!initialDeepLinkUrl.isNullOrBlank()) {
                        "detail?url=${Uri.encode(initialDeepLinkUrl)}"
                    } else {
                        TopLevelDestination.APPS.route
                    },
                    enterTransition = { fadeIn(animationSpec = tween(220)) },
                    exitTransition = { fadeOut(animationSpec = tween(180)) },
                    modifier = Modifier.padding(innerPadding)
                ) {
                    composable(TopLevelDestination.APPS.route) {
                        HomeScreen(
                            contentType = StoreContentType.APPS,
                            onSearchClick = { navigateToTopLevel(TopLevelDestination.SEARCH) },
                            onSettingsClick = { navController.navigate("settings") },
                            onAppClick = navigateToDetail,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@composable
                        )
                    }

                    composable(TopLevelDestination.GAMES.route) {
                        HomeScreen(
                            contentType = StoreContentType.GAMES,
                            onSearchClick = { navigateToTopLevel(TopLevelDestination.SEARCH) },
                            onSettingsClick = { navController.navigate("settings") },
                            onAppClick = navigateToDetail,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@composable
                        )
                    }

                    composable(TopLevelDestination.SEARCH.route) {
                        SearchScreen(onAppClick = navigateToDetail)
                    }

                    composable(TopLevelDestination.LIBRARY.route) {
                        LibraryScreen(onOpenAppDetail = navigateToDetail)
                    }

                    composable("settings") {
                        SettingsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(
                        route = "detail?url={url}",
                        arguments = listOf(navArgument("url") { type = NavType.StringType })
                    ) { entry ->
                        val decodedUrl = Uri.decode(entry.arguments?.getString("url").orEmpty())
                        val matchingFallback = lastSelectedSummary?.takeIf { it.pageUrl == decodedUrl }
                        AppDetailScreen(
                            pageUrl = decodedUrl,
                            fallbackSummary = matchingFallback,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navigateToTopLevel(TopLevelDestination.APPS)
                                }
                            },
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@composable
                        )
                    }
                }
            }
        }
    }
}
