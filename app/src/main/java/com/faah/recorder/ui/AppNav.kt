package com.faah.recorder.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.faah.recorder.app
import com.faah.recorder.ui.editor.ScriptEditorScreen
import com.faah.recorder.ui.list.ScriptListScreen
import com.faah.recorder.ui.record.RecordScreen
import com.faah.recorder.ui.review.TakeReviewScreen
import com.faah.recorder.ui.settings.SettingsScreen
import com.faah.recorder.ui.theme.Motion
import kotlinx.coroutines.flow.StateFlow

private const val LIST = "list"
private const val EDITOR = "editor/{scriptId}"
private const val RECORD = "record/{scriptId}"
private const val TAKE = "take/{scriptId}/{takeId}?fresh={fresh}"
private const val SETTINGS = "settings"

// Push and pop mirror each other: a screen that comes in from the right leaves to the right on pop.
private val PushIn: EnterTransition = slideInHorizontally(Motion.screen()) { it / 4 } + fadeIn(Motion.screen())
private val PushOut: ExitTransition = slideOutHorizontally(Motion.screen()) { -it / 10 } + fadeOut(Motion.screen())
private val PopIn: EnterTransition = slideInHorizontally(Motion.screen()) { -it / 10 } + fadeIn(Motion.screen())
private val PopOut: ExitTransition = slideOutHorizontally(Motion.screen()) { it / 4 } + fadeOut(Motion.screen())

// The camera grows in and shrinks out instead of sliding, which suits a full-screen capture surface.
private val CameraIn: EnterTransition = fadeIn(Motion.base()) + scaleIn(Motion.base(), initialScale = 0.96f)
private val CameraOut: ExitTransition = fadeOut(Motion.fast()) + scaleOut(Motion.fast(), targetScale = 0.96f)

@UnstableApi
@Composable
fun AppNav(sharedText: StateFlow<String?>, onSharedTextConsumed: () -> Unit) {
    val nav = rememberNavController()
    val repo = LocalContext.current.app.scripts
    val incoming by sharedText.collectAsStateWithLifecycle()

    LaunchedEffect(incoming) {
        val text = incoming ?: return@LaunchedEffect
        val script = repo.create(body = text)
        onSharedTextConsumed()
        nav.navigate("editor/${script.id}")
    }

    NavHost(
        navController = nav,
        startDestination = LIST,
        enterTransition = { PushIn },
        exitTransition = { PushOut },
        popEnterTransition = { PopIn },
        popExitTransition = { PopOut },
    ) {
        composable(LIST) {
            ScriptListScreen(
                onOpenScript = { id -> nav.navigate("editor/$id") },
                onNewScript = { nav.navigate("editor/${repo.create().id}") },
                onOpenSettings = { nav.navigate(SETTINGS) },
            )
        }
        composable(SETTINGS) { SettingsScreen(onBack = { nav.popBackStack() }) }
        composable(EDITOR) { entry ->
            val scriptId = entry.arguments?.getString("scriptId").orEmpty()
            ScriptEditorScreen(
                scriptId = scriptId,
                onBack = { nav.popBackStack() },
                onRecord = { nav.navigate("record/$scriptId") },
                onOpenTake = { takeId -> nav.navigate("take/$scriptId/$takeId?fresh=false") },
            )
        }
        composable(RECORD, enterTransition = { CameraIn }, popExitTransition = { CameraOut }) { entry ->
            val scriptId = entry.arguments?.getString("scriptId").orEmpty()
            RecordScreen(
                scriptId = scriptId,
                onBack = { nav.popBackStack() },
                onTakeSaved = { takeId ->
                    nav.navigate("take/$scriptId/$takeId?fresh=true") { popUpTo(RECORD) { inclusive = true } }
                },
            )
        }
        composable(
            TAKE,
            arguments = listOf(navArgument("fresh") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            val scriptId = entry.arguments?.getString("scriptId").orEmpty()
            TakeReviewScreen(
                scriptId = scriptId,
                takeId = entry.arguments?.getString("takeId").orEmpty(),
                fresh = entry.arguments?.getBoolean("fresh") ?: false,
                onBack = { nav.popBackStack() },
                onRecordAgain = { nav.navigate("record/$scriptId") { popUpTo(TAKE) { inclusive = true } } },
            )
        }
    }
}
