package com.guildgain.app.ui.navigation

import com.guildgain.app.ui.components.LocalBottomBarInset
import androidx.compose.runtime.CompositionLocalProvider
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.guildgain.app.core.notifications.NotificationScheduler
import com.guildgain.app.core.notifications.PhoneNotifications
import com.guildgain.app.ui.feed.FeedPostScreen
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.guildgain.app.core.auth.AuthSessionState
import com.guildgain.app.ui.approvals.ApprovalsScreen
import com.guildgain.app.ui.approvals.ApprovalsViewModel
import androidx.navigation.navArgument
import com.guildgain.app.ui.auth.AuthViewModel
import com.guildgain.app.ui.auth.LoginScreen
import com.guildgain.app.ui.auth.OnboardingFlowScreen
import com.guildgain.app.ui.competitions.CompetitionDetailScreen
import com.guildgain.app.ui.competitions.CompetitionsScreen
import com.guildgain.app.ui.competitions.CompetitionsViewModel
import com.guildgain.app.ui.competitions.CreateCompetitionScreen
import com.guildgain.app.ui.components.AppUpdateDialog
import com.guildgain.app.ui.guilds.GuildDetailScreen
import com.guildgain.app.ui.guilds.GuildsScreen
import com.guildgain.app.ui.guilds.GuildsViewModel
import com.guildgain.app.ui.home.HomeScreen
import com.guildgain.app.ui.home.HomeViewModel
import com.guildgain.app.ui.profile.ProfileScreen
import com.guildgain.app.ui.recap.RecapDialog
import com.guildgain.app.ui.recap.RecapViewModel
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.guildgain.app.ui.profile.ProfileViewModel
import com.guildgain.app.ui.settings.SettingsScreen
import com.guildgain.app.ui.settings.SettingsViewModel

private sealed class TabRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Home : TabRoute("home", "Today", Icons.Rounded.Home)
    data object Competitions : TabRoute("competitions", "Compete", Icons.Rounded.EmojiEvents)
    data object Guilds : TabRoute("guilds", "Guilds", Icons.Rounded.Groups)
    data object Profile : TabRoute("profile", "Profile", Icons.Rounded.Person)
}

