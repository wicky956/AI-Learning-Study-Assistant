package app.learnstead

import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.learnstead.account.SaveWorker
import app.learnstead.focus.FocusNotice
import app.learnstead.ui.LearnsteadUi

class MainActivity : ComponentActivity() {
    private val app get() = application as LearnsteadApp
    private val model get() = app.model

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The volume keys then change the volume of the app's sounds, also while none is playing.
        volumeControlStream = AudioManager.STREAM_MUSIC
        val parts = app.parts(onTimeChanged = model::refresh, onReset = model.path::forget)
        setContent { LearnsteadUi(model, parts) }
    }

    override fun onResume() {
        super.onResume()
        app.keepGoing.back()
        model.refresh()
    }

    override fun onPause() {
        super.onPause()
        if (!isChangingConfigurations) app.keepGoing.leaving()
    }

    override fun onStart() {
        super.onStart()
        FocusNotice.back(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) app.keepGoing.gone()
        FocusNotice.leave(this, app.focusTimer.focus.value)
        if (app.accounts?.session != null) SaveWorker.schedule(this)
    }
}
