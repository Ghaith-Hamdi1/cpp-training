package com.cppquiz.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.cppquiz.feature.learn.CourseScreen
import com.cppquiz.feature.learn.CoursesScreen
import com.cppquiz.feature.play.PlaySource
import com.cppquiz.feature.play.PlayerScreen
import com.cppquiz.feature.practice.EndlessScreen
import com.cppquiz.feature.practice.PracticeScreen
import com.cppquiz.feature.progress.ProgressScreen
import com.cppquiz.feature.progress.SessionScreen
import com.cppquiz.feature.progress.TopicScreen
import com.cppquiz.feature.settings.LicensesScreen
import com.cppquiz.feature.settings.OnboardingScreen
import com.cppquiz.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable object LearnRoute
@Serializable object PracticeRoute
@Serializable object ProgressRoute
@Serializable data class CourseRoute(val id: String)
@Serializable data class LessonRoute(val id: String)
/** [kind] is "quiz", "mistakes" or "puzzles". */
@Serializable data class QuizRoute(val kind: String, val topics: List<String> = emptyList(), val count: Int = 10)
@Serializable data class EndlessRoute(val scope: String)
@Serializable data class TopicRoute(val id: String)
@Serializable data class SessionRoute(val id: Long)
@Serializable object SettingsRoute
@Serializable object LicensesRoute
@Serializable object OnboardingRoute

private enum class Tab(val route: Any, val label: String, val on: ImageVector, val off: ImageVector) {
    LEARN(LearnRoute, "Learn", Icons.Rounded.School, Icons.Outlined.School),
    PRACTICE(PracticeRoute, "Practice", Icons.Rounded.Quiz, Icons.Outlined.Quiz),
    PROGRESS(ProgressRoute, "Progress", Icons.Rounded.Insights, Icons.Outlined.Insights),
}

/** The app: three top-level tabs (a bottom bar on phones, a rail on wide screens) and the screens they open. */
@Composable
fun CppQuizNav(onboarded: Boolean, nav: NavHostController = rememberNavController()) {
    // fixed at first composition: finishing onboarding navigates away instead of swapping the graph
    val start: Any = remember { if (onboarded) LearnRoute else OnboardingRoute }
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val current = Tab.entries.firstOrNull { t -> dest?.hierarchy?.any { it.hasRoute(t.route::class) } == true }
    val layout = if (current == null) NavigationSuiteType.None
    // a rail from 600 dp wide (tablets, and phones in landscape, where a bottom bar eats the short height)
    else if (with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp) NavigationSuiteType.NavigationRail
    else NavigationSuiteType.NavigationBar

    fun tab(t: Tab) = nav.navigate(t.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val settings = { nav.navigate(SettingsRoute) }

    NavigationSuiteScaffold(
        layoutType = layout,
        navigationSuiteItems = {
            Tab.entries.forEach { t ->
                item(
                    selected = t == current, onClick = { tab(t) },
                    icon = { Icon(if (t == current) t.on else t.off, null) }, label = { Text(t.label) },
                )
            }
        },
    ) {
        NavHost(nav, startDestination = start) {
            composable<OnboardingRoute> {
                OnboardingScreen { nav.navigate(LearnRoute) { popUpTo<OnboardingRoute> { inclusive = true } } }
            }
            composable<LearnRoute> {
                CoursesScreen(onCourse = { nav.navigate(CourseRoute(it)) }, onLesson = { nav.navigate(LessonRoute(it)) }, onSettings = settings)
            }
            composable<CourseRoute> { e ->
                CourseScreen(e.toRoute<CourseRoute>().id, onBack = { nav.popBackStack() }, onLesson = { nav.navigate(LessonRoute(it)) })
            }
            composable<LessonRoute> { e ->
                PlayerScreen(PlaySource.Lesson(e.toRoute<LessonRoute>().id), onClose = { nav.popBackStack() }) { next ->
                    nav.navigate(LessonRoute(next)) { popUpTo<LessonRoute> { inclusive = true } }
                }
            }
            composable<PracticeRoute> {
                PracticeScreen(
                    onQuiz = { topics, n -> nav.navigate(QuizRoute("quiz", topics, n)) },
                    onMistakes = { nav.navigate(QuizRoute("mistakes", count = 20)) },
                    onEndless = { nav.navigate(EndlessRoute(it)) },
                    onPuzzles = { nav.navigate(QuizRoute("puzzles", count = 10)) },
                    onSettings = settings,
                )
            }
            composable<QuizRoute> { e ->
                val r = e.toRoute<QuizRoute>()
                val source = when (r.kind) {
                    "mistakes" -> PlaySource.Mistakes(r.count)
                    "puzzles" -> PlaySource.Puzzles(r.count)
                    else -> PlaySource.Quiz(r.topics, r.count)
                }
                PlayerScreen(source, onClose = { nav.popBackStack() }, onNextLesson = {})
            }
            composable<EndlessRoute> { e -> EndlessScreen(e.toRoute<EndlessRoute>().scope) { nav.popBackStack() } }
            composable<ProgressRoute> {
                ProgressScreen(
                    onTopic = { nav.navigate(TopicRoute(it)) }, onSession = { nav.navigate(SessionRoute(it)) },
                    onSettings = settings, onPractice = { tab(Tab.PRACTICE) },
                )
            }
            composable<TopicRoute> { e ->
                TopicScreen(
                    e.toRoute<TopicRoute>().id, onBack = { nav.popBackStack() },
                    onQuiz = { nav.navigate(QuizRoute("quiz", it, 10)) }, onLesson = { nav.navigate(LessonRoute(it)) },
                )
            }
            composable<SessionRoute> { e -> SessionScreen(e.toRoute<SessionRoute>().id) { nav.popBackStack() } }
            composable<SettingsRoute> { SettingsScreen(onBack = { nav.popBackStack() }, onLicenses = { nav.navigate(LicensesRoute) }) }
            composable<LicensesRoute> { LicensesScreen { nav.popBackStack() } }
        }
    }
}
