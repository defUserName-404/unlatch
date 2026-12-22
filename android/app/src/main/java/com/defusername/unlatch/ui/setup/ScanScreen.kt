package com.defusername.unlatch.ui.setup

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.defusername.unlatch.R
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.ui.components.Brass
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.StepBar
import com.defusername.unlatch.ui.components.StepPage
import java.util.concurrent.Executors

/** Reads the computer's QR code. Pictures are checked in memory on this phone and never stored. */
@Composable
fun ScanScreen(bar: StepBar, platform: Platform, onCode: (String) -> Unit, onType: () -> Unit) =
    StepPage(
        bar, "Scan the code", whereIsTheCode(platform),
        foot = { SecondButton("Type the code instead", icon = R.drawable.ic_keyboard, onClick = onType) },
    ) {
        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current
        val view = remember {
            // COMPATIBLE draws like any other view, so the rounded corners can clip it.
            PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
        }
        var problem by remember { mutableStateOf<String?>(null) }

        DisposableEffect(lifecycle) {
            val worker = Executors.newSingleThreadExecutor()
            val cameras = ProcessCameraProvider.getInstance(context)
            var finished = false
            fun onText(text: String) = view.post {
                if (finished) return@post
                val code = LinkCode.fromQr(text)
                if (code == null) {
                    problem = "That is not an Unlatch code."
                } else {
                    finished = true
                    onCode(code)
                }
            }
            cameras.addListener({
                if (finished) return@addListener
                val preview = Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider }
                val analysis = ImageAnalysis.Builder().build().apply {
                    setAnalyzer(worker) { image -> image.use { readQr(it)?.let(::onText) } }
                }
                runCatching {
                    cameras.get().bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }.onFailure { problem = "The camera did not start. Go back and type the code." }
            }, context.mainExecutor)
            onDispose {
                finished = true
                if (cameras.isDone) runCatching { cameras.get().unbindAll() }
                worker.shutdown()
            }
        }

        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(36.dp))) {
            AndroidView({ view }, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().padding(52.dp)) { drawCorners() }
        }
        problem?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
    }

internal fun whereIsTheCode(platform: Platform) =
    if (platform == Platform.MAC) "On your Mac, click Unlatch in the menu bar, then Show Link Code."
    else "It's in the Unlatch window on your computer. Find it under Unlatch in your apps."

/** Shows where the code should be. */
private fun DrawScope.drawCorners() {
    val round = 32.dp.toPx()
    val length = 18.dp.toPx()
    val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
    val corner = Path().apply {
        moveTo(0f, round + length)
        lineTo(0f, round)
        arcTo(Rect(0f, 0f, 2 * round, 2 * round), 180f, 90f, false)
        lineTo(round + length, 0f)
    }
    for (x in listOf(1f, -1f)) for (y in listOf(1f, -1f)) scale(x, y) { drawPath(corner, Brass, style = stroke) }
}

/** Only brightness is needed, which is plane 0. */
private fun readQr(image: ImageProxy): String? {
    val plane = image.planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
    return QrReader.read(bytes, plane.rowStride, image.width, image.height)
}
