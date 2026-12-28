package app.learnstead.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.learnstead.R
import app.learnstead.core.SubjectRating
import app.learnstead.core.Tier
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WIDTH = 1080
private const val HEIGHT = 1350
private val Blue = Color(0xFF1D4ED8)

/** Five stars next to each other, filled from the left up to [filled]. */
fun DrawScope.drawStars(star: Painter, filled: Float, color: Color, rest: Color, side: Float = size.height) {
    fun row(tint: Color) = repeat(5) { i ->
        translate(left = i * side) { with(star) { draw(Size(side, side), colorFilter = ColorFilter.tint(tint)) } }
    }
    row(rest)
    if (filled > 0) clipRect(right = filled * side) { row(color) }
}

/** The picture that students send to others. It is drawn at a fixed size, so it looks the same from every phone. */
@Composable
fun rememberShareCard(subject: String, tier: Tier?, rating: SubjectRating, questions: Int): ImageBitmap {
    val measurer = rememberTextMeasurer()
    val star = painterResource(R.drawable.ic_star)
    val trophy = painterResource(R.drawable.ic_trophy)
    val font = MaterialTheme.typography.headlineMedium.fontFamily
    return remember(subject, tier, rating, questions) {
        ImageBitmap(WIDTH, HEIGHT).also { image ->
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
                fun line(text: String, top: Float, size: Int, color: Color = Color.White, weight: FontWeight = FontWeight.Bold) {
                    val style = TextStyle(color, size.sp, weight, fontFamily = font, textAlign = TextAlign.Center)
                    val width = WIDTH - 160
                    val shown = measurer.measure(
                        text, style, TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
                        constraints = Constraints.fixedWidth(width), layoutDirection = layoutDirection, density = this,
                    )
                    drawText(shown, topLeft = Offset(80f, top))
                }
                val pale = Color.White.copy(alpha = 0.8f)
                drawRect(Blue)
                // The lanes of a running track.
                listOf(0f, 70f, 140f).forEach { drawCircle(Color.White.copy(alpha = 0.06f), 620f - it, Offset(WIDTH / 2f, 520f)) }
                line("Learnstead", 70f, 52)
                line(subject, 165f, 84)

                val medal = tier?.color ?: Color(0xFFFFC53D)
                drawRoundRect(medal, Offset(200f, 330f), Size(330f, 330f), CornerRadius(100f))
                translate(270f, 400f) { with(if (tier == null) star else trophy) { draw(Size(190f, 190f), colorFilter = ColorFilter.tint(Ink)) } }
                drawPace(Offset(770f, 480f), 125f, Mood.CHEER)

                line(tier?.let { "${it.label} badge" } ?: "My rating", 710f, 60, medal)
                translate(WIDTH / 2f - 275f, 820f) {
                    drawStars(star, rating.stars.toFloat(), Kind.CARDS.bright, Color.White.copy(alpha = 0.25f), side = 110f)
                }
                line(rating.label, 960f, 110)
                line("${count(questions, "question")} answered", 1115f, 46, pale, FontWeight.Medium)
                line("Made with Learnstead, the study app", 1240f, 36, pale, FontWeight.Medium)
            }
        }
    }
}

private suspend fun save(context: Context, picture: Bitmap): File = withContext(Dispatchers.IO) {
    val file = File(File(context.cacheDir, "shared").apply { mkdirs() }, "learnstead-rating.png")
    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    file
}

/** Opens Android's own share sheet. Returns false when that is not possible. */
suspend fun sharePicture(context: Context, picture: Bitmap, text: String): Boolean = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", save(context, picture))
    val send = Intent(Intent.ACTION_SEND).setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The clip lets the share sheet show the picture.
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, null))
    true
} catch (_: IOException) {
    false
} catch (_: ActivityNotFoundException) {
    false
}
