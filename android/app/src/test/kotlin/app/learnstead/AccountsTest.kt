package app.learnstead

import android.app.Activity
import app.learnstead.account.AccountServer
import app.learnstead.account.Accounts
import app.learnstead.account.GoogleIdentity
import app.learnstead.account.GoogleSignIn
import app.learnstead.account.PretendAccountServer
import app.learnstead.account.SavedProgress
import app.learnstead.core.Rating
import app.learnstead.core.SourcePage
import app.learnstead.data.StudyException
import app.learnstead.data.StudyRepository
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Two phones of one student. */
@RunWith(RobolectricTestRunner::class)
class AccountsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val activity = Robolectric.buildActivity(Activity::class.java).get()
    private val clock = TestClock()
    private val online = PretendAccountServer(context.getSharedPreferences("server", 0))
    private var failure: StudyException? = null
    private val server = object : AccountServer by online {
        override suspend fun save(session: String, data: String, base: String?, replace: Boolean): String {
            failure?.let { throw it }
            return online.save(session, data, base, replace)
        }
        override suspend fun load(session: String, base: String?): SavedProgress? {
            failure?.let { throw it }
            return online.load(session, base)
        }
    }

    private inner class Phone(name: String) {
        val repository: StudyRepository = repository(context, clock)
        val accounts = Accounts(
            object : GoogleSignIn { override suspend fun ask(activity: Activity, nonce: String) = GoogleIdentity("test-sara", "sara@example.com") },
            server, repository.backup, context.getSharedPreferences(name, 0), { name }, now = { clock.instant() },
        )
        val state get() = accounts.state.value
        suspend fun data() = repository.data.first()
        suspend fun study() {
            val card = data().sets.first().cards.first()
            repository.rateCard(card.id, Rating.GOOD)
        }
    }

    private suspend fun studied() = Phone("one").apply {
        repository.createProfile(profile(), subject())
        repository.createSet("Cells", "Notes", listOf(SourcePage(1, "Mitochondria release energy from glucose during respiration \"always\" \u00e9.")))
        study()
        repository.answerQuestion(data().sets.first().questions.first().id, 1)
        repository.finishQuiz(data().sets.first().set.id, 3, 10)
        repository.askTutor("Why?", app.learnstead.data.TutorMode.GUIDE, deep = false)
        accounts.signIn(activity)
    }

    @Test
    fun everythingComesBackOnANewPhoneExceptTheAge() = runBlocking {
        val one = studied()
        assertNull(one.state.message)
        assertEquals(clock.instant(), one.state.savedAt)
        val two = Phone("two")
        two.accounts.signIn(activity, age = 33)
        val before = one.data()
        val after = two.data()
        assertEquals(33, after.profile!!.age)
        assertEquals(before.copy(profile = before.profile!!.copy(age = 33)), after)
        assertTrue(after.messages.isNotEmpty() && after.quizResults.isNotEmpty() && after.days.isNotEmpty())
        // The restored phone can go on writing, also in tables that count their rows.
        two.repository.finishQuiz(after.sets.first().set.id, 5, 10)
        assertEquals(2, two.data().quizResults.size)
    }

    @Test
    fun aPhoneWithoutChangesTakesTheNewerProgressAndOtherwiseTheStudentChooses() = runBlocking {
        val one = studied()
        val two = Phone("two").apply { accounts.signIn(activity, age = 20) }
        two.study()
        assertTrue(two.accounts.save())

        // Opening the app on another day is not a change.
        clock.advance(Duration.ofDays(1))
        one.repository.startDay()
        one.accounts.check(20)
        assertNull(one.state.choice)
        assertEquals(two.data().sets, one.data().sets)

        two.study()
        assertTrue(two.accounts.save())
        one.repository.updateProfile { it.copy(points = 500) }
        assertTrue(one.accounts.save())
        assertNotNull(one.state.choice)
        assertEquals(500, one.data().profile!!.points)
        one.accounts.choose(useSaved = false, age = 20)
        assertNull(one.state.choice)

        clock.advance(Duration.ofHours(1))
        two.accounts.check(20)
        assertEquals(500, two.data().profile!!.points)
    }

    @Test
    fun nothingIsLostWithoutAConnectionOrWhenTheSessionEnds() = runBlocking {
        val one = studied()
        one.study()
        failure = StudyException("offline")
        assertFalse(one.accounts.save())
        assertNull(one.state.message)
        failure = StudyException("down", status = 500)
        assertFalse(one.accounts.save())
        failure = null
        assertTrue(one.accounts.save())

        failure = StudyException("signed out", status = 401)
        one.study()
        assertTrue(one.accounts.save())
        assertNull(one.state.email)
        assertNotNull(one.state.message)
        assertEquals(1, one.data().sets.size)
    }

    @Test
    fun aCopyFromANewerOrOlderAppIsHandled() = runBlocking {
        val one = studied()
        val copy = one.repository.backup.make()!!.data
        fun repack(change: (String) -> String): String {
            val text = java.util.zip.GZIPInputStream(java.util.Base64.getDecoder().decode(copy).inputStream()).readBytes().decodeToString()
            val bytes = java.io.ByteArrayOutputStream()
            java.util.zip.GZIPOutputStream(bytes).use { it.write(change(text).toByteArray()) }
            return java.util.Base64.getEncoder().encodeToString(bytes.toByteArray())
        }
        val newer = repack { it.replace(Regex("\"version\":\\d+"), "\"version\":99") }
        assertThrows(StudyException::class.java) { runBlocking { one.repository.backup.restore(newer, 20) } }
        assertThrows(StudyException::class.java) { runBlocking { one.repository.backup.restore("AAAA", 20) } }
        assertEquals(1, one.data().sets.size)

        val older = repack { it.replace(Regex("\"version\":\\d+"), "\"version\":7").replace(Regex(",\"soundOn\":1"), "") }
        val two = Phone("two")
        two.repository.backup.restore(older, 20)
        assertTrue(two.data().profile!!.soundOn)
    }
}
