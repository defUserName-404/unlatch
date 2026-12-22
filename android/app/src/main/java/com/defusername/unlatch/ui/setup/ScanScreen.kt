package com.defusername.unlatch.ui.setup

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.ui.components.TaskPage
import java.util.concurrent.Executors

/** Reads the computer's QR code. Pictures are checked in memory on this phone and never stored. */
@Composable
fun ScanScreen(onCode: (String) -> Unit, onBack: () -> Unit) =
    TaskPage("Scan the QR code", "Point the camera at the QR code on your computer.", onBack) {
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

        AndroidView({ view }, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)))
        problem?.let { Text(it, Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.error) }
    }

/** Only brightness is needed, which is plane 0. */
private fun readQr(image: ImageProxy): String? {
    val plane = image.planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
    return QrReader.read(bytes, plane.rowStride, image.width, image.height)
}
