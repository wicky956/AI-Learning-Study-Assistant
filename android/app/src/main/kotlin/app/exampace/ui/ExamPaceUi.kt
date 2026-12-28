package app.exampace.ui

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import app.exampace.ads.Ads
import app.exampace.data.FullSet
import app.exampace.reminders.Reminders
import app.exampace.store.Store

private enum class MainTab(val label: String, @DrawableRes val icon: Int) {
    TODAY("Today", R.drawable.ic_today),
    LIBRARY("Library", R.drawable.ic_library),
    TUTOR("Tutor", R.drawable.ic_tutor),
    PLAN("Plan", R.drawable.ic_plan),
    SETTINGS("Settings", R.drawable.ic_settings),
}

/** The parts of the app that differ between the release, a test build and the automated tests. */
class AppParts(
    val store: Store,
    /** Null when the app has no ads. */
    val ads: Ads? = null,
    val privacyUrl: String = "",
    /** Tools for testers at the end of Settings. */
    val testPanel: @Composable () -> Unit = {},
)

@Composable
fun ExamPaceUi(model: StudyViewModel, parts: AppParts) {
    val screen by model.screen.collectAsStateWithLifecycle()
    ExamPaceTheme(AppColor.of((screen as? Screen.Ready)?.study?.profile?.color.orEmpty())) { Content(screen, model, parts) }
}

@Composable
private fun Content(screen: Screen, model: StudyViewModel, parts: AppParts) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (screen) {
            Screen.Loading -> Box(Modifier.fillMaxSize())
            Screen.Welcome -> {
                LaunchedEffect(Unit) { Reminders.update(context, null) }
                WelcomeScreen(model)
            }
            is Screen.Ready -> {
                val p = screen.study.profile
                val ads = parts.ads.takeUnless { screen.study.isPro }
                LaunchedEffect(ads) { if (activity != null) ads?.prepare(activity, p.age) }
                LaunchedEffect(p.reminderOn, p.reminderHour, p.reminderMinute) { Reminders.update(context, p) }
                Study(screen.study, model, parts, ads)
            }
        }
    }
}

@Composable
private fun Study(state: StudyState, model: StudyViewModel, parts: AppParts, ads: Ads?) {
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

    val suggested by model.upgrade.collectAsStateWithLifecycle()
    var reason by rememberSaveable { mutableStateOf(UpgradeReason.MENU) }

    fun openUpgrade(why: UpgradeReason) {
        reason = why
        nav.navigate("upgrade") { launchSingleTop = true }
    }
    // It waits for the Today page, so it never interrupts studying.
    val page by nav.currentBackStackEntryAsState()
    val onToday = page?.destination?.route == MainTab.TODAY.name
    LaunchedEffect(suggested, onToday) {
        suggested?.takeIf { onToday }?.let {
            openUpgrade(it)
            model.upgrade.value = null
        }
    }

    fun newExam() {
        val open = state.exams.firstOrNull { it.exam.finishedAt == null }
        when {
            open != null -> { model.exam.open(open); nav.navigate("exam") }
            state.examsLeft == 0 -> openUpgrade(UpgradeReason.EXAM)
            else -> { model.exam.reset(); nav.navigate("exam") }
        }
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
                    onChangeMinutes = { m -> model.updateSubject { it.copy(dailyMinutes = m) } },
                    onRecordExam = { result, next -> model.recordExam(result, state.readiness.overall, next) },
                    onSubjects = { nav.navigate("subjects") },
                    onRewards = { nav.navigate("rewards") },
                    onPracticeExam = ::newExam,
                    ads = ads,
                )
            }
        }
        composable(MainTab.LIBRARY.name) {
            WithTabs(nav) { LibraryScreen(state, { nav.navigate("set/$it") }, ::addMaterial) }
        }
        composable(MainTab.TUTOR.name) {
            WithTabs(nav) { TutorScreen(state, model.tutor, ads, ::addMaterial, ::openUpgrade) }
        }
        composable(MainTab.PLAN.name) {
            WithTabs(nav) {
                PlanScreen(
                    state,
                    onDate = { d -> model.updateSubject { it.copy(examDate = d, startedOn = state.today) } },
                    onMinutes = { m -> model.updateSubject { it.copy(dailyMinutes = m) } },
                    onNewExam = ::newExam,
                    onOpenExam = { model.exam.open(it); nav.navigate("exam") },
                    onUpgrade = { openUpgrade(UpgradeReason.MENU) },
                )
            }
        }
        composable(MainTab.SETTINGS.name) {
            WithTabs(nav) {
                SettingsScreen(
                    state.profile,
                    state.isPro,
                    ads,
                    parts.privacyUrl,
                    onChange = { new ->
                        model.updateProfile {
                            it.copy(reminderOn = new.reminderOn, reminderHour = new.reminderHour, reminderMinute = new.reminderMinute)
                        }
                    },
                    onUpgrade = { openUpgrade(UpgradeReason.MENU) },
                    export = model::exportJson,
                    onDeleteAll = { model.deleteEverything() },
                    testPanel = parts.testPanel,
                )
            }
        }
        composable("ask") {
            Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
                TutorScreen(state, model.tutor, ads, ::addMaterial, ::openUpgrade, onBack = back)
            }
        }
        composable("upgrade") { UpgradeScreen(reason, parts.store, back) }
        composable("subjects") { SubjectsScreen(state, model, ::openUpgrade, back) }
        composable("rewards") { RewardsScreen(state, { color -> model.updateProfile { it.copy(color = color.name) } }, back) }
        composable("exam") { ExamScreen(state, model.exam, back) }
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
            NewSetScreen(newSet, state.setsLeft, model, if (state.isPro) null else ({ openUpgrade(UpgradeReason.SETS) }), onBack = { model.resetNewSet(); back() })
        }
        composable("cards") {
            CardsScreen(
                cards,
                state.sets,
                onFlip = { model.flip() },
                onRate = model::rate,
                onQuiz = state.quizSet?.let { set -> { nav.popBackStack(); openQuiz(set) } },
                ads = ads,
                onBack = goHome,
            )
        }
        composable("quiz") {
            val set = state.sets.firstOrNull { it.set.id == quiz?.setId }
            QuizScreen(
                quiz,
                set,
                onAnswer = model::answer,
                onNext = model::nextQuestion,
                onReport = model::reportQuestion,
                onAskTutor = {
                    model.tutor.write("Explain this question: ${it.question}")
                    nav.navigate("ask")
                },
                ads = ads,
                onBack = { model.leaveQuiz(set); goHome() },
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
