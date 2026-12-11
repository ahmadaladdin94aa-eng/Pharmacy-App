package dev.dotp.rx.core.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.dotp.rx.core.common.Navigator
import dev.dotp.rx.core.common.Route

/**
 * Serializes typed [Route] instances to/from compact primitive [String] tokens so navigation
 * back-stacks can survive Android configuration changes and process recreation via
 * [rememberSaveable] without Parcelable plugins.
 *
 * Limitations: only small primitive arguments encoded in the returned string survive saveable
 * state restoration; large transient payloads belong in repositories or ViewModels rather than
 * route fields.
 */
interface RouteCodec<R : Route> {
    fun encode(route: R): String
    fun decode(raw: String): R?
}

/**
 * Concrete [Navigator] backed by a [SnapshotStateList] of typed [Route] entries.
 */
@Stable
class StackNavigator(
    initialRoutes: List<Route>,
) : Navigator {
    init {
        require(initialRoutes.isNotEmpty()) { "StackNavigator requires at least one initial route" }
    }

    private val entries: SnapshotStateList<Route> = mutableStateListOf<Route>().apply {
        addAll(initialRoutes)
    }

    /**
     * Current top route on the back-stack.
     */
    val currentRoute: Route
        get() = entries.last()

    /**
     * Immutable snapshot of the current back-stack from root to top.
     */
    val backStack: List<Route>
        get() = entries.toList()

    /**
     * True when [back] will pop a route instead of exiting the host.
     */
    val canGoBack: Boolean
        get() = entries.size > 1

    /**
     * Direction hint used by [OliveNavHost] for forward vs backward horizontal transitions.
     */
    var isForwardTransition: Boolean by mutableStateOf(true)
        private set

    override fun goTo(route: Route) {
        if (entries.lastOrNull() == route) return
        isForwardTransition = true
        entries.add(route)
    }

    override fun back(): Boolean {
        if (entries.size <= 1) return false
        isForwardTransition = false
        entries.removeAt(entries.lastIndex)
        return true
    }

    override fun replaceRoot(route: Route) {
        isForwardTransition = true
        entries.clear()
        entries.add(route)
    }

    /**
     * Navigates to a top-level destination while keeping [rootRoute] at the base of the stack
     * so system back returns cleanly to [rootRoute].
     */
    fun switchTopLevel(rootRoute: Route, targetRoute: Route) {
        if (entries.lastOrNull() == targetRoute) return
        isForwardTransition = targetRoute != rootRoute
        entries.clear()
        entries.add(rootRoute)
        if (targetRoute != rootRoute) {
            entries.add(targetRoute)
        }
    }

    internal fun resetIfRootMismatch(expectedRoot: Route) {
        if (entries.firstOrNull() != expectedRoot) {
            entries.clear()
            entries.add(expectedRoot)
        }
    }
}

/**
 * Creates and remembers a [StackNavigator] whose back-stack is persisted in [rememberSaveable]
 * as a list of primitive [String] tokens produced by [codec].
 */
@Suppress("UNCHECKED_CAST")
@Composable
fun <R : Route> rememberSavedNavigator(
    initialRoute: R,
    codec: RouteCodec<R>,
): StackNavigator {
    val saver = listSaver<StackNavigator, String>(
        save = { navigator ->
            navigator.backStack.mapNotNull { route ->
                runCatching { codec.encode(route as R) }.getOrNull()
            }
        },
        restore = { rawList ->
            val decoded = rawList.mapNotNull(codec::decode)
            StackNavigator(decoded.ifEmpty { listOf(initialRoute) })
        },
    )
    return rememberSaveable(initialRoute, saver = saver) {
        StackNavigator(listOf(initialRoute))
    }
}

/**
 * Renders the top [Route] of [navigator] with RTL-aware fade/slide transitions and intercepts
 * system back presses via [PlatformBackHandler] whenever [StackNavigator.canGoBack] is true.
 */
@Composable
fun OliveNavHost(
    navigator: StackNavigator,
    modifier: Modifier = Modifier,
    handleSystemBack: Boolean = true,
    content: @Composable (Route) -> Unit,
) {
    if (handleSystemBack) {
        PlatformBackHandler(enabled = navigator.canGoBack) {
            navigator.back()
        }
    }

    val layoutSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val forward = navigator.isForwardTransition

    AnimatedContent(
        targetState = navigator.currentRoute,
        modifier = modifier,
        label = "olive_nav_host",
        transitionSpec = {
            val enterDirection = if (forward) layoutSign else -layoutSign
            val exitDirection = if (forward) -layoutSign else layoutSign
            val enter = slideInHorizontally(
                animationSpec = tween(OliveMotion.SURFACE_ENTER_MS),
                initialOffsetX = { fullWidth -> enterDirection * (fullWidth / 4) },
            ) + fadeIn(animationSpec = tween(OliveMotion.SURFACE_ENTER_MS))
            val exit = slideOutHorizontally(
                animationSpec = tween(OliveMotion.SURFACE_EXIT_MS),
                targetOffsetX = { fullWidth -> exitDirection * (fullWidth / 5) },
            ) + fadeOut(animationSpec = tween(OliveMotion.SURFACE_EXIT_MS))
            enter togetherWith exit
        },
    ) { route ->
        content(route)
    }
}
