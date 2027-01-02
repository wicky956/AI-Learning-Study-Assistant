package app.learnstead.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.sound.Sound
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun LocalDate.pretty(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

fun count(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** A page above the tabs, with a back button. [bottom] stays in reach at the end of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubPage(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    /** Something is being made. There is no way back until it is done or has failed. */
    busy: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) = StarPage {
    BackHandler(busy) { }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (!busy) IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
                },
                actions = actions,
            )
        },
        bottomBar = {
            if (bottom != null) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding(), content = bottom)
            }
        },
    ) { padding ->
        PageEntrance {
            WithNotices(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().scrolls().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = content,
                )
            }
        }
    }
}

/** A white card on the page, with a thin line and a darker edge below, like something you can pick up. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().rise().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
)

@Composable
fun PanelTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.semantics { heading() },
)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** The words of a button, with a small sign in front that shows what it does. */
@Composable
private fun ButtonText(text: String, @DrawableRes icon: Int?, space: Dp, style: TextStyle, weight: FontWeight) =
    Row(Modifier.padding(horizontal = 14.dp, vertical = space), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(18.dp))
        Text(text, Modifier.weight(1f, fill = false), style = style, fontWeight = weight, textAlign = TextAlign.Center)
    }

/** The one thing to do next on a page. */
@Composable
fun MainButton(text: String, enabled: Boolean = true, shine: Boolean = false, modifier: Modifier = Modifier, sound: Sound? = Sound.TAP, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, modifier.fillMaxWidth(), colors.vivid, content = colors.onTertiary, enabled = enabled, face = Modifier.shine(shine && enabled), sound = sound) {
        ButtonText(text, icon, 12.5.dp, MaterialTheme.typography.titleMedium, FontWeight.Bold)
    }
}

@Composable
fun SecondButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, modifier.fillMaxWidth(), colors.surfaceContainerLow, colors.outlineVariant.darker(0.06f), colors.primary, enabled, line = colors.outlineVariant) {
        ButtonText(text, icon, 14.dp, MaterialTheme.typography.titleSmall, FontWeight.SemiBold)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamDateDialog(date: LocalDate?, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The picker works in UTC days, so the date is converted in UTC as well.
    fun millis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date?.takeIf { it.isAfter(today) }?.let(::millis),
        initialDisplayedMonthMillis = millis(date?.takeIf { it.isAfter(today) } ?: today),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis > millis(today)
            override fun isSelectableYear(year: Int) = year in today.year..today.year + 3
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    onDismiss()
                },
            ) { Text("Set date") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

/** A field for a long text. It stops growing at some point and then shows, like every other box, that there is more. */
@Composable
fun LongField(value: String, onChange: (String) -> Unit, label: String, enabled: Boolean = true, minLines: Int = 3, visualTransformation: VisualTransformation = VisualTransformation.None) {
    val touch = remember { MutableInteractionSource() }
    val active by touch.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val none = Color.Transparent
    // The line stands around the part in sight, so it is drawn here and not by the field.
    Box(Modifier.fillMaxWidth().border(if (active) 2.dp else 1.dp, if (active) colors.primary else colors.outline, MaterialTheme.shapes.medium).clip(MaterialTheme.shapes.medium).heightIn(max = 260.dp)) {
        TextField(
            value, onChange, Modifier.fillMaxWidth().scrolls(top = 10.dp, more = More.FADE), enabled = enabled, minLines = minLines, label = { Text(label) }, interactionSource = touch, visualTransformation = visualTransformation,
            colors = TextFieldDefaults.colors(focusedContainerColor = none, unfocusedContainerColor = none, disabledContainerColor = none, focusedIndicatorColor = none, unfocusedIndicatorColor = none, disabledIndicatorColor = none),
        )
    }
}
