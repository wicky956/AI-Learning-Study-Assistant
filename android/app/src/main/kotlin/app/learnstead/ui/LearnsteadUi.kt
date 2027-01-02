package app.learnstead.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInCubic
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import app.learnstead.core.StudyRules
import app.learnstead.core.TeachStyle
import app.learnstead.data.FullSet
import app.learnstead.data.MistakeTopic
import app.learnstead.data.PathTopic
import app.learnstead.reminders.Reminders
import app.learnstead.sound.Calm
import app.learnstead.sound.Sounds
import app.learnstead.store.Store
import kotlinx.coroutines.delay

/** The parts of the app that differ between the release, a test build and the automated tests. */
class AppParts(
    val store: Store,
    val sounds: Sounds = Sounds { _, _ -> },
    val privacyUrl: String = "",
    val light: LightChoice = LightChoice(),
    /** Tools for testers at the end of Settings. */
    val testPanel: @Composable () -> Unit = {},
    /** Lets testers go on where the limits stop them. */
    val testReset: @Composable () -> Unit = {},
)

@Composable
fun LearnsteadUi(model: StudyViewModel, parts: AppParts) {
    val screen by model.screen.collectAsStateWithLifecycle()
    val profile = (screen as? Screen.Ready)?.study?.profile
    CompositionLocalProvider(LocalLight provides parts.light) {
        LearnsteadTheme(profile?.teachStyle ?: TeachStyle.YOUNG, AppColor.of(profile?.color.orEmpty())) { Content(screen, model, parts) }
    }
}

@Composable
private fun Content(screen: Screen, model: StudyViewModel, parts: AppParts) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val calm = remember(parts) { Calm(parts.sounds) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (screen) {
            Screen.Loading -> Box(Modifier.fillMaxSize())
            Screen.Welcome -> {
                LaunchedEffect(Unit) { Reminders.update(context, null) }
                CompositionLocalProvider(LocalSounds provides calm) { WelcomeScreen(model) }
            }
            is Screen.Ready -> {
                val p = screen.study.profile
                LaunchedEffect(p.reminderOn, p.reminderHour, p.reminderMinute) { Reminders.update(context, p) }
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                val sounds = remember(p.soundOn, parts, lifecycle) {
                    // A set can get ready while the student is in another app.
                    Sounds { sound, step -> if (p.soundOn && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) calm.play(sound, step) }
                }
                val touch = LocalHapticFeedback.current
                val wins = remember { Wins() }
                SideEffect { wins.update(screen.study.data) }
                CompositionLocalProvider(
                    LocalSounds provides sounds,
                    LocalWins provides wins,
                    LocalSubject provides screen.study.subject.name,
                    LocalHapticFeedback provides if (p.vibrationOn) touch else NoVibration,
                ) { Study(screen.study, model, parts) }
            }
        }
    }
}

