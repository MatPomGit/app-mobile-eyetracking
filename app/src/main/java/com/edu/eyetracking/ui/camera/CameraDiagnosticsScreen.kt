package com.edu.eyetracking.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.edu.eyetracking.measurement.CameraDiagnosticReport
import com.edu.eyetracking.measurement.CameraAcquisitionAdapter
import com.edu.eyetracking.measurement.CameraStreamProvenance
import com.edu.eyetracking.measurement.CameraStreamState
import com.edu.eyetracking.BuildConfig
import java.io.IOException
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CameraDiagnosticsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<CameraAcquisitionAdapter?>(null) }
    val provenance = remember {
        val profile = "v1-android-api-${Build.VERSION.SDK_INT}-${Build.MANUFACTURER}-${Build.MODEL}"
            .replace(Regex("[^A-Za-z0-9_.-]"), "-")
        CameraStreamProvenance(BuildConfig.GIT_COMMIT_SHA, BuildConfig.VERSION_NAME, profile)
    }
    var report by remember { mutableStateOf<CameraDiagnosticReport?>(null) }
    var status by remember { mutableStateOf("Kamera wyłączona.") }
    var exportInProgress by remember { mutableStateOf(false) }

    fun start() {
        report = null
        status = "Łączenie z przednią kamerą…"
        session = CameraAcquisitionAdapter(provenance).apply { start() }
    }
    fun stop(message: String, reason: CameraStreamState = CameraStreamState.STOPPED) {
        val finished = session ?: return
        when (reason) {
            CameraStreamState.PAUSED -> finished.pause()
            CameraStreamState.CAMERA_UNAVAILABLE -> finished.markUnavailable()
            CameraStreamState.PERMISSION_DENIED -> finished.denyPermission()
            else -> finished.stop()
        }
        report = finished.report()
        session = null
        status = message
    }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        else if (!granted) {
            report = CameraAcquisitionAdapter(provenance).apply { denyPermission() }.report()
            status = "Brak zgody na kamerę. Możesz włączyć zgodę w ustawieniach Androida."
        }
    }
    val createReport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val snapshot = report
        if (uri == null) {
            exportInProgress = false
            status = "Anulowano zapis raportu."
        } else if (snapshot != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    try {
                        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
                        stream.bufferedWriter(Charsets.UTF_8).use { it.write(snapshot.toJson()) }
                        true
                    } catch (_: IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    } catch (_: IllegalArgumentException) {
                        false
                    }
                }
                exportInProgress = false
                status = if (saved) "Zapisano raport JSON." else "Zapis nie powiódł się. Spróbuj ponownie."
            }
        } else {
            exportInProgress = false
            status = "Sesja wygasła przed zapisem. Uruchom diagnostykę ponownie."
        }
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                stop("Kamera zatrzymana po przejściu w tło.", CameraStreamState.PAUSED)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Diagnostyka przedniej kamery", style = MaterialTheme.typography.headlineSmall)
        Text("Podgląd i kadencja klatek. Aplikacja nie zapisuje obrazu i nie mierzy kierunku wzroku.")
        Text(status)
        val active = session
        if (active == null) {
            Button(
                enabled = !exportInProgress,
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    ) start() else requestPermission.launch(Manifest.permission.CAMERA)
                },
            ) { Text("Włącz przednią kamerę") }
            report?.let { snapshot ->
                Text("Przyjęte klatki: ${snapshot.acceptedFrames}. Odrzucone znaczniki czasu: ${snapshot.ignoredTimestamps}. Nieprawidłowa geometria: ${snapshot.rejectedGeometry}. Nieczytelne klatki: ${snapshot.rejectedImages}.")
                snapshot.deliveredFramesPerSecond?.let { fps ->
                    Text("Średnia kadencja dostarczonych klatek: %.1f kl./s".format(fps))
                }
                Button(
                    enabled = !exportInProgress,
                    onClick = {
                        exportInProgress = true
                        createReport.launch("diagnostyka-kamery.json")
                    },
                ) { Text("Zapisz raport JSON") }
            }
        } else {
            Button(onClick = { stop("Kamera zatrzymana.") }) { Text("Zatrzymaj") }
            FrontCameraPreview(
                active,
                onStreaming = {
                    if (session === active) status = "Działa podgląd przedniej kamery."
                },
                onFailure = {
                    if (session === active) {
                        stop("Przednia kamera jest niedostępna. Sprawdź uprawnienia i spróbuj ponownie.",
                            CameraStreamState.CAMERA_UNAVAILABLE)
                    }
                },
            )
        }
    }
}

@Composable
private fun FrontCameraPreview(
    acquisition: CameraAcquisitionAdapter,
    onStreaming: () -> Unit,
    onFailure: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember(context, acquisition) { LifecycleCameraController(context) }
    val view = remember(context, acquisition) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().height(220.dp))

    DisposableEffect(controller, owner, view) {
        var disposed = false
        var state: LiveData<CameraState>? = null
        val cameraObserver = Observer<CameraState> { value -> if (value?.error != null) onFailure() }
        val previewObserver = Observer<PreviewView.StreamState> { value ->
            if (value == PreviewView.StreamState.STREAMING) onStreaming()
        }
        val executor = ContextCompat.getMainExecutor(context)
        val ready = controller.initializationFuture
        ready.addListener({
            if (!disposed) {
                try {
                    ready.get()
                    val selector = CameraSelector.DEFAULT_FRONT_CAMERA
                    if (!controller.hasCamera(selector)) {
                        onFailure()
                    } else {
                        controller.cameraSelector = selector
                        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                        controller.setImageAnalysisBackpressureStrategy(
                            ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                        )
                        controller.setImageAnalysisAnalyzer(executor, ImageAnalysis.Analyzer { image ->
                            try {
                                if (!disposed) {
                                    acquisition.acceptFrame(
                                        image.imageInfo.timestamp,
                                        image.imageInfo.rotationDegrees,
                                        image.width,
                                        image.height,
                                        image.format == ImageFormat.YUV_420_888 &&
                                            image.planes.size == 3 &&
                                            image.planes.all { it.buffer.hasRemaining() },
                                    )
                                }
                            } finally {
                                image.close()
                            }
                        })
                        view.controller = controller
                        controller.bindToLifecycle(owner)
                        state = controller.cameraInfo?.cameraState
                        state?.observe(owner, cameraObserver)
                        view.previewStreamState.observe(owner, previewObserver)
                    }
                } catch (_: RuntimeException) {
                    onFailure()
                } catch (_: ExecutionException) {
                    onFailure()
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    onFailure()
                }
            }
        }, executor)
        onDispose {
            disposed = true
            if (acquisition.snapshot().state in listOf(CameraStreamState.ACTIVE, CameraStreamState.INVALID_FRAME)) {
                acquisition.stop()
            }
            view.previewStreamState.removeObserver(previewObserver)
            state?.removeObserver(cameraObserver)
            controller.clearImageAnalysisAnalyzer()
            view.controller = null
            controller.unbind()
        }
    }
}
