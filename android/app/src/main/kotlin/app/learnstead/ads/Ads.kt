package app.learnstead.ads

import android.app.Activity
import androidx.compose.runtime.Composable

/** Ads for the free version. They never appear inside a quiz, flashcards, a practice exam or a chat. */
interface Ads {
    /** Asks for consent where the law needs it and gets ready. Does nothing the second time. */
    fun prepare(activity: Activity, age: Int)

    /** One ad between the panels of a page. It takes no space until an ad has loaded. */
    @Composable
    fun Panel()

    /** Shows a video ad. True when the student watched enough of it to earn the reward. */
    suspend fun showRewarded(activity: Activity): Boolean

    /** True where the student may change the consent later. */
    val hasPrivacyChoices: Boolean
    fun showPrivacyChoices(activity: Activity)
}
