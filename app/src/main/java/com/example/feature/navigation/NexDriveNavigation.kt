package com.example.feature.navigation

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.common.AppContainer
import com.example.domain.FileCategory
import com.example.feature.cloud.CloudScreen
import com.example.feature.cloud.CloudViewModel
import com.example.feature.files.FilesScreen
import com.example.feature.files.FilesViewModel
import com.example.feature.home.HomeScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.search.SearchScreen
import com.example.feature.search.SearchViewModel
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel
import com.example.feature.tools.ToolsScreen
import com.example.feature.tools.ToolsViewModel

object NexDriveRoutes {
  const val ROUTE_HOME = "home"
  const val ROUTE_FILES = "files"
  const val ROUTE_CLOUD = "cloud"
  const val ROUTE_SEARCH = "search"
  const val ROUTE_TOOLS = "tools"
  const val ROUTE_SETTINGS = "settings"
}

enum class TopLevelDestination(
  val route: String,
  @StringRes val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  HOME(NexDriveRoutes.ROUTE_HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
  FILES(NexDriveRoutes.ROUTE_FILES, R.string.nav_files, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
  CLOUD(NexDriveRoutes.ROUTE_CLOUD, R.string.nav_cloud, Icons.Filled.Cloud, Icons.Outlined.CloudQueue, "nav_cloud"),
  SEARCH(NexDriveRoutes.ROUTE_SEARCH, R.string.nav_search, Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
  TOOLS(NexDriveRoutes.ROUTE_TOOLS, R.string.nav_tools, Icons.Filled.Build, Icons.Outlined.Build, "nav_tools"),
}

@Composable
fun NexDriveShell(container: AppContainer) {
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val currentRoute = currentDestination?.route
  val showPrimaryChrome = currentRoute != NexDriveRoutes.ROUTE_SETTINGS

  var pendingFilesCategory by remember { mutableStateOf<FileCategory?>(null) }

  val homeViewModel: HomeViewModel =
    viewModel(
      factory =
        HomeViewModel.Factory(
          container.storageRepository,
          container.cloudRepository,
          container.preferencesRepository,
        ),
    )
  val filesViewModel: FilesViewModel =
    viewModel(
      factory =
        FilesViewModel.Factory(
          container.storageRepository,
          container.preferencesRepository,
          container.cloudRepository,
        ),
    )
  val cloudViewModel: CloudViewModel =
    viewModel(
      factory =
        CloudViewModel.Factory(
          cloudRepository = container.cloudRepository,
          preferencesRepository = container.preferencesRepository,
          storageRepository = container.storageRepository,
          downloadsDirPath = container.storageInspector.workspaceRootDir.resolve("Downloads").absolutePath,
        ),
    )
  val searchViewModel: SearchViewModel =
    viewModel(factory = SearchViewModel.Factory(container.searchRepository, container.storageRepository))
  val toolsViewModel: ToolsViewModel =
    viewModel(
      factory =
        ToolsViewModel.Factory(
          container.storageRepository,
          container.backupRepository,
          container.preferencesRepository,
          container.appSecurityManager,
        ),
    )
  val settingsViewModel: SettingsViewModel =
    viewModel(
      factory =
        SettingsViewModel.Factory(
          container.preferencesRepository,
          container.storageRepository,
          container.diagnosticLogger,
          container.appSecurityManager,
        ),
    )

  fun navigateTopLevel(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(
    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
  ) {
    val isExpandedScreen = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (isExpandedScreen && showPrimaryChrome) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.statusBars),
        ) {
          Spacer(modifier = Modifier.height(16.dp))
          TopLevelDestination.entries.forEach { dest ->
            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
            NavigationRailItem(
              selected = selected,
              onClick = { navigateTopLevel(dest.route) },
              icon = {
                Icon(
                  imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                  contentDescription = stringResource(dest.labelRes),
                )
              },
              label = { Text(stringResource(dest.labelRes), maxLines = 1) },
              modifier = Modifier.testTag(dest.testTag),
            )
          }
        }
      }

      Scaffold(
        modifier = Modifier.weight(1f).fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets =
          if (showPrimaryChrome) WindowInsets.statusBars else WindowInsets(0, 0, 0, 0),
      ) { innerPadding ->
        val bottomFloatingPadding =
          if (!isExpandedScreen && showPrimaryChrome) PaddingValues(bottom = 96.dp)
          else PaddingValues(bottom = 16.dp)

        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          NavHost(
            navController = navController,
            startDestination = NexDriveRoutes.ROUTE_HOME,
            enterTransition = { fadeIn(animationSpec = tween(140)) },
            exitTransition = { fadeOut(animationSpec = tween(140)) },
            popEnterTransition = { fadeIn(animationSpec = tween(140)) },
            popExitTransition = { fadeOut(animationSpec = tween(140)) },
            modifier = Modifier.fillMaxSize(),
          ) {
            composable(NexDriveRoutes.ROUTE_HOME) {
              HomeScreen(
                viewModel = homeViewModel,
                onNavigateSearch = { navigateTopLevel(NexDriveRoutes.ROUTE_SEARCH) },
                onNavigateFiles = { category ->
                  pendingFilesCategory = category
                  navigateTopLevel(NexDriveRoutes.ROUTE_FILES)
                },
                onNavigateCloud = { navigateTopLevel(NexDriveRoutes.ROUTE_CLOUD) },
                onNavigateSettings = { navController.navigate(NexDriveRoutes.ROUTE_SETTINGS) },
                bottomContentPadding = bottomFloatingPadding,
              )
            }
            composable(NexDriveRoutes.ROUTE_FILES) {
              FilesScreen(
                viewModel = filesViewModel,
                initialCategory = pendingFilesCategory,
                onNavigateSettings = { navController.navigate(NexDriveRoutes.ROUTE_SETTINGS) },
                bottomContentPadding = bottomFloatingPadding,
              )
            }
            composable(NexDriveRoutes.ROUTE_CLOUD) {
              CloudScreen(
                viewModel = cloudViewModel,
                onNavigateSettings = { navController.navigate(NexDriveRoutes.ROUTE_SETTINGS) },
                bottomContentPadding = bottomFloatingPadding,
              )
            }
            composable(NexDriveRoutes.ROUTE_SEARCH) {
              SearchScreen(
                viewModel = searchViewModel,
                onNavigateSettings = { navController.navigate(NexDriveRoutes.ROUTE_SETTINGS) },
                bottomContentPadding = bottomFloatingPadding,
              )
            }
            composable(NexDriveRoutes.ROUTE_TOOLS) {
              ToolsScreen(
                viewModel = toolsViewModel,
                onNavigateFiles = { navigateTopLevel(NexDriveRoutes.ROUTE_FILES) },
                onNavigateSettings = { navController.navigate(NexDriveRoutes.ROUTE_SETTINGS) },
                bottomContentPadding = bottomFloatingPadding,
              )
            }
            composable(NexDriveRoutes.ROUTE_SETTINGS) {
              SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = { navController.popBackStack() },
              )
            }
          }

          // Floating Bottom Navigation Bar for handheld screens
          androidx.compose.animation.AnimatedVisibility(
            visible = !isExpandedScreen && showPrimaryChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
          ) {
            FloatingBottomNavBar(
              currentRoute = currentRoute,
              onSelect = ::navigateTopLevel,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FloatingBottomNavBar(
  currentRoute: String?,
  onSelect: (String) -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    shape = RoundedCornerShape(28.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shadowElevation = 8.dp,
    tonalElevation = 4.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TopLevelDestination.entries.forEach { dest ->
        val selected = currentRoute == dest.route
        val bg =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surface
        val contentColor =
          if (selected) MaterialTheme.colorScheme.onPrimary
          else MaterialTheme.colorScheme.onSurfaceVariant

        Column(
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(22.dp))
              .background(bg)
              .clickable { onSelect(dest.route) }
              .padding(vertical = 8.dp, horizontal = 4.dp)
              .testTag(dest.testTag),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
            contentDescription = stringResource(dest.labelRes),
            tint = contentColor,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = stringResource(dest.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
