package app.learnstead

import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.learnstead.account.SaveWorker
import app.learnstead.focus.FocusNotice
import app.learnstead.ui.LearnsteadUi
import app.learnstead.ui.StudyViewModel

class MainActivity : ComponentActivity() {
    private val app get() = application as LearnsteadApp
    private val model: StudyViewModel by viewModels {
        viewModelFactory { initializer { StudyViewModel(app.repository, app.pageReader, app.store, app.accounts, app.focusTimer, app.recorder, app.transcriber) } }
    }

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
        model.refresh()
    }

    override fun onStart() {
        super.onStart()
        FocusNotice.back(this)
    }

    override fun onStop() {
        super.onStop()
        FocusNotice.leave(this, app.focusTimer.focus.value)
        if (app.accounts?.session != null) SaveWorker.schedule(this)
    }
}
