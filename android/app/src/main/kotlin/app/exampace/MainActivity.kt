package app.exampace

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.exampace.ui.ExamPaceUi
import app.exampace.ui.StudyViewModel

class MainActivity : ComponentActivity() {
    private val app get() = application as ExamPaceApp
    private val model: StudyViewModel by viewModels {
        viewModelFactory { initializer { StudyViewModel(app.repository, app.pageReader, app.store) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val parts = app.parts(onTimeChanged = model::refresh)
        setContent { ExamPaceUi(model, parts) }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }
}