@Composable
fun GuildGainNavHost(
    pendingInviteCode: String?,
    onInviteConsumed: () -> Unit,
    pendingPostId: String?,
    onPostConsumed: () -> Unit,
    pendingCompetitionId: String?,
    onCompetitionConsumed: () -> Unit,
    pendingRecapGuildId: String?,
    pendingRecapDate: String?,
    onRecapConsumed: () -> Unit,
    pendingApprovalsGuildId: String?,
    onApprovalsConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val authViewModel: AuthViewModel = hiltViewModel()
    val session by authViewModel.sessionState.collectAsState()
    val onboardingCompleted by authViewModel.onboardingCompleted.collectAsState()
    val updateState by authViewModel.updateState.collectAsState()
    val updatePromptVisible by authViewModel.updatePromptVisible.collectAsState()
    val approvalsViewModel: ApprovalsViewModel = hiltViewModel()

    LaunchedEffect(Unit) {
        authViewModel.maybeAutoCheckForUpdates()
    }

    if (updatePromptVisible) {
        AppUpdateDialog(
            state = updateState,
            onDownload = { authViewModel.downloadUpdate(it) },
            onInstall = { authViewModel.installReadyApk() },
            onDismiss = { authViewModel.dismissUpdatePrompt() },
        )
    }

    if (session is AuthSessionState.Unauthenticated) {
        LaunchedEffect(Unit) {
            PhoneNotifications.reset(context)
            approvalsViewModel.clear()
        }
        LoginScreen(viewModel = authViewModel)
        return
    }

    val homeViewModel: HomeViewModel = hiltViewModel()
    val guildsViewModel: GuildsViewModel = hiltViewModel()

    if (!onboardingCompleted) {
        OnboardingFlowScreen(
            homeViewModel = homeViewModel,
            guildsViewModel = guildsViewModel,
            onComplete = { authViewModel.completeOnboarding() },
        )
        return
    }

    val askToNotify = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) NotificationScheduler.checkNow(context) }
    LaunchedEffect(Unit) {
        if (PhoneNotifications.allowed(context)) {
            NotificationScheduler.checkNow(context)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val navController = rememberNavController()
    val competitionsViewModel: CompetitionsViewModel = hiltViewModel()
    val bottomTabs = listOf(TabRoute.Home, TabRoute.Competitions, TabRoute.Guilds, TabRoute.Profile)

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = bottomTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    LaunchedEffect(pendingInviteCode) {
        if (!pendingInviteCode.isNullOrBlank()) {
            guildsViewModel.joinGuild(pendingInviteCode) { guildId ->
                navController.navigate("guild/$guildId")
            }
            onInviteConsumed()
        }
    }

    // Declared before the Scaffold, so wait until the graph inside it exists.
    LaunchedEffect(pendingPostId, navBackStackEntry == null) {
        if (pendingPostId != null && navBackStackEntry != null) {
            navController.navigate("feed/$pendingPostId") { launchSingleTop = true }
            onPostConsumed()
        }
    }

    LaunchedEffect(pendingCompetitionId, navBackStackEntry == null) {
        if (pendingCompetitionId != null && navBackStackEntry != null) {
            navController.navigate("competition/$pendingCompetitionId") { launchSingleTop = true }
            onCompetitionConsumed()
        }
    }

    LaunchedEffect(pendingApprovalsGuildId, navBackStackEntry == null) {
        if (pendingApprovalsGuildId != null && navBackStackEntry != null) {
            navController.navigate("approvals?guildId=$pendingApprovalsGuildId") { launchSingleTop = true }
            onApprovalsConsumed()
        }
    }

    val approvals by approvalsViewModel.state.collectAsState()
    val recapViewModel: RecapViewModel = hiltViewModel()
    val openingSomething by rememberUpdatedState(
        pendingPostId != null || pendingCompetitionId != null || pendingRecapGuildId != null ||
            pendingApprovalsGuildId != null,
    )
    val lifecycleOwner = LocalLifecycleOwner.current
    // Every return to the app, not only a fresh start: it can sit in memory overnight.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (!openingSomething) recapViewModel.openIfDue()
        }
    }
    LaunchedEffect(pendingRecapGuildId) {
        if (pendingRecapGuildId != null) {
            recapViewModel.open(pendingRecapGuildId, pendingRecapDate)
            onRecapConsumed()
        }
    }
    // Kept current on every page change and return, so a new request shows without a restart.
    // Not while the recap is up: closing it may have sent entries of its own.
    val recapState by recapViewModel.state.collectAsState()
    LaunchedEffect(lifecycleOwner, currentDestination?.route, recapState.visible) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { approvalsViewModel.refresh() }
    }
    RecapDialog(
        viewModel = recapViewModel,
        onStartToday = {
            navController.navigate(TabRoute.Home.route) {
                popUpTo(navController.graph.findStartDestination().id)
                launchSingleTop = true
            }
        },
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                // A rounded bar that floats clear of the screen edges and the phone's gesture area.
                val systemBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val pill = RoundedCornerShape(percent = 50)
                NavigationBar(
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = systemBar + 8.dp)
                        .shadow(8.dp, pill)
                        .border(1.dp, MaterialTheme.colorScheme.outline, pill)
                        .height(64.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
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
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    modifier = Modifier.size(24.dp),
                                )
                            },
                            label = { Text(tab.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.secondary,
                                selectedTextColor = MaterialTheme.colorScheme.secondary,
                                indicatorColor = Color.Transparent,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        // No bottom padding: pages run behind the floating bar and pad their own lists.
        CompositionLocalProvider(LocalBottomBarInset provides innerPadding.calculateBottomPadding()) {
            NavHost(
                navController = navController,
                startDestination = TabRoute.Home.route,
                // The library's default 700 ms fade made every page's colours look late.
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
            ) {
                composable(TabRoute.Home.route) { entry ->
                    val deletedPostId by entry.savedStateHandle
                        .getStateFlow<String?>("deletedPostId", null)
                        .collectAsState()
                    HomeScreen(
                        deletedPostId = deletedPostId,
                        viewModel = homeViewModel,
                        onCreateCompetition = {
                            competitionsViewModel.selectTemplateForCreate(null)
                            navController.navigate("competition-create")
                        },
                        onOpenCompetition = { id -> navController.navigate("competition/$id") },
                        onOpenGuild = { id -> navController.navigate("guild/$id") },
                        onOpenPost = { id -> navController.navigate("feed/$id") },
                        waitingForMyVote = approvals.requests.filter { it.needsMyVote },
                        onOpenApprovals = { navController.navigate("approvals") },
                    )
                }

                composable(
                    "approvals?guildId={guildId}",
                    arguments = listOf(navArgument("guildId") { nullable = true }),
                ) { entry ->
                    ApprovalsScreen(
                        viewModel = approvalsViewModel,
                        guildId = entry.arguments?.getString("guildId"),
                        unitSystem = homeViewModel.appSettings.collectAsState().value.unitSystem,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable("feed/{postId}") { entry ->
                    val appSettings by homeViewModel.appSettings.collectAsState()
                    val user by homeViewModel.user.collectAsState()
                    FeedPostScreen(
                        postId = entry.arguments?.getString("postId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onDeleted = { id ->
                            navController.previousBackStackEntry?.savedStateHandle?.set("deletedPostId", id)
                            navController.popBackStack()
                        },
                        currentUserId = user?.id,
                        unitSystem = appSettings.unitSystem,
                    )
                }

                composable(TabRoute.Competitions.route) {
                    CompetitionsScreen(
                        viewModel = competitionsViewModel,
                        unitSystem = homeViewModel.appSettings.collectAsState().value.unitSystem,
                        onOpenCompetition = { id -> navController.navigate("competition/$id") },
                        onCreateCompetition = { navController.navigate("competition-create") },
                    )
                }

                composable("competition-create") {
                    CreateCompetitionScreen(
                        viewModel = competitionsViewModel,
                        onBack = { navController.popBackStack() },
                        onCreated = { id ->
                            homeViewModel.refresh(syncHealth = false)
                            navController.navigate("competition/$id") {
                                popUpTo("competition-create") { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable("competition/{competitionId}") { entry ->
                    val competitionId = entry.arguments?.getString("competitionId") ?: return@composable
                    CompetitionDetailScreen(
                        competitionId = competitionId,
                        viewModel = competitionsViewModel,
                        approvalsViewModel = approvalsViewModel,
                        unitSystem = homeViewModel.appSettings.collectAsState().value.unitSystem,
                        onBack = { navController.popBackStack() },
                        onOpenPost = { id -> navController.navigate("feed/$id") },
                        onDeleted = {
                            homeViewModel.refresh(syncHealth = false)
                            navController.popBackStack()
                        },
                    )
                }

                composable(TabRoute.Guilds.route) {
                    GuildsScreen(
                        viewModel = guildsViewModel,
                        onOpenGuild = { id -> navController.navigate("guild/$id") },
                        onOpenRecap = { id -> recapViewModel.open(id) },
                    )
                }

                composable("guild/{guildId}") { entry ->
                    val guildId = entry.arguments?.getString("guildId") ?: return@composable
                    GuildDetailScreen(
                        guildId = guildId,
                        viewModel = guildsViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenRecap = { recapViewModel.open(guildId) },
                        newApprovals = approvals.requests.count { it.guildId == guildId && it.needsMyVote },
                        onOpenApprovals = { navController.navigate("approvals?guildId=$guildId") },
                        onDeleted = {
                            competitionsViewModel.refreshAll()
                            homeViewModel.refresh(syncHealth = false)
                            navController.popBackStack()
                        },
                    )
                }

                composable(TabRoute.Profile.route) {
                    val profileViewModel: ProfileViewModel = hiltViewModel()
                    ProfileScreen(
                        viewModel = profileViewModel,
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenPost = { id -> navController.navigate("feed/$id") },
                        onOpenCompetition = { id -> navController.navigate("competition/$id") },
                        onOpenRecap = { id, date -> recapViewModel.open(id, date) },
                        onOpenApprovals = { id -> navController.navigate("approvals?guildId=$id") },
                    )
                }

                composable("settings") {
                    val settingsViewModel: SettingsViewModel = hiltViewModel()
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        onBack = { navController.popBackStack() },
                        onSignOut = { authViewModel.signOut() },
                        onSwitchServer = {
                            authViewModel.signOut()
                            authViewModel.changeServer()
                        },
                    )
                }
            }
        }
    }
}
