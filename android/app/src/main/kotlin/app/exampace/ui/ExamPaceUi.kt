package app.exampace.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.exampace.R
import app.exampace.data.FullSet
import app.exampace.reminders.Reminders

private enum class MainTab(val label: String, @DrawableRes val icon: Int) {
    TODAY("Today", R.drawable.ic_today),
    LIBRARY("Library", R.drawable.ic_library),
    PLAN("Plan", R.drawable.ic_plan),
    SETTINGS("Settings", R.drawable.ic_settings),
}

@Composable
fun ExamPaceUi(model: StudyViewModel) = ExamPaceTheme {
    val context = LocalContext.current
    val screen by model.screen.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val s = screen) {
            Screen.Loading -> Box(Modifier.fillMaxSize())
            Screen.Welcome -> {
                LaunchedEffect(Unit) { Reminders.update(context, null) }
                WelcomeScreen(model.today, model::start)
            }
            is Screen.Ready -> {
                val p = s.study.profile
                LaunchedEffect(p.reminderOn, p.reminderHour, p.reminderMinute) { Reminders.update(context, p) }
                Study(s.study, model)
            }
        }
    }
}

@Composable
private fun Study(state: StudyState, model: StudyViewModel) {
    val nav = rememberNavController()
    val cards by model.cards.collectAsStateWithLifecycle()
    val quiz by model.quiz.collectAsStateWithLifecycle()
    val newSet by model.newSet.collectAsStateWithLifecycle()

    fun addMaterial() {
        model.resetNewSet()
        nav.navigate("new")
    }

    fun openQuiz(set: FullSet) {
        model.startQuiz(set)
        nav.navigate("quiz")
    }

    val goHome = { nav.popBackStack(MainTab.TODAY.name, inclusive = false); Unit }
    val back = { nav.popBackStack(); Unit }

    NavHost(nav, startDestination = MainTab.TODAY.name) {
        composable(MainTab.TODAY.name) {
            WithTabs(nav) {
                TodayScreen(
                    state,
                    onCards = { model.startCards(state.dueCards); nav.navigate("cards") },
                    onQuiz = { state.quizSet?.let(::openQuiz) },
                    onAdd = ::addMaterial,
                    onSample = { model.addSample() },
                    onChangeMinutes = { m -> model.updateProfile { it.copy(goal = it.goal.copy(dailyMinutes = m)) } },
                    onRecordExam = { result, next -> model.recordExam(result, state.readiness.overall, next) },
                )
            }
        }
        composable(MainTab.LIBRARY.name) {
            WithTabs(nav) { LibraryScreen(state, { nav.navigate("set/$it") }, ::addMaterial) }
        }
        composable(MainTab.PLAN.name) {
            WithTabs(nav) {
                PlanScreen(
                    state,
                    onDate = { d -> model.updateProfile { it.copy(goal = it.goal.copy(examDate = d, startedOn = state.today)) } },
                    onMinutes = { m -> model.updateProfile { it.copy(goal = it.goal.copy(dailyMinutes = m)) } },
                )
            }
        }
        composable(MainTab.SETTINGS.name) {
            WithTabs(nav) {
                SettingsScreen(
                    state.profile,
                    onChange = { new ->
                        model.updateProfile {
                            it.copy(reminderOn = new.reminderOn, reminderHour = new.reminderHour, reminderMinute = new.reminderMinute)
                        }
                    },
                    export = model::exportJson,
                    onDeleteAll = { model.deleteEverything() },
                )
            }
        }
        composable("set/{id}") { entry ->
            state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { full ->
                SetScreen(full, model, onQuiz = { openQuiz(full) }, onBack = back)
            }
        }
        composable("new") {
            LaunchedEffect(newSet.createdId) {
                newSet.createdId?.let { id ->
                    nav.navigate("set/$id") { popUpTo("new") { inclusive = true } }
                    model.resetNewSet()
                }
            }
            NewSetScreen(newSet, state.setsLeft, model, onBack = { model.resetNewSet(); back() })
        }
        composable("cards") {
            CardsScreen(
                cards,
                state.sets,
                onFlip = { model.flip() },
                onRate = model::rate,
                onQuiz = state.quizSet?.let { set -> { nav.popBackStack(); openQuiz(set) } },
                onBack = goHome,
            )
        }
        composable("quiz") {
            QuizScreen(
                quiz,
                state.sets.firstOrNull { it.set.id == quiz?.setId },
                onAnswer = model::answer,
                onNext = model::nextQuestion,
                onReport = model::reportQuestion,
                onBack = goHome,
            )
        }
    }
}

@Composable
private fun WithTabs(nav: NavHostController, content: @Composable () -> Unit) {
    val current by nav.currentBackStackEntryAsState()
    Scaffold(
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = current?.destination?.route == tab.name,
                        onClick = {
                            nav.navigate(tab.name) {
                                popUpTo(MainTab.TODAY.name) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding -> Box(Modifier.padding(padding)) { content() } }
}
