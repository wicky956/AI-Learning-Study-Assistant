package app.learnstead.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.learnstead.R
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The photographed pages, before they are read. */
class PagePhotos(
    val pages: List<Uri>,
    val max: Int,
    /** Opens the camera. It can take several pages in one go, and the button can be used again for more. */
    val take: () -> Unit,
    val choose: () -> Unit,
    val remove: (Uri) -> Unit,
    val clear: () -> Unit,
) {
    val full get() = pages.size >= max
}

/**
 * Collects photos of up to [max] pages. Google's scanner takes many pages in a row, straightens them and needs no
 * camera permission. On phones without it, the phone's own camera takes one page at a time.
 */
@Composable
fun rememberPagePhotos(max: Int, onChange: () -> Unit): PagePhotos {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var pages by rememberSaveable { mutableStateOf(ArrayList<Uri>()) }
    var file by rememberSaveable { mutableStateOf<Uri?>(null) }

    fun set(new: List<Uri>) {
        pages = ArrayList(new.distinct().take(max))
        onChange()
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> file?.takeIf { taken }?.let { set(pages + it) } }
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages?.map { it.imageUri }?.let { set(pages + it) }
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxOf(2, max))) { if (it.isNotEmpty()) set(pages + it) }

    // The picker for several photos does not work with a limit of one.
    val single = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { set(listOf(it)) } }

    fun ownCamera() {
        val uri = newPhotoFile(context)
        file = uri
        try {
            camera.launch(uri)
        } catch (_: android.content.ActivityNotFoundException) {
            // This device has no camera app. The button for the gallery is next to this one.
        }
    }

    return PagePhotos(
        pages, max,
        take = {
            val options = GmsDocumentScannerOptions.Builder().setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG).setPageLimit(max - pages.size).setGalleryImportAllowed(false).build()
            val started = activity?.let { runCatching { GmsDocumentScanning.getClient(options).getStartScanIntent(it) }.getOrNull() }
            if (started == null) ownCamera()
            else started
                .addOnSuccessListener { sender -> runCatching { scanner.launch(IntentSenderRequest.Builder(sender).build()) }.onFailure { ownCamera() } }
                .addOnFailureListener { ownCamera() }
        },
        choose = { (if (max == 1) single else gallery).launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        remove = { gone -> set(pages - gone) },
        clear = { set(emptyList()) },
    )
}

/** Small pictures of the pages in their order, each with a button to take it out, and one more to go on. */
@Composable
fun PageStrip(photos: PagePhotos, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(photos.pages.size, scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Row(Modifier.horizontalScroll(scroll).padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        photos.pages.forEachIndexed { i, uri ->
            key(uri) {
                Box(Modifier.size(104.dp, 138.dp).pop().semantics { contentDescription = "Page ${i + 1}" }) {
                    PageImage(uri, Modifier.fillMaxSize().padding(top = 6.dp, end = 6.dp).clip(RoundedCornerShape(14.dp)).border(1.5.dp, colors.outlineVariant, RoundedCornerShape(14.dp)))
                    Text(
                        "${i + 1}", Modifier.align(Alignment.BottomStart).padding(8.dp).background(colors.vivid, CircleShape).padding(horizontal = 9.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.onTertiary,
                    )
                    Box(Modifier.align(Alignment.TopEnd).size(48.dp).clickable(enabled = enabled, role = Role.Button) { photos.remove(uri) }) {
                        // The cross is small, but the area to touch is not.
                        Box(Modifier.align(Alignment.TopEnd).size(26.dp).background(colors.onSurface, CircleShape).semantics { contentDescription = "Remove page ${i + 1}" }, Alignment.Center) {
                            Text("×", color = colors.background, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (!photos.full) {
            Push(photos.take, Modifier.size(104.dp, 136.dp), edge = colors.outlineVariant.darker(0.06f), line = colors.primary, enabled = enabled) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Art(R.drawable.art_camera, 38.dp)
                    Text(if (photos.pages.isEmpty()) "First page" else "Next page", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.primary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun PageImage(uri: Uri, modifier: Modifier) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    decoder.setTargetSampleSize(max(1, info.size.width / 320))
                }
            }.getOrNull()
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
        val shown = image
        if (shown == null) Art(R.drawable.art_photo, 34.dp, Modifier.graphicsLayer { alpha = 0.6f })
        else Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

private val KEEP_PHOTOS = TimeUnit.HOURS.toMillis(24)

private fun newPhotoFile(context: Context): Uri {
    val folder = File(context.cacheDir, "photos").apply { mkdirs() }
    val now = System.currentTimeMillis()
    // The pages of this set are still needed, so only photos from another day go.
    folder.listFiles()?.forEach { if (it.lastModified() < now - KEEP_PHOTOS) it.delete() }
    return FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "$now.jpg"))
}
