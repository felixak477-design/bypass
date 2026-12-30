package com.bypass.browser

import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.VideoRecordEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CameraYellow = Color(0xFFFFD928)

@Composable
fun InternalCamera(onClose: () -> Unit, onOpenImage: (Uri) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var ready by remember { mutableStateOf(false) }
    var flashOn by remember { mutableStateOf(false) }
    var ratio by remember { mutableStateOf("4:3") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var selectedMode by remember { mutableStateOf("AI CAM") }
    var latestPhoto by remember { mutableStateOf<Uri?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var recordingNow by remember { mutableStateOf(false) }

    fun bindCamera() {
        val view = previewView ?: return
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()
                val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
                val video = VideoCapture.withOutput(recorder)
                provider.unbindAll()
                val bound = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture, video)
                camera = bound
                capture = imageCapture
                videoCapture = video
                bound.cameraControl.enableTorch(flashOn && lensFacing == CameraSelector.LENS_FACING_BACK)
                bound.cameraControl.setZoomRatio(zoom)
                ready = true
            } catch (e: Exception) {
                ready = false
                Toast.makeText(context, "Camera unavailable: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(previewView, lensFacing) { if (previewView != null) bindCamera() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            // Camera controls
            Row(
                Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("×", color = Color.White, fontSize = 34.sp, modifier = Modifier.clickable { onClose() })
                Text(if (flashOn) "ϟ" else "ϟ̸", color = if (flashOn) CameraYellow else Color.White, fontSize = 29.sp,
                    modifier = Modifier.clickable { flashOn = !flashOn; camera?.cameraControl?.enableTorch(flashOn && lensFacing == CameraSelector.LENS_FACING_BACK) })
                Box(
                    Modifier.size(width = 76.dp, height = 44.dp).clip(CircleShape).background(Color(0xFF171717)).clickable { ratio = if (ratio == "4:3") "16:9" else "4:3" },
                    contentAlignment = Alignment.Center
                ) { Text("⌃", color = Color.White, fontSize = 26.sp) }
                Text("◉̸", color = Color.White, fontSize = 27.sp)
                Text(ratio, color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable { ratio = if (ratio == "4:3") "16:9" else "4:3" })
            }

            // Live camera view with exposure guide and zoom selector
            Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx -> PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewView = this
                    } }
                )
                if (!ready) CircularProgressIndicator(Modifier.align(Alignment.Center), color = CameraYellow)
                Row(
                    Modifier.align(Alignment.Center).fillMaxWidth(0.58f).height(3.dp).background(Color.White.copy(alpha = 0.85f)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.size(19.dp).clip(CircleShape).background(CameraYellow).padding(4.dp).background(Color.White, CircleShape))
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).clip(CircleShape)
                        .background(Color(0xAA252525)).padding(horizontal = 18.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1f, 2f).forEach { value ->
                        Text(
                            if (value == 1f) "1x" else "2",
                            color = if (zoom == value) CameraYellow else Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                zoom = value
                                camera?.cameraControl?.setZoomRatio(value)
                            }
                        )
                    }
                }
            }

            // Camera modes
            Row(
                Modifier.fillMaxWidth().height(72.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(30.dp)
            ) {
                listOf("C Portrait", "Video", "AI CAM", "Portrait", "Super").forEach { mode ->
                    Text(
                        mode,
                        color = if (selectedMode == mode) CameraYellow else Color.White.copy(alpha = 0.8f),
                        fontSize = 18.sp,
                        fontWeight = if (selectedMode == mode) FontWeight.Bold else FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        modifier = Modifier.clickable { selectedMode = mode }
                    )
                }
                Text("☰", color = Color.White, fontSize = 26.sp)
            }

            // Gallery thumbnail, shutter and camera switch
            Row(
                Modifier.fillMaxWidth().height(156.dp).padding(horizontal = 48.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF292929)).clickable { latestPhoto?.let(onOpenImage) },
                    contentAlignment = Alignment.Center
                ) {
                    if (latestPhoto != null) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx -> android.widget.ImageView(ctx).apply {
                                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                                setImageURI(latestPhoto)
                            } },
                            update = { it.setImageURI(latestPhoto) }
                        )
                    } else Text("▧", color = Color.White, fontSize = 28.sp)
                }

                Box(
                    Modifier.size(104.dp).clip(CircleShape).background(if (recordingNow) Color.Red else Color.White).padding(5.dp)
                        .clip(CircleShape).background(Color.Black).padding(3.dp).clip(CircleShape).background(if (recordingNow) Color.Red else Color.White)
                        .clickable {
                            if (selectedMode == "Video") {
                                if (recordingNow) { recording?.stop(); recording = null; recordingNow = false }
                                else {
                                    val video = videoCapture
                                    if (video != null) {
                                        val name = "BYPASS_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
                                        val values = ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, name); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4"); put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/BYPASS") }
                                        val output = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(values).build()
                                        recording = video.output.prepareRecording(context, output).start(ContextCompat.getMainExecutor(context)) { event ->
                                            if (event is VideoRecordEvent.Start) recordingNow = true
                                            if (event is VideoRecordEvent.Finalize) {
                                                recordingNow = false; recording = null
                                                if (!event.hasError()) { latestPhoto = event.outputResults.outputUri; Toast.makeText(context, "Video saved to Movies/BYPASS", Toast.LENGTH_SHORT).show() }
                                                else Toast.makeText(context, "Video recording failed", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    } else Toast.makeText(context, "Camera is starting", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                val imageCapture = capture
                                if (imageCapture == null) Toast.makeText(context, "Camera is starting", Toast.LENGTH_SHORT).show()
                                else {
                                    val name = "BYPASS_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
                                    val values = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BYPASS") }
                                    val options = ImageCapture.OutputFileOptions.Builder(context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build()
                                    imageCapture.takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(result: ImageCapture.OutputFileResults) { result.savedUri?.let { latestPhoto = it }; Toast.makeText(context, "Photo saved to Pictures/BYPASS", Toast.LENGTH_SHORT).show() }
                                        override fun onError(exception: ImageCaptureException) { Toast.makeText(context, "Could not save photo: ${exception.message}", Toast.LENGTH_LONG).show() }
                                    })
                                }
                            }
                        }
                )

                Box(
                    Modifier.size(62.dp).clip(CircleShape).background(Color(0xFF171717)).clickable {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                        flashOn = false
                    },
                    contentAlignment = Alignment.Center
                ) { Text("⟳", color = Color.White, fontSize = 39.sp) }
            }
        }

        // Small exit affordance; tap the top-left camera control area to leave via system Back.
    }
}
