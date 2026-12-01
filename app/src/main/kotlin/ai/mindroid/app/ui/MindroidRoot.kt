package ai.mindroid.app.ui

import ai.mindroid.app.feature.activity.ActivityRoute
import ai.mindroid.app.feature.conversation.ConversationRoute
import ai.mindroid.app.feature.history.HistoryRoute
import ai.mindroid.app.feature.home.HomeRoute
import ai.mindroid.app.feature.models.ModelsRoute
import ai.mindroid.app.feature.orblab.OrbLabScreen
import ai.mindroid.app.feature.privacy.PrivacyRoute
import ai.mindroid.app.feature.settings.SettingsRoute
import ai.mindroid.app.navigation.ActivityRoute
import ai.mindroid.app.navigation.ConversationRoute
import ai.mindroid.app.navigation.HistoryRoute
import ai.mindroid.app.navigation.HomeRoute
import ai.mindroid.app.navigation.ModelsRoute
import ai.mindroid.app.navigation.OrbLabRoute
import ai.mindroid.app.navigation.PrivacyRoute
import ai.mindroid.app.navigation.SettingsRoute
import ai.mindroid.app.navigation.TopLevelDestination
import ai.mindroid.app.navigation.isInHierarchy
import ai.mindroid.app.navigation.navigateToTab
import ai.mindroid.designsystem.component.AmbientBackground
import ai.mindroid.designsystem.component.FloatingNavigationBar
import ai.mindroid.designsystem.component.NavigationItem
import ai.mindroid.designsystem.motion.MindroidMotion
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute

/**
 * App shell: one persistent ambient background shared by every screen (it never restarts on
 * navigation), the navigation host inside a shared-transition layout, and the floating tab bar.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MindroidRoot(
    /** A conversation to open now, e.g. one started from the accessibility button. */
    openConversation: Long? = null,
    onConversationOpened: () -> Unit = {},
) {
    val navController = rememberNavController()
    LaunchedEffect(openConversation) {
        if (openConversation != null) {
            navController.navigate(ConversationRoute(openConversation)) { launchSingleTop = true }
            onConversationOpened()
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val selectedTab = TopLevelDestination.entries.indexOfFirst { destination.isInHierarchy(it.route::class) }

    // Keep the last tab highlighted while the bar animates away on a detail screen.
    val lastTab = remember { mutableIntStateOf(0) }
    SideEffect { if (selectedTab >= 0) lastTab.intValue = selectedTab }

    // Home gets the full ambient light; other screens dim it so content leads.
    val ambient by animateFloatAsState(
        targetValue = if (selectedTab == TopLevelDestination.Home.ordinal) 1f else 0.65f,
        animationSpec = tween(700),
        label = "ambientIntensity",
    )

    Box(Modifier.fillMaxSize()) {
        AmbientBackground(intensity = { ambient })

        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = { fadeThroughEnter() },
                    exitTransition = { fadeThroughExit() },
                    popEnterTransition = { fadeThroughEnter() },
                    popExitTransition = { fadeThroughExit() },
                ) {
                    screen<HomeRoute> {
                        HomeRoute(
                            onOpenModels = { navController.navigateToTab(TopLevelDestination.Models) },
                            onOpenSettings = { navController.navigateToTab(TopLevelDestination.Settings) },
                            onOpenConversation = { id -> navController.navigate(ConversationRoute(id)) },
                            onOpenHistory = { navController.navigate(HistoryRoute) },
                        )
                    }
                    screen<ActivityRoute> { ActivityRoute() }
                    screen<ModelsRoute> { ModelsRoute() }
                    screen<SettingsRoute> {
                        SettingsRoute(
                            onOpenOrbLab = { navController.navigate(OrbLabRoute) },
                            onOpenPrivacy = { navController.navigate(PrivacyRoute) },
                            onOpenModels = { navController.navigateToTab(TopLevelDestination.Models) },
                        )
                    }
                    detailScreen<ConversationRoute> { entry ->
                        ConversationRoute(
                            conversationId = entry.toRoute<ConversationRoute>().id,
                            onBack = { navController.popBackStack() },
                            onOpenModels = { navController.navigateToTab(TopLevelDestination.Models) },
                        )
                    }
                    detailScreen<HistoryRoute> {
                        HistoryRoute(
                            onBack = { navController.popBackStack() },
                            onOpenConversation = { id -> navController.navigate(ConversationRoute(id)) },
                        )
                    }
                    detailScreen<PrivacyRoute> { PrivacyRoute(onBack = { navController.popBackStack() }) }
                    detailScreen<OrbLabRoute> { OrbLabScreen(onBack = { navController.popBackStack() }) }
                }
            }
        }

        AnimatedVisibility(
            visible = selectedTab >= 0,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            BottomBarScrim()
        }

        AnimatedVisibility(
            visible = selectedTab >= 0,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(420, easing = MindroidMotion.EmphasizedDecelerate)) { it } + fadeIn(),
            exit = slideOutVertically(tween(260, easing = MindroidMotion.EmphasizedAccelerate)) { it } + fadeOut(),
        ) {
            val items = TopLevelDestination.entries.map { NavigationItem(stringResource(it.label), it.icon) }
            FloatingNavigationBar(
                items = items,
                selectedIndex = if (selectedTab >= 0) selectedTab else lastTab.intValue,
                onSelect = { index -> navController.navigateToTab(TopLevelDestination.entries[index]) },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

/** A tab destination: fade-through transitions, with its visibility scope exposed for shared elements. */
private inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) { content(entry) }
    }
}

/** A pushed screen: slides in from the trailing edge and back out on return. */
private inline fun <reified T : Any> NavGraphBuilder.detailScreen(
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = { slideEnter() },
        exitTransition = { fadeThroughExit() },
        popEnterTransition = { fadeThroughEnter() },
        popExitTransition = { slideExit() },
    ) { entry ->
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) { content(entry) }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideEnter(): EnterTransition =
    slideIntoContainer(SlideDirection.Start, tween(420, easing = MindroidMotion.EmphasizedDecelerate)) +
        fadeIn(tween(300))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideExit(): ExitTransition =
    slideOutOfContainer(SlideDirection.End, tween(320, easing = MindroidMotion.EmphasizedAccelerate)) +
        fadeOut(tween(260))

/**
 * Fades scrolling content into the background before it reaches the floating bar, so text
 * never ghosts through the glass.
 */
@Composable
internal fun BottomBarScrim(modifier: Modifier = Modifier) {
    val background = MindroidTheme.colors.background
    val scrim = remember(background) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.55f to background.copy(alpha = 0.85f),
            1f to background,
        )
    }
    Box(
        modifier
            .fillMaxWidth()
            .background(scrim)
            .navigationBarsPadding()
            .height(108.dp),
    )
}

/** Fade-through: the outgoing screen fades quickly, the incoming one settles in from 96 %. */
private fun fadeThroughEnter(): EnterTransition =
    fadeIn(tween(MindroidMotion.DurationMedium, delayMillis = 70)) +
        scaleIn(
            initialScale = 0.96f,
            animationSpec = tween(MindroidMotion.DurationLong, delayMillis = 70, easing = MindroidMotion.EmphasizedDecelerate),
        )

private fun fadeThroughExit(): ExitTransition =
    fadeOut(tween(MindroidMotion.DurationShort)) +
        scaleOut(targetScale = 0.985f, animationSpec = tween(MindroidMotion.DurationShort))
