package ai.mindroid.app.navigation

import ai.mindroid.app.R
import ai.mindroid.designsystem.icon.MindroidIcons
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable
data object HomeRoute

@Serializable
data object ActivityRoute

@Serializable
data object ModelsRoute

@Serializable
data object SettingsRoute

@Serializable
data object OrbLabRoute

@Serializable
data class ConversationRoute(val id: Long)

@Serializable
data object HistoryRoute

@Serializable
data object PrivacyRoute

/** The four tabs of the floating navigation bar. */
enum class TopLevelDestination(
    val route: Any,
    val icon: ImageVector,
    @StringRes val label: Int,
) {
    Home(HomeRoute, MindroidIcons.Home, R.string.nav_home),
    Activity(ActivityRoute, MindroidIcons.Activity, R.string.nav_activity),
    Models(ModelsRoute, MindroidIcons.Models, R.string.nav_models),
    Settings(SettingsRoute, MindroidIcons.Settings, R.string.nav_settings),
}

fun NavDestination?.isInHierarchy(route: KClass<*>): Boolean =
    this?.hierarchy?.any { it.hasRoute(route) } ?: false

/** Tab navigation: one copy of each tab on the stack, with per-tab state saved and restored. */
fun NavController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
