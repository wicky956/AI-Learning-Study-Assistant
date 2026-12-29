package app.learnstead.ui

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.learnstead.R
import app.learnstead.ads.Ads
import app.learnstead.data.FullSet
import app.learnstead.data.MistakeTopic
import app.learnstead.reminders.Reminders
import app.learnstead.sound.Sounds
import app.learnstead.store.Store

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
    val sounds: Sounds = Sounds { _, _ -> },
    val privacyUrl: String = "",
    /** Tools for testers at the end of Settings. */
    val testPanel: @Composable () -> Unit = {},
)

@Composable
fun LearnsteadUi(model: StudyViewModel, parts: AppParts) {
    val screen by model.screen.collectAsStateWithLifecycle()
    LearnsteadTheme(AppColor.of((screen as? Screen.Ready)?.study?.profile?.color.orEmpty())) { Content(screen, model, parts) }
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
                val tips = remember(p.promptsSeen) { Tips(p.promptsSeen) { model.markSeen(it) } }
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                val sounds = remember(p.soundOn, parts, lifecycle) {
                    // A set can get ready while the student is in another app.
                    Sounds { sound, step -> if (p.soundOn && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) parts.sounds.play(sound, step) }
                }
                val touch = LocalHapticFeedback.current
                val wins = remember { Wins() }
                SideEffect { wins.update(screen.study.data) }
                CompositionLocalProvider(
                    LocalTips provides tips,
                    LocalSounds provides sounds,
                    LocalWins provides wins,
                    LocalHapticFeedback provides if (p.vibrationOn) touch else NoVibration,
                ) { Study(screen.study, model, parts, ads) }
            }
        }
    }
}