@Composable
private fun Study(state: StudyState, model: StudyViewModel, parts: AppParts) {
    val nav = rememberNavController()
    val activity = LocalActivity.current
    val account = model.account?.collectAsStateWithLifecycle()?.value
    account?.choice?.let { ChooseProgressDialog(it, account, model) }
    val cards by model.cards.collectAsStateWithLifecycle()
    val quiz by model.quiz.collectAsStateWithLifecycle()
    val newSet by model.newSet.collectAsStateWithLifecycle()
    val blanks by model.blanks.collectAsStateWithLifecycle()
    val match by model.match.collectAsStateWithLifecycle()
    val focus by model.focusTimer.focus.collectAsStateWithLifecycle()
    val solve by model.solve.state.collectAsStateWithLifecycle()
    val written by model.written.state.collectAsStateWithLifecycle()
    val paper by model.paper.state.collectAsStateWithLifecycle()
    val podcast by model.podcast.state.collectAsStateWithLifecycle()
    val recording = model.recorder?.state?.collectAsStateWithLifecycle()?.value?.active == true
    // The end of the time also counts on another page.
    LaunchedEffect(focus) {
        while (focus.endsAt != null) {
            delay(model.focusTimer.millisLeft() + 50)
            model.checkFocus()
        }
    }

    fun addMaterial(way: AddWay? = null, topic: PathTopic? = null) {
        model.resetNewSet()
        nav.navigate("new?way=${way?.name.orEmpty()}&topic=${topic?.id.orEmpty()}")
    }

    /** Opens the page of a topic. Its cards and its quiz begin again. */
    fun openTopic(set: FullSet, tab: TopicTab, page: Int = 0) {
        if (tab == TopicTab.CARDS) model.startCards(set)
        if (tab == TopicTab.QUIZ) model.startQuiz(set)
        nav.navigate("topic/${set.set.id}?tab=${tab.name}&page=$page") { launchSingleTop = true; popUpTo("making") { inclusive = true } }
    }

    /** Opens the first part that is not finished. */
    fun goOn(set: FullSet) = openTopic(set, state.progress[set.set.id]?.next()?.first ?: TopicTab.LEARN)

    fun retry(topic: MistakeTopic) {
        model.startRetry(topic)
        nav.navigate("quiz")
    }

    fun openMistakes(topic: MistakeTopic?) {
        model.tutor.showMistakes(topic)
        nav.navigate("ask") { launchSingleTop = true }
    }

    val suggested by model.upgrade.collectAsStateWithLifecycle()
    var reason by rememberSaveable { mutableStateOf(UpgradeReason.MENU) }

    fun openUpgrade(why: UpgradeReason) {
        reason = why
        nav.navigate("upgrade") { launchSingleTop = true }
    }
    // It waits for the class, so it never interrupts studying.
    val page by nav.currentBackStackEntryAsState()
    val onStudy = page?.destination?.route == MainTab.CLASS.name
    LaunchedEffect(suggested, onStudy) {
        suggested?.takeIf { onStudy }?.let {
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

    fun openTab(tab: MainTab) {
        if (tab == MainTab.ASK) model.tutor.leavePage()
        nav.navigate(tab.name) {
            popUpTo(MainTab.CLASS.name) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openCards() {
        // With nothing due, the student can still practise the ones that come next.
        model.startCards(state.dueCards.ifEmpty { state.sets.flatMap { it.cards }.sortedBy { it.due }.take(StudyRules.MAX_SESSION_CARDS) })
        nav.navigate("cards")
    }

    fun openBlanks(set: FullSet) { model.startBlanks(set); nav.navigate("blanks") { launchSingleTop = true } }
    fun openMatch(set: FullSet) { model.startMatch(set); nav.navigate("match") { launchSingleTop = true } }

    fun openTool(tool: Tool, route: String) { tool.reset(); nav.navigate(route) { launchSingleTop = true } }

    fun openPath() = nav.navigate("path") { launchSingleTop = true }

    fun openLesson(lesson: OpenLesson) = nav.navigate("topic/${lesson.setId}?tab=${TopicTab.LEARN.name}&page=${lesson.page}") {
        popUpTo("making") { inclusive = true }
    }

    fun start(topic: PathTopic) { model.path.start(topic); nav.navigate("making") }

    fun extraLesson(topic: MistakeTopic) {
        if (!state.isPro) return openUpgrade(UpgradeReason.PATH)
        model.path.extra(topic)
        nav.navigate("making")
    }

    fun openRecord(subjectId: String) = nav.navigate("record/$subjectId")

    val goHome = { nav.popBackStack(MainTab.CLASS.name, inclusive = false); Unit }
    // Two quick taps on the arrow must not take the class itself away, because then nothing is left to show.
    val back = { if (nav.previousBackStackEntry != null) nav.popBackStack(); Unit }

    fun openPlan() = nav.navigate("plan") { launchSingleTop = true }

    fun open(route: String) = nav.navigate(route) { launchSingleTop = true }
    val whyNow by model.why.collectAsStateWithLifecycle()
    val why = Explainer(whyNow, state.repliesLeft, state.isPro, model::explainAnswer, model::reportWhy, { open("ask") }) { openUpgrade(UpgradeReason.WHY) }
    val pathNow by model.path.state.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            AnimatedVisibility(page == null || MainTab.entries.any { it.name == page?.destination?.route }, enter = expandVertically(), exit = shrinkVertically()) {
                BottomRow(page?.destination?.route, ::openTab)
            }
        },
        // Each page keeps clear of the status bar by itself.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        NavHost(
            nav,
            startDestination = MainTab.CLASS.name,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // Tabs fade into each other. Pages above them slide in from the right and leave the same way.
            enterTransition = { fadeIn(tween(220, 60)) + if (toTab()) scaleIn(arrival(), 0.96f) else slideInHorizontally(arrival()) { it / 3 } },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(200, 40)) + scaleIn(arrival(), 0.97f) },
            popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(200, easing = EaseInCubic)) { it / 3 } },
        ) {
            composable(MainTab.CLASS.name) {
                val sample = { model.addSample { id -> nav.navigate("topic/$id") }; Unit }
                ClassScreen(
                    state,
                    pathNow,
                    ClassLinks(
                        subjects = { open("subjects") },
                        badges = { openRecord(state.subject.id) },
                        open = ::goOn,
                        part = { set, tab -> openTopic(set, tab) },
                        start = ::start,
                        making = { open("making") },
                        topics = ::openPath,
                        makeTopics = { model.planTopics() },
                        tryAgain = { model.path.tryAgain() },
                        ownPages = { addMaterial(topic = state.nextTopic) },
                        sample = sample,
                        upgrade = { openUpgrade(UpgradeReason.PATH) },
                        check = { open("starttest") },
                        skipCheck = { model.path.skipTest(); model.path.closeTest() },
                        cards = ::openCards,
                        quizzes = { open("quizzes") },
                        words = { open("words") },
                        tutor = { openTab(MainTab.ASK) },
                        books = { openTab(MainTab.NOTES) },
                        exam = ::newExam,
                        plan = ::openPlan,
                        focus = { open("focus") },
                        lecture = { addMaterial(AddWay.LECTURE) },
                    ),
                    focus = focus,
                    millisLeft = model.focusTimer::millisLeft,
                    recording = recording,
                )
            }
            composable(MainTab.NOTES.name) { NotesScreen(state, { addMaterial(it) }, { set, tab -> openTopic(set, tab) }) { model.addSample { id -> nav.navigate("topic/$id") } } }
            composable(MainTab.ASK.name) {
                TutorScreen(state, model.tutor, { addMaterial() }, ::openUpgrade, ::retry, ::extraLesson, { openTool(model.solve, "solve") }, { openTool(model.paper, "paper") })
            }
            composable(MainTab.ME.name) {
                MeScreen(
                    state,
                    MeLinks(
                        mistakes = { openMistakes(null) },
                        badges = { open("rewards") },
                        exam = ::openPlan,
                        focus = { open("focus") },
                        settings = { open("profile") },
                        pro = { openUpgrade(UpgradeReason.MENU) },
                        save = if (account != null && account.email == null) ({ open("account"); activity?.let { model.signIn(it) } }) else null,
                    ),
                )
            }
            composable("teaching") { TeachScreen(state, { style -> model.updateProfile { it.copy(style = style) } }, model::setLearner, back) }
            composable("addsubject") { NewSubjectScreen(state, model, { goHome() }, back) }
            composable("quizzes?set={set}") { entry ->
                QuizzesScreen(
                    state, entry.arguments?.getString("set"),
                    QuizLinks(
                        quick = { openTopic(it, TopicTab.QUIZ) }, blanks = ::openBlanks, match = ::openMatch, written = { openTool(model.written, "written/${it.set.id}") },
                        exam = ::newExam, mistakes = { openMistakes(null) },
                    ),
                    back,
                )
            }
            composable("words") { WordsScreen(state, { openTopic(it, TopicTab.CARDS) }, model::sawWords, back) }
            composable(
                "topic/{id}?tab={tab}&page={page}&new={new}",
                listOf(navArgument("page") { type = NavType.IntType; defaultValue = 0 }, navArgument("new") { type = NavType.BoolType; defaultValue = false }),
            ) { entry ->
                val full = state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }
                if (full == null) { Gone(goHome); return@composable }
                val topic = state.path.firstOrNull { it.setId == full.set.id }
                val leave = { model.leaveQuiz(full); Unit }
                BackHandler { leave(); back() }
                TopicScreen(
                    state, full, TopicTab.entries.firstOrNull { it.name == entry.arguments?.getString("tab") } ?: TopicTab.LEARN, entry.arguments?.getInt("page") ?: 0,
                    entry.arguments?.getBoolean("new") == true, model, cards, quiz,
                    TopicLinks(
                        ask = { text, here -> model.tutor.askAbout(text, here); open("ask") },
                        edit = { open("set/${full.set.id}") },
                        read = if (full.set.aiWritten) ({ open("lesson/${full.set.id}") }) else null,
                        listen = { openTool(model.podcast, "podcast/${full.set.id}") },
                        ownPages = { addMaterial(AddWay.CAMERA) },
                        matchBook = if (topic == null) null else ({ if (state.isPro) open("path?match=true") else openUpgrade(UpgradeReason.PATH) }),
                        games = { open("quizzes?set=${full.set.id}") },
                        home = { leave(); goHome() },
                        profile = { leave(); goHome(); openTab(MainTab.ME) },
                        mistakes = { leave(); openMistakes(state.mistakes.firstOrNull { it.setId == full.set.id }) },
                        report = { model.reportLesson(full, it) },
                        why = why,
                        lesson = { if (state.setsLeft == 0) openUpgrade(UpgradeReason.SETS) else { model.lessonFrom(full, topic?.id); open("new?way=&topic=") } },
                    ),
                ) { leave(); back() }
            }
            composable("plan") {
                PlanScreen(
                    state,
                    onDate = { d -> model.updateSubject { it.copy(examDate = d, startedOn = state.today) } },
                    onMinutes = { m -> model.updateSubject { it.copy(dailyMinutes = m) } },
                    onRecord = { openRecord(state.subject.id) },
                    onNewExam = ::newExam,
                    onOpenExam = { model.exam.open(it); nav.navigate("exam") },
                    onUpgrade = { openUpgrade(UpgradeReason.MENU) },
                    onRecordExam = { result, next -> model.recordExam(result, state.readiness.overall, next) },
                    onTeaching = { open("teaching") },
                    onBack = back,
                )
            }
            composable("profile") {
                SettingsScreen(
                    state.profile,
                    parts.privacyUrl,
                    onChange = { new ->
                        model.updateProfile {
                            it.copy(
                                reminderOn = new.reminderOn, reminderHour = new.reminderHour, reminderMinute = new.reminderMinute,
                                soundOn = new.soundOn, vibrationOn = new.vibrationOn,
                            )
                        }
                    },
                    teaching = "${state.stageText}. ${state.profile.teachStyle.label} style",
                    email = account?.email,
                    links = SettingsLinks({ open("teaching") }, { open("data") }, { open("help") }, if (account == null) null else ({ open("account") })),
                    testPanel = parts.testPanel,
                    onBack = back,
                )
            }
            composable("account") { SubPage("Save my progress", back) { account?.let { AccountPanel(it, model) } } }
            composable("data") { DataScreen(model::exportJson, { model.deleteEverything() }, account?.email != null, back) }
            composable("ask") {
                Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
                    TutorScreen(state, model.tutor, { addMaterial() }, ::openUpgrade, ::retry, ::extraLesson, {}, {}, onBack = back)
                }
            }
            composable("path?match={match}", listOf(navArgument("match") { type = NavType.BoolType; defaultValue = false })) { entry ->
                val contents by model.contents.collectAsStateWithLifecycle()
                PathScreen(
                    state,
                    model.path,
                    contents,
                    match = entry.arguments?.getBoolean("match") == true,
                    onPhotos = { model.readContents(it) },
                    onContentsUsed = { model.contents.value = Contents() },
                    onLearner = model::setLearner,
                    onOpen = ::openLesson,
                    onStart = ::start,
                    onTest = { model.path.makeTest(); nav.navigate("starttest") },
                    onUpgrade = { openUpgrade(UpgradeReason.PATH) },
                    onBack = { model.path.opened(); back() },
                )
            }
            composable("making") { MakingLessonScreen(model.path, ::openLesson, onBack = { model.path.opened(); back() }) }
            composable("starttest") { StartTestScreen(state, model.path, back) }
            composable("lesson/{id}") { entry ->
                state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { full -> LessonScreen(full, { model.reportLesson(full, it) }, back) }
            }
            composable("help") { HelpScreen(back) }
            composable("upgrade") { UpgradeScreen(reason, state.weakSets.take(3).map { it.set.title }, parts.store, parts.testReset, back) }
            composable("subjects") { SubjectsScreen(state, model, { open("addsubject") }, ::openUpgrade, ::openRecord, back) }
            composable("rewards") { RewardsScreen(state, { color -> model.updateProfile { it.copy(color = color?.name.orEmpty()) } }, ::openRecord, back) }
            composable("record/{id}") { entry ->
                state.data.subjects.firstOrNull { it.id == entry.arguments?.getString("id") }?.let { RecordScreen(state.data.recordOf(it), back) }
            }
            composable("exam") { ExamScreen(state, model.exam, { openRecord(state.subject.id) }, ::openMistakes, back) }
            composable("set/{id}") { entry ->
                state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { full ->
                    SetScreen(full, model, { openTopic(full, TopicTab.CARDS) }, { openTopic(full, TopicTab.QUIZ) }, state.folders, back, onDeleted = { nav.popBackStack(nav.graph.startDestinationId, inclusive = false) })
                }
            }
            composable("solve") { SolveScreen(state, solve, model.solve, model, { openUpgrade(UpgradeReason.SOLVE) }, back) }
            composable("paper") { PaperScreen(state, paper, model.paper, model, { openUpgrade(UpgradeReason.PAPER) }, back) }
            composable("written/{id}") { entry ->
                state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { WrittenScreen(state, it, written, model.written, model, { openUpgrade(UpgradeReason.PAPER) }, back) }
            }
            composable("podcast/{id}") { entry ->
                state.sets.firstOrNull { it.set.id == entry.arguments?.getString("id") }?.let { PodcastScreen(state, it, podcast, model.podcast, model, { openUpgrade(UpgradeReason.PODCAST) }, back) }
            }
            composable("blanks") {
                val set = state.sets.firstOrNull { it.set.id == blanks?.setId }
                BlankScreen(blanks, set, model::answerBlank, model::nextBlank, { set?.let(model::startBlanks) }, back)
            }
            composable("match") {
                val set = state.sets.firstOrNull { it.set.id == match?.setId }
                MatchScreen(match, model::matchTime, model::pickMatch, { set?.let(model::startMatch) }, back)
            }
            composable("focus") { FocusScreen(model.focusTimer, focus, state.day?.focusMinutes ?: 0, { model.stopFocus() }, back) }
            composable("new?way={way}&topic={topic}") { entry ->
                LaunchedEffect(newSet.createdId) {
                    newSet.createdId?.let { id ->
                        nav.navigate("topic/$id?new=true") { popUpTo("new?way={way}&topic={topic}") { inclusive = true } }
                        model.resetNewSet()
                    }
                }
                val topic = state.path.firstOrNull { it.id == entry.arguments?.getString("topic") }
                NewSetScreen(newSet, AddWay.entries.firstOrNull { it.name == entry.arguments?.getString("way") }, topic, state.setsLeft, state.lecturesLeft, state.sets.none { !it.set.sample && !it.set.aiWritten }, model, if (state.isPro) null else ::openUpgrade, onBack = { model.resetNewSet(); back() })
            }
            composable("cards") {
                CardsScreen(
                    cards,
                    state.sets,
                    onFlip = { model.flip() },
                    onRate = model::rate,
                    onQuiz = state.quizSet?.let { set -> { back(); openTopic(set, TopicTab.QUIZ) } },
                    onBack = goHome,
                )
            }
            composable("quiz") {
                QuizScreen(
                    state, quiz, model, why,
                    onAsk = { question ->
                        val here = state.sets.firstOrNull { it.set.id == quiz?.setId }?.pages?.firstOrNull { it.number == question.sourcePage }
                        model.tutor.askAbout("Explain this question: ${question.question}", here)
                        open("ask")
                    },
                    onHome = goHome,
                    onProfile = { goHome(); openTab(MainTab.ME) },
                    onMistakes = { back(); openMistakes(state.mistakes.firstOrNull { it.setId == quiz?.setId }) },
                    onBack = back,
                )
            }
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.toTab() = MainTab.entries.any { it.name == targetState.destination.route }

/** In place of a topic that is not there. A new one is saved within a moment, so the words wait a little. */
@Composable
private fun Gone(onHome: () -> Unit) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1_500); late = true }
    if (late) FixedPage("One moment", onHome) {
        PaceSays("I can't find this topic. Open it again from your class.", Mood.SORRY)
        MainButton("Back to my class", onClick = onHome, icon = R.drawable.ic_home)
    }
}
