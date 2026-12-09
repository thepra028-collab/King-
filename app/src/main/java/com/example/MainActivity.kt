package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.StoryboardScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.CineForgeTheme
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.CineForgeViewModel
import com.example.ui.viewmodel.UiEvent

const val ROUTE_STUDIO = "studio"
const val ROUTE_VAULT = "vault"
const val ROUTE_STORYBOARD = "storyboard"
const val ROUTE_PLAYER = "player"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            CineForgeTheme {
                CineForgeApp()
            }
        }
    }
}

@Composable
fun CineForgeApp() {
    val context = LocalContext.current
    val viewModel: CineForgeViewModel = viewModel(
        factory = CineForgeViewModel.provideFactory(context)
    )
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val studioUiState by viewModel.studioUiState.collectAsStateWithLifecycle()
    val activeDraft by viewModel.activeDraft.collectAsStateWithLifecycle()
    val regeneratingSceneId by viewModel.regeneratingSceneId.collectAsStateWithLifecycle()
    val renderUiState by viewModel.renderUiState.collectAsStateWithLifecycle()
    val vaultProjects by viewModel.vaultProjects.collectAsStateWithLifecycle()
    val selectedProject by viewModel.selectedProject.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.NavigateToStoryboard -> {
                    navController.navigate(ROUTE_STORYBOARD)
                }
                is UiEvent.NavigateToPlayer -> {
                    navController.navigate(ROUTE_PLAYER) {
                        popUpTo(ROUTE_STORYBOARD) { inclusive = true }
                    }
                }
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiEvent.ShareVideoIntent -> {
                    runCatching { context.startActivity(event.intent) }
                }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_STUDIO
    val showTopLevelNav = currentRoute == ROUTE_STUDIO || currentRoute == ROUTE_VAULT

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && showTopLevelNav

        Scaffold(
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    CineForgeBottomBar(
                        currentRoute = currentRoute,
                        vaultCount = vaultProjects.size,
                        onSelectRoute = { route ->
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    CineForgeNavRail(
                        currentRoute = currentRoute,
                        vaultCount = vaultProjects.size,
                        onSelectRoute = { route ->
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_STUDIO,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_STUDIO) {
                        StudioScreen(
                            formState = formState,
                            studioUiState = studioUiState,
                            isLiveAiEnabled = viewModel.isLiveAiEnabled,
                            onPromptChange = viewModel::updatePrompt,
                            onSelectStyle = viewModel::selectStyle,
                            onSelectAspectRatio = viewModel::selectAspectRatio,
                            onSceneCountChange = viewModel::updateSceneCount,
                            onSelectLanguage = viewModel::selectLanguage,
                            onToggleVoiceover = viewModel::toggleVoiceover,
                            onToggleCaptions = viewModel::toggleCaptions,
                            onToggleMotion = viewModel::toggleMotion,
                            onGenerateStoryboard = viewModel::generateStoryboard,
                            onDismissError = viewModel::clearStudioError
                        )
                    }

                    composable(ROUTE_VAULT) {
                        VaultScreen(
                            projects = vaultProjects,
                            onOpenPlayer = viewModel::openProjectInPlayer,
                            onSaveToGallery = viewModel::exportProjectToGallery,
                            onShare = viewModel::shareProject,
                            onDelete = viewModel::deleteProject,
                            onGoToStudio = {
                                navController.navigate(ROUTE_STUDIO) {
                                    popUpTo(navController.graph.findStartDestination().id)
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(ROUTE_STORYBOARD) {
                        StoryboardScreen(
                            draft = activeDraft,
                            regeneratingSceneId = regeneratingSceneId,
                            renderUiState = renderUiState,
                            onBack = { navController.popBackStack() },
                            onTitleChange = viewModel::updateDraftTitle,
                            onNarrationChange = viewModel::updateSceneNarration,
                            onCaptionChange = viewModel::updateSceneCaption,
                            onMotionChange = viewModel::updateSceneMotion,
                            onDurationChange = viewModel::updateSceneDuration,
                            onRegenerateScene = viewModel::regenerateSceneVisual,
                            onRemoveScene = viewModel::removeScene,
                            onAddScene = viewModel::addExtraScene,
                            onRenderMp4 = viewModel::renderDraftToMp4,
                            onResetRenderError = viewModel::resetRenderState
                        )
                    }

                    composable(ROUTE_PLAYER) {
                        PlayerScreen(
                            project = selectedProject,
                            onBack = {
                                viewModel.resetRenderState()
                                navController.navigate(ROUTE_VAULT) {
                                    popUpTo(ROUTE_STUDIO)
                                    launchSingleTop = true
                                }
                            },
                            onSaveToGallery = viewModel::exportProjectToGallery,
                            onShare = viewModel::shareProject,
                            onRemix = { proj ->
                                viewModel.remixProjectInStudio(proj)
                                navController.navigate(ROUTE_STUDIO) {
                                    popUpTo(ROUTE_STUDIO) { inclusive = true }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CineForgeBottomBar(
    currentRoute: String,
    vaultCount: Int,
    onSelectRoute: (String) -> Unit
) {
    NavigationBar(
        containerColor = StudioSurface,
        windowInsets = WindowInsets.navigationBars
    ) {
        NavigationBarItem(
            selected = currentRoute == ROUTE_STUDIO,
            onClick = { onSelectRoute(ROUTE_STUDIO) },
            modifier = Modifier.testTag("nav_studio_tab"),
            icon = {
                Icon(
                    imageVector = if (currentRoute == ROUTE_STUDIO) Icons.Rounded.Videocam else Icons.Outlined.Videocam,
                    contentDescription = stringResource(R.string.nav_studio)
                )
            },
            label = { Text(stringResource(R.string.nav_studio)) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CinemaGold,
                selectedTextColor = CinemaGold,
                indicatorColor = CinemaAmber.copy(alpha = 0.22f),
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary
            )
        )
        NavigationBarItem(
            selected = currentRoute == ROUTE_VAULT,
            onClick = { onSelectRoute(ROUTE_VAULT) },
            modifier = Modifier.testTag("nav_vault_tab"),
            icon = {
                BadgedBox(
                    badge = {
                        if (vaultCount > 0) {
                            Badge(
                                containerColor = CinemaAmber,
                                contentColor = ObsidianBg
                            ) {
                                Text(vaultCount.toString())
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (currentRoute == ROUTE_VAULT) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary,
                        contentDescription = stringResource(R.string.nav_vault)
                    )
                }
            },
            label = { Text(stringResource(R.string.nav_vault)) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CinemaGold,
                selectedTextColor = CinemaGold,
                indicatorColor = CinemaAmber.copy(alpha = 0.22f),
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary
            )
        )
    }
}

@Composable
private fun CineForgeNavRail(
    currentRoute: String,
    vaultCount: Int,
    onSelectRoute: (String) -> Unit
) {
    NavigationRail(
        containerColor = StudioSurface
    ) {
        NavigationRailItem(
            selected = currentRoute == ROUTE_STUDIO,
            onClick = { onSelectRoute(ROUTE_STUDIO) },
            icon = {
                Icon(
                    imageVector = if (currentRoute == ROUTE_STUDIO) Icons.Rounded.Videocam else Icons.Outlined.Videocam,
                    contentDescription = stringResource(R.string.nav_studio)
                )
            },
            label = { Text(stringResource(R.string.nav_studio)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = CinemaGold,
                selectedTextColor = CinemaGold,
                indicatorColor = CinemaAmber.copy(alpha = 0.22f),
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary
            )
        )
        NavigationRailItem(
            selected = currentRoute == ROUTE_VAULT,
            onClick = { onSelectRoute(ROUTE_VAULT) },
            icon = {
                BadgedBox(
                    badge = {
                        if (vaultCount > 0) {
                            Badge(
                                containerColor = CinemaAmber,
                                contentColor = ObsidianBg
                            ) {
                                Text(vaultCount.toString())
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (currentRoute == ROUTE_VAULT) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary,
                        contentDescription = stringResource(R.string.nav_vault)
                    )
                }
            },
            label = { Text(stringResource(R.string.nav_vault)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = CinemaGold,
                selectedTextColor = CinemaGold,
                indicatorColor = CinemaAmber.copy(alpha = 0.22f),
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary
            )
        )
    }
}
