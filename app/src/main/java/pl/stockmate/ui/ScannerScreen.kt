package pl.stockmate.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.TorchState
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun ScannerScreen(
    model: ScannerViewModel,
    onBack: () -> Unit,
    onProduct: (Long) -> Unit,
    onNewProduct: (String) -> Unit,
    onAssign: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateFlow.collectAsState()
    val result by model.state.collectAsStateWithLifecycle()
    var manual by rememberSaveable { mutableStateOf("") }
    var requested by rememberSaveable { mutableStateOf(false) }
    var granted by remember { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val available = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accepted ->
        granted = accepted
    }
    LaunchedEffect(lifecycle) {
        if (lifecycle == Lifecycle.State.RESUMED) {
            granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        }
    }
    LaunchedEffect(result, lifecycle) {
        if (lifecycle != Lifecycle.State.RESUMED) return@LaunchedEffect
        when (val state = result) {
            is ScanState.Existing -> if (model.deliver(state)) onProduct(state.productId)
            is ScanState.Assignment -> if (model.deliver(state)) onAssign(state.code)
            else -> Unit
        }
    }
    val revokedPermanently = requested && !granted &&
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TextButton(onClick = onBack) { Text("Wróć") }
        if (result == ScanState.Ready) {
            when {
                !available -> Text("Aparat jest niedostępny. Wpisz kod ręcznie.")
                !granted -> {
                    Text(if (requested) "Brak dostępu do aparatu. Nadal możesz wpisać kod ręcznie."
                         else "Zezwól na dostęp do aparatu lub wpisz kod ręcznie.")
                    if (revokedPermanently) {
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)))
                        }) { Text("Ustawienia aplikacji") }
                    } else {
                        OutlinedButton(onClick = {
                            requested = true
                            permission.launch(Manifest.permission.CAMERA)
                        }) { Text("Zezwól na aparat") }
                    }
                }
                cameraFailed -> {
                    Text("Nie udało się użyć aparatu. Wpisz kod ręcznie lub spróbuj ponownie.")
                    OutlinedButton(onClick = { cameraFailed = false }) { Text("Ponów uruchomienie aparatu") }
                }
                lifecycle == Lifecycle.State.RESUMED -> {
                    Text("Umieść jeden kod kreskowy lub QR w ramce i przytrzymaj telefon nieruchomo.")
                    CameraPreview(onBound = { camera = it }, onCode = model::submit,
                        onFailure = { cameraFailed = true })
                    TorchButton(camera)
                }
            }
        }
        when (val state = result) {
            ScanState.LookingUp -> {
                CircularProgressIndicator()
                Text("Sprawdzam kod…")
            }
            is ScanState.Unknown -> {
                Text("Brak produktu z tym kodem.")
                Text(state.code, maxLines = 3)
                Button(onClick = { if (model.deliver(state)) onNewProduct(state.code) }) {
                    Text("Dodaj produkt z kodem")
                }
                TextButton(onClick = model::retry) { Text("Skanuj ponownie") }
            }
            ScanState.Ready, is ScanState.Error -> {
                if (state is ScanState.Error) {
                    Text(when (state.error) {
                        ScanError.Invalid -> "Wpisz poprawny kod (maksymalnie 512 znaków)."
                        ScanError.Duplicate -> "Ten kod ma już inny produkt."
                        ScanError.Lookup -> "Nie udało się sprawdzić kodu. Spróbuj ponownie."
                    }, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = model::retry) { Text("Skanuj ponownie") }
                }
                OutlinedTextField(manual, { manual = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Wpisz kod ręcznie") })
                Button(onClick = { model.submit(manual) }) { Text("Użyj kodu") }
            }
            else -> Unit
        }
    }
}

@Composable
private fun CameraPreview(onBound: (Camera?) -> Unit, onCode: (String) -> Unit, onFailure: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val bound by rememberUpdatedState(onBound)
    val code by rememberUpdatedState(onCode)
    val failure by rememberUpdatedState(onFailure)
    val view = remember(context) { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        clipToOutline = true
    } }
    DisposableEffect(view, owner) {
        val session = BarcodeCamera(context, owner, view, { bound(it) }, { code(it) }, { failure() })
        onDispose {
            session.close()
            bound(null)
        }
    }
    Box(Modifier.fillMaxWidth().heightIn(max = 300.dp).aspectRatio(4f / 3f).clipToBounds(), contentAlignment = Alignment.Center) {
        AndroidView(factory = { view }, modifier = Modifier.matchParentSize())
        Box(Modifier.fillMaxWidth(0.82f).fillMaxHeight(0.55f)
            .border(3.dp, Color.White, RoundedCornerShape(12.dp)))
    }
}

@Composable
private fun TorchButton(camera: Camera?) {
    if (camera == null || !camera.cameraInfo.hasFlashUnit()) return
    val owner = LocalLifecycleOwner.current
    var on by remember(camera) { mutableStateOf(false) }
    DisposableEffect(owner, camera) {
        val observer = Observer<Int> { on = it == TorchState.ON }
        camera.cameraInfo.torchState.observe(owner, observer)
        onDispose { camera.cameraInfo.torchState.removeObserver(observer) }
    }
    OutlinedButton(onClick = { camera.cameraControl.enableTorch(!on) }) {
        Text(if (on) "Wyłącz latarkę" else "Włącz latarkę")
    }
}