@Composable
private fun Study(state: StudyState, model: StudyViewModel, parts: AppParts, ads: Ads?) {
    val nav = rememberNavController()
    val activity = LocalActivity.current
    val account = model.account?.collectAsStateWithLifecycle()?.value
    account?.choice?.let { ChooseProgressDialog(it, account, model) }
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

    fun retry(topic: MistakeTopic) {
        model.startRetry(topic)
        nav.navigate("quiz")
    }

    fun openMistakes(topic: MistakeTopic) {
        model.tutor.showMistakes(topic)
        nav.navigate("ask") { launchSingleTop = true }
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
            // The student may have bought Pro since then.
            if (!state.isPro) openUpgrade(it)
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

    fun openTab(tab: MainTab) = nav.navigate(tab.name) {
        popUpTo(MainTab.TODAY.name) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    fun openCards() {
        model.startCards(state.dueCards)
        nav.navigate("cards")
    }

    fun openStep(step: FirstStep) {
        when (step) {
            FirstStep.MATERIAL -> addMaterial()
            FirstStep.NOTES -> state.firstNotes?.let { nav.navigate("learn/${it.set.id}") }
            FirstStep.CARDS -> openCards()
            FirstStep.QUIZ -> state.quizSet?.let(::openQuiz)
            FirstStep.TUTOR -> openTab(MainTab.TUTOR)
        }
    }

    fun openPath() = nav.navigate("path") { launchSingleTop = true }

    fun openLesson(lesson: OpenLesson) = nav.navigate("lesson/${lesson.setId}?page=${lesson.page}") {
        popUpTo("making") { inclusive = true }
    }

    fun extraLesson(topic: MistakeTopic) {
        if (!state.isPro) return openUpgrade(UpgradeReason.PATH)
        model.path.extra(topic)
        nav.navigate("making")
    }

    val first by model.firstPage.collectAsStateWithLifecycle()
    LaunchedEffect(first, onToday) {
        if (first == null || !onToday) return@LaunchedEffect
        when (first) {
            FirstMaterial.OWN -> addMaterial()
            FirstMaterial.AI -> openPath()
            else -> Unit
        }
        model.firstPage.value = null
    }

    fun openRecord(subjectId: String) = nav.navigate("record/$subjectId")

    val goHome = { nav.popBackStack(MainTab.TODAY.name, inclusive = false); Unit }
    val back = { nav.popBackStack(); Unit }

    Scaffold(
        bottomBar = {
            AnimatedVisibility(page == null || MainTab.entries.any { it.name == page?.destination?.route }, enter = expandVertically(), exit = shrinkVertically()) {
                Tabs(page?.destination?.route, ::openTab)
            }
        },
        // Each page keeps clear of the status bar by itself.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        NavHost(
            nav,
            startDestination = MainTab.TODAY.name,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // Tabs fade into each other. Pages above them slide in from the right and leave the same way.
            enterTransition = { fadeIn(tween(220, 60)) + if (toTab()) scaleIn(tween(280), 0.97f) else slideInHorizontally(tween(320)) { it / 4 } },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(220, 60)) },
            popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { it / 4 } },
        ) {
            composable(MainTab.TODAY.name) {
                TodayScreen(
                    state,
                    onCards = ::openCards,
                    onQuiz = { state.quizSet?.let(::openQuiz) },
                    onAdd = ::addMaterial,
                    onSample = { model.addSample() },
                    onChangeMinutes = { m -> model.updateSubject { it.copy(dailyMinutes = m) } },
                    onRecordExam = { result, next -> model.recordExam(result, state.readiness.overall, next) },
                    onSubjects = { nav.navigate("subjects") },
                    onRewards = { nav.navigate("rewards") },
                    onPracticeExam = ::newExam,
                    onStep = ::openStep,
                    onPlan = { openTab(MainTab.PLAN) },
                    onMistakes = ::openMistakes,
                    onPath = ::openPath,
                    onSave = if (account != null && account.email == null) ({ openTab(MainTab.SETTINGS); activity?.let { model.signIn(it) } }) else null,
                    ads = ads,
                )
            }
            composable(MainTab.LIBRARY.name) {
                LibraryScreen(state, { nav.navigate("set/$it") }, ::addMaterial, ::openPath)
            }
            composable(MainTab.TUTOR.name) {
                TutorScreen(state, model.tutor, ads, ::addMaterial, ::openUpgrade, ::retry, ::extraLesson)
            }
            composable(MainTab.PLAN.name) {
                PlanScreen(
                    state,
                    onDate = { d -> model.updateSubject { it.copy(examDate = d, startedOn = state.today) } },
                    onMinutes = { m -> model.updateSubject { it.copy(dailyMinutes = m) } },
                    onLearner = model::setLearner,
                    onRecord = { openRecord(state.subject.id) },
                    onNewExam = ::newExam,
                    onOpenExam = { model.exam.open(it); nav.navigate("exam") },
                    onUpgrade = { openUpgrade(UpgradeReason.MENU) },
                )
            }
            composable(MainTab.SETTINGS.name) {
                SettingsScreen(
                    state.profile,
                    state.isPro,
                    ads,
                    parts.privacyUrl,
                    onChange = { new ->
                        model.updateProfile {
                            it.copy(
                                reminderOn = new.reminderOn, reminderHour = new.reminderHour, reminderMinute = new.reminderMinute,
                                soundOn = new.soundOn, vibrationOn = new.vibrationOn,
                            )
                        }
                    },
                    onHelp = { nav.navigate("help") },
                    onUpgrade = { openUpgrade(UpgradeReason.MENU) },
                    export = model::exportJson,
                    onDeleteAll = { model.deleteEverything() },
                    accountPanel = { account?.let { AccountPanel(it, model) } },
                    signedIn = account?.email != null,
                    testPanel = parts.testPanel,
                )
            }
            composable("ask") {
                Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
                    TutorScreen(state, model.tutor, ads, ::addMaterial, ::openUpgrade, ::retry, ::extraLesson, onBack = back)
                }
            }
            composable("path") {
                val contents by model.contents.collectAsStateWithLifecycle()
                PathScreen(
                    state,
                    model.path,
                    contents,
                    onPhotos = { model.readContents(it) },
                    onContentsUsed = { model.contents.value = Contents() },
                    onLearner = model::setLearner,
                    onOpen = ::openLesson,
                    onStart = { model.path.start(it); nav.navigate("making") },
                    onTest = { model.path.makeTest(); nav.navigate("starttest") },
                    onUpgrade = { openUpgrade(UpgradeReason.PATH) },
                    onBack = { model.path.opened(); back() },
                )
            }
            composable("making") { MakingLessonScreen(model.path, ::openLesson, onBack = { model.path.opened(); back() }) }
            composable("starttest") { StartTestScreen(state, model.path, back) }
            composable("lesson/{id}?page={page}", listOf(navArgument("page") { type = NavType.IntType; defaultValue = 1 })) { entry ->
                state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { full ->
                    val due = full.cards.filter { !it.due.isAfter(state.now) }
                    LessonScreen(
                        full,
                        entry.arguments?.getInt("page") ?: 1,
                        onReport = { model.reportLesson(full, it) },
                        onDone = { model.markSeen(Guide.NOTES_READ) },
                        onCards = if (due.isEmpty()) null else ({ nav.popBackStack(); model.startCards(due); nav.navigate("cards") }),
                        onQuiz = { nav.popBackStack(); openQuiz(full) },
                        onBack = back,
                    )
                }
            }
            composable("help") { HelpScreen({ model.showGuideAgain(); goHome() }, back) }
            composable("upgrade") { UpgradeScreen(reason, parts.store, back) }
            composable("subjects") { SubjectsScreen(state, model, ::openUpgrade, ::openRecord, back) }
            composable("rewards") { RewardsScreen(state, { color -> model.updateProfile { it.copy(color = color.name) } }, ::openRecord, back) }
            composable("record/{id}") { entry ->
                state.data.subjects.firstOrNull { it.id == entry.arguments?.getString("id") }?.let { RecordScreen(state.data.recordOf(it), back) }
            }
            composable("exam") { ExamScreen(state, model.exam, { openRecord(state.subject.id) }, ::openMistakes, back) }
            composable("set/{id}?new={new}", listOf(navArgument("new") { type = NavType.BoolType; defaultValue = false })) { entry ->
                state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { full ->
                    SetScreen(
                        full,
                        isNew = entry.arguments?.getBoolean("new") == true,
                        model,
                        onLearn = { nav.navigate("learn/${full.set.id}") },
                        onLesson = { openLesson(OpenLesson(full.set.id)) },
                        onQuiz = { openQuiz(full) },
                        onBack = back,
                    )
                }
            }
            composable("learn/{id}") { entry ->
                state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { full ->
                    LearnScreen(
                        full,
                        onDone = { model.markSeen(Guide.NOTES_READ) },
                        onCards = if (state.dueCards.isEmpty()) null else ({ nav.popBackStack(); openCards() }),
                        onQuiz = { nav.popBackStack(); openQuiz(full) },
                        onBack = back,
                    )
                }
            }
            composable("new") {
                LaunchedEffect(newSet.createdId) {
                    newSet.createdId?.let { id ->
                        nav.navigate("set/$id?new=true") { popUpTo("new") { inclusive = true } }
                        model.resetNewSet()
                    }
                }
                NewSetScreen(newSet, state.setsLeft, model, if (state.isPro) null else ({ openUpgrade(UpgradeReason.SETS) }), onBack = { model.resetNewSet(); back() }, onPath = { model.resetNewSet(); nav.popBackStack(); openPath() })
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
                        model.tutor.hideMistakes()
                        model.tutor.write("Explain this question: ${it.question}")
                        nav.navigate("ask")
                    },
                    onRecord = { openRecord(state.subject.id) },
                    onMistakes = state.mistakes.filter { it.setId == quiz?.setId }.let { topics ->
                        // The topic of a question that was just missed, before older ones.
                        topics.firstOrNull { topic -> topic.questions.any { missed -> quiz?.questions.orEmpty().any { it.id == missed.id } } }
                            ?: topics.firstOrNull()
                    }?.let { topic ->
                        { model.leaveQuiz(set); nav.popBackStack(); openMistakes(topic) }
                    },
                    ads = ads,
                    onBack = { model.leaveQuiz(set); goHome() },
                )
            }
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.toTab() = MainTab.entries.any { it.name == targetState.destination.route }

@Composable
private fun Tabs(route: String?, onOpen: (MainTab) -> Unit) = NavigationBar {
    MainTab.entries.forEach { tab ->
        val selected = (route ?: MainTab.TODAY.name) == tab.name
        val scale by animateFloatAsState(if (selected) 1.18f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tab")
        NavigationBarItem(
            selected = selected,
            onClick = { onOpen(tab) },
            icon = { Icon(painterResource(tab.icon), contentDescription = null, Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) },
            label = { Text(tab.label, maxLines = 1) },
        )
    }
}
