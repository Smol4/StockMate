package pl.stockmate.ui

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executor
import java.util.concurrent.Executors

internal class BarcodeCamera(
    context: Context,
    owner: LifecycleOwner,
    view: PreviewView,
    onBound: (Camera) -> Unit,
    onCode: (String) -> Unit,
    onFailure: () -> Unit
) : AutoCloseable {
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor()
    private val analyzer = BarcodeAnalyzer(
        { value -> main.execute { if (!closed) onCode(value) } },
        { main.execute { if (!closed) onFailure() } }
    )
    private val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
    private val analysis = ImageAnalysis.Builder()
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var closed = false

    init {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!closed) {
                try {
                    val instance = future.get()
                    provider = instance
                    val selector = when {
                        instance.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        else -> CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    analysis.setAnalyzer(worker, analyzer)
                    camera = instance.bindToLifecycle(owner, selector, preview, analysis).also(onBound)
                } catch (_: Exception) {
                    onFailure()
                }
            }
        }, main)
    }

    override fun close() {
        closed = true
        camera?.let { if (it.cameraInfo.hasFlashUnit()) it.cameraControl.enableTorch(false) }
        analysis.clearAnalyzer()
        provider?.unbind(preview, analysis)
        analyzer.close()
        worker.shutdown()
    }
}

private class BarcodeAnalyzer(
    private val onCode: (String) -> Unit,
    private val onFailure: () -> Unit
) : ImageAnalysis.Analyzer {
    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder().setBarcodeFormats(
            Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_QR_CODE
        ).build()
    )
    private val direct = Executor { it.run() }
    private var closed = false
    private var busy = false
    private var finished = false

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    @Synchronized
    override fun analyze(frame: ImageProxy) {
        val image = frame.image
        if (closed || busy || finished || image == null) {
            frame.close()
            return
        }
        busy = true
        try {
            scanner.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
                .addOnCompleteListener(direct) { task ->
                    val value = if (task.isSuccessful) task.result.firstNotNullOfOrNull { it.rawValue } else null
                    finish(frame, value, !task.isSuccessful)
                }
        } catch (_: RuntimeException) {
            finish(frame, null, true)
        }
    }

    @Synchronized
    private fun finish(frame: ImageProxy, value: String?, failed: Boolean) {
        busy = false
        finished = failed || value != null
        frame.close()
        if (closed) {
            scanner.close()
        } else if (failed) {
            onFailure()
        } else if (value != null) {
            onCode(value)
        }
    }

    @Synchronized
    fun close() {
        closed = true
        if (!busy) scanner.close()
    }
}
