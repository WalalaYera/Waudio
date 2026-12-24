package com.woicerec.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.woicerec.app.R
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.audio.RecState
import com.woicerec.app.ui.library.LibraryScreen
import com.woicerec.app.ui.player.PlayerScreen
import com.woicerec.app.ui.recorder.RecorderScreen
import com.woicerec.app.ui.settings.SettingsPage
import com.woicerec.app.ui.settings.SettingsPageScreen
import com.woicerec.app.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private object Routes {
    const val LIBRARY = "library"
    const val RECORDER = "recorder"
    const val SETTINGS = "settings"
    const val SETTINGS_PAGE = "settings/{page}"
    const val PLAYER = "player/{id}?at={at}"
    /** [atMs] null: seguir donde quedó. */
    fun player(id: Long, atMs: Long?) = "player/$id?at=${atMs ?: -1}"
    fun settings(page: SettingsPage) = "settings/${page.name}"
}

/** Posición de cada pantalla, de izquierda a derecha, en el mismo orden de la píldora. */
private fun position(route: String?) = when (route) {
    Routes.LIBRARY -> 0
    Routes.RECORDER -> 1
    Routes.SETTINGS -> 2
    else -> 3
}

/** 1 si la pantalla nueva entra desde la derecha y -1 si entra desde la izquierda. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.side(): Int =
    if (position(targetState.destination.route) >= position(initialState.destination.route)) 1 else -1

/** Las dos pantallas se mueven juntas; al llegar se pasan un poco y vuelven. */
private val SlideSpring = spring(dampingRatio = 0.75f, stiffness = 400f, visibilityThreshold = IntOffset.VisibilityThreshold)

/** Rebote al tocar la sección ya abierta: un empujón de unos 13 dp que se apaga hacia ambos lados. */
private val NudgeSpring = spring<Float>(dampingRatio = 0.3f, stiffness = 400f)
private const val NUDGE_SPEED = 400f

/** Alto de la píldora más su margen: lo que las listas dejan libre abajo. */
private val NavSpace = 116.dp

@Composable
fun WoiceRecNavHost() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val goTo: (String) -> Unit = { route ->
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id)
            launchSingleTop = true
        }
    }
    // En dp.
    val nudge = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val onTab: (String) -> Unit = { route ->
        if (route == current) {
            scope.launch { nudge.animateTo(0f, NudgeSpring, initialVelocity = NUDGE_SPEED) }
        } else {
            goTo(route)
        }
    }

    // El contenido pasa por debajo de la píldora; cada pantalla deja este espacio al final.
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val padding = PaddingValues(
        start = safe.calculateStartPadding(direction),
        end = safe.calculateEndPadding(direction),
        top = safe.calculateTopPadding(),
        bottom = safe.calculateBottomPadding() + NavSpace,
    )

    Box(Modifier.fillMaxSize()) {
        NavHost(
            nav,
            startDestination = Routes.LIBRARY,
            modifier = Modifier.fillMaxSize().graphicsLayer { translationX = nudge.value.dp.toPx() },
            enterTransition = { slideInHorizontally(SlideSpring) { it * side() } },
            exitTransition = { slideOutHorizontally(SlideSpring) { -it * side() } },
        ) {
            composable(Routes.LIBRARY) {
                val context = LocalContext.current
                LibraryScreen(
                    padding,
                    onOpen = { id, atMs -> nav.navigate(Routes.player(id, atMs)) },
                    onUpdate = {
                        val app = context.applicationContext as WoiceRecApp
                        // Con datos móviles la descarga se confirma en esa pantalla.
                        if (!isMetered(context)) app.appScope.launch { app.container.updater.download() }
                        nav.navigate(Routes.settings(SettingsPage.UPDATE))
                    },
                )
            }
            composable(Routes.RECORDER) {
                RecorderScreen(
                    padding,
                    onSaved = { goTo(Routes.LIBRARY) },
                    onOpenSettings = { nav.navigate(Routes.settings(SettingsPage.RECORDING)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(padding, onOpen = { nav.navigate(Routes.settings(it)) })
            }
            composable(Routes.SETTINGS_PAGE, arguments = listOf(navArgument("page") { type = NavType.StringType })) {
                SettingsPageScreen(
                    page = SettingsPage.valueOf(it.arguments!!.getString("page")!!),
                    padding = padding,
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                Routes.PLAYER,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("at") { type = NavType.LongType; defaultValue = -1L },
                ),
            ) {
                PlayerScreen(
                    recordingId = it.arguments!!.getLong("id"),
                    startMs = it.arguments!!.getLong("at").takeIf { at -> at >= 0 },
                    onBack = { nav.popBackStack() },
                )
            }
        }
        // El reproductor ocupa toda la pantalla.
        AnimatedVisibility(
            visible = current != Routes.PLAYER,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            NavPill(current, onTab)
        }
    }
}

/** Navegación flotante. Solo la pestaña abierta muestra su nombre; Grabar siempre destaca. */
@Composable
private fun NavPill(current: String?, goTo: (String) -> Unit) {
    val session = (LocalContext.current.applicationContext as WoiceRecApp).container.session
    val rec by session.ui.collectAsStateWithLifecycle()
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier.navigationBarsPadding().padding(16.dp),
    ) {
        Row(
            Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val recorder = current == Routes.RECORDER
            NavItem("Biblioteca", R.drawable.ic_library, current == Routes.LIBRARY) { goTo(Routes.LIBRARY) }
            NavItem(
                "Grabar",
                R.drawable.ic_mic,
                recorder,
                main = true,
                // Si se está grabando y se mira otra pantalla, el botón muestra el tiempo.
                text = if (!recorder && rec.state != RecState.IDLE) formatDuration(rec.elapsedMs) else null,
            ) { goTo(Routes.RECORDER) }
            NavItem("Ajustes", R.drawable.ic_tune, current?.startsWith(Routes.SETTINGS) == true) { goTo(Routes.SETTINGS) }
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: Int,
    selected: Boolean,
    main: Boolean = false,
    text: String? = null,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val size = if (main) 66.dp else 54.dp
    val shown = text ?: label.takeIf { selected }
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        color = if (main) colors.primary else if (selected) colors.secondaryContainer else Color.Transparent,
        contentColor = if (main) colors.onPrimary else if (selected) colors.onSecondaryContainer else colors.onSurface,
        interactionSource = source,
        modifier = Modifier.bouncy(source).semantics {
            role = Role.Tab
            contentDescription = if (text != null) "$label, grabando" else label
        },
    ) {
        Row(
            Modifier
                .sizeIn(minWidth = size, minHeight = size)
                .padding(horizontal = if (shown != null) 20.dp else 0.dp)
                .animateContentSize(spring(dampingRatio = 0.65f, stiffness = 500f)),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), null)
            if (shown != null) Text(shown, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
