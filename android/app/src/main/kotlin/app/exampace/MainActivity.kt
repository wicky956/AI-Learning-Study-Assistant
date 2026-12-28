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
    private val model: StudyViewModel by viewModels {
        val app = application as ExamPaceApp
        viewModelFactory { initializer { StudyViewModel(app.repository, app.pageReader) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ExamPaceUi(model) }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }
}
