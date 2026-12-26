package com.lprnbbs.cameragpspro

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaActionSound
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class MainActivity : ComponentActivity() {
    private val shutterSound = MediaActionSound()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shutterSound.load(MediaActionSound.SHUTTER_CLICK)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CameraGpsApp {
                        shutterSound.play(MediaActionSound.SHUTTER_CLICK)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        shutterSound.release()
        super.onDestroy()
    }
}

@Composable
fun CameraGpsApp(onShutterClick: () -> Unit = {}) {
    val context = LocalContext.current
    var availableRelease by remember { mutableStateOf<AppRelease?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var locationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var location by remember { mutableStateOf<Location?>(null) }
    var statusMessage by remember { mutableStateOf("Siap") }
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> cameraGranted = granted }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> locationGranted = granted }

    LaunchedEffect(Unit) {
        AppUpdater.checkForUpdate(context) { release ->
            availableRelease = release
        }
        if (!cameraGranted) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
        if (!locationGranted) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    LocationUpdates(locationGranted) { location = it }

    if (!cameraGranted) {
        PermissionScreen("Izin kamera diperlukan", "Aktifkan akses kamera untuk mengambil foto.") {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
        return
    }
    if (!locationGranted) {
        PermissionScreen("Izin lokasi diperlukan", "Aktifkan lokasi agar koordinat GPS tersimpan pada foto.") {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return
    }

    availableRelease?.let { release ->
        AlertDialog(
            onDismissRequest = {
                if (!isDownloadingUpdate) availableRelease = null
            },
            title = { Text("Pembaruan tersedia") },
            text = {
                Column {
                    Text("Versi ${release.versionName} sudah tersedia.")
                    if (release.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(release.notes.take(500))
                    }
                    updateMessage?.let { message ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(message)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isDownloadingUpdate,
                    onClick = {
                        isDownloadingUpdate = true
                        updateMessage = "Mengunduh pembaruan..."
                        AppUpdater.downloadAndInstall(context, release) { started ->
                            isDownloadingUpdate = false
                            when (started) {
                                UpdateInstallResult.INSTALLER_OPENED -> availableRelease = null
                                UpdateInstallResult.PERMISSION_REQUIRED -> {
                                    updateMessage =
                                        "Izinkan pemasangan aplikasi dari sumber ini, lalu kembali dan ketuk Perbarui."
                                }
                                UpdateInstallResult.FAILED -> {
                                    updateMessage = "Gagal mengunduh atau membuka installer."
                                }
                            }
                        }
                    }
                ) {
                    Text(if (isDownloadingUpdate) "Mengunduh..." else "Perbarui sekarang")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDownloadingUpdate,
                    onClick = { availableRelease = null }
                ) {
                    Text("Nanti")
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CameraPreview(lensFacing, { imageCapture = it }, Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, start = 16.dp, end = 16.dp)
                .background(ComposeColor.Black.copy(alpha = 0.68f), RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = ComposeColor(0xFF63D471)
                )
                Text(locationLabel(location), color = ComposeColor.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text(
                timeLabel(),
                color = ComposeColor.White.copy(alpha = 0.82f),
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 32.dp)
            )
        }

        Text(
            statusMessage,
            color = ComposeColor.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 126.dp)
                .background(ComposeColor.Black.copy(alpha = 0.72f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 34.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.size(48.dp))

            Button(
                onClick = {
                    val capture = imageCapture
                    if (capture == null) {
                        statusMessage = "Kamera belum siap"
                        return@Button
                    }
                    capture.takePicture(
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                onShutterClick()
                                try {
                                    val uri = saveGeotaggedPhoto(context, image, location)
                                    statusMessage = if (uri != null) "Foto tersimpan di Galeri" else "Gagal menyimpan foto"
                                } catch (error: Exception) {
                                    statusMessage = "Gagal: ${error.message ?: "kesalahan kamera"}"
                                } finally {
                                    image.close()
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                statusMessage = "Gagal mengambil foto"
                            }
                        }
                    )
                },
                modifier = Modifier.size(72.dp),
                shape = CircleShape
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "Ambil foto", modifier = Modifier.size(34.dp))
            }

            FilledTonalIconButton(
                onClick = {
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else {
                        CameraSelector.LENS_FACING_BACK
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Balik kamera")
            }
        }
    }
}

@Composable
private fun CameraPreview(lensFacing: Int, onCaptureReady: (ImageCapture) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    AndroidView(
        factory = { viewContext ->
            PreviewView(viewContext).apply {
                implementationMode = PreviewView.ImplementationMode.PERFORMANCE
            }
        },
        update = { previewView ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setTargetRotation(previewView.display?.rotation ?: 0)
                    .build()
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                        preview,
                        capture
                    )
                } catch (_: Exception) {
                    // Camera remains unavailable until a valid device camera is exposed.
                }
                onCaptureReady(capture)
            }, ContextCompat.getMainExecutor(context))
        },
        modifier = modifier
    )
}

@Composable
private fun PermissionScreen(title: String, text: String, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Spacer(modifier = Modifier.height(10.dp))
        Text(text)
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onAction) { Text("Izinkan") }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun LocationUpdates(enabled: Boolean, onLocation: (Location) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        val client = LocationServices.getFusedLocationProviderClient(context)
        client.lastLocation.addOnSuccessListener { it?.let(onLocation) }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMinUpdateIntervalMillis(1500L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let(onLocation)
            }
        }
        client.requestLocationUpdates(request, callback, android.os.Looper.getMainLooper())
    }
}

private fun locationLabel(location: Location?): String {
    if (location == null) return "Mencari lokasi..."
    val lat = "Lat ${String.format(Locale.US, "%.6f", location.latitude)}"
    val lon = "Lon ${String.format(Locale.US, "%.6f", location.longitude)}"
    val accuracy = if (location.accuracy.isFinite()) " | ±${location.accuracy.toInt()}m" else ""
    return "$lat | $lon$accuracy"
}

private fun timeLabel(): String {
    val formatter = SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale("id", "ID"))
    formatter.timeZone = TimeZone.getDefault()
    return formatter.format(System.currentTimeMillis())
}

private fun saveGeotaggedPhoto(context: Context, image: ImageProxy, location: Location?): Uri? {
    val buffer = image.planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val decodedBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?.copy(Bitmap.Config.ARGB_8888, true) ?: return null
    val rotationDegrees = image.imageInfo.rotationDegrees
    val bitmap = if (rotationDegrees == 0) {
        decodedBitmap
    } else {
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        Bitmap.createBitmap(
            decodedBitmap,
            0,
            0,
            decodedBitmap.width,
            decodedBitmap.height,
            matrix,
            true
        ).also {
            if (it !== decodedBitmap) decodedBitmap.recycle()
        }
    }

    val canvas = Canvas(bitmap)
    val scale = (minOf(bitmap.width, bitmap.height) / 1080f).coerceAtLeast(0.5f)
    val padding = 24f * scale
    val horizontalPadding = 18f * scale
    val verticalPadding = 12f * scale
    val maximumTextWidth = bitmap.width - (padding * 2) - (horizontalPadding * 2)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.RIGHT
    }
    val locationText = locationLabel(location)
    val timestampText = timeLabel()
    val locationPaint = Paint(paint).apply {
        textSize = fittedTextSize(this, locationText, maximumTextWidth, 34f * scale, 18f * scale)
    }
    val timestampPaint = Paint(paint).apply {
        textSize = fittedTextSize(this, timestampText, maximumTextWidth, 28f * scale, 18f * scale)
    }
    val right = bitmap.width - padding
    val timestampBaseline = bitmap.height - padding - timestampPaint.fontMetrics.descent
    val locationBaseline = timestampBaseline -
        (timestampPaint.fontMetrics.ascent - timestampPaint.fontMetrics.descent) -
        (6f * scale)
    val textLeft = minOf(
        right - locationPaint.measureText(locationText),
        right - timestampPaint.measureText(timestampText)
    )
    val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 0, 0, 0)
    }
    canvas.drawRoundRect(
        textLeft - horizontalPadding,
        locationBaseline + locationPaint.fontMetrics.ascent - verticalPadding,
        right + horizontalPadding,
        timestampBaseline + timestampPaint.fontMetrics.descent + verticalPadding,
        12f * scale,
        12f * scale,
        backgroundPaint
    )
    canvas.drawText(locationText, right, locationBaseline, locationPaint)
    canvas.drawText(timestampText, right, timestampBaseline, timestampPaint)

    val output = ByteArrayOutputStream()
    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) return null
    val jpegBytes = output.toByteArray()
    bitmap.recycle()

    val timestamp = System.currentTimeMillis()
    val name = "CAMGPS_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(timestamp)}"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CameraGpsPro")
        put(MediaStore.Images.Media.DATE_ADDED, timestamp / 1000)
        put(MediaStore.Images.Media.DATE_MODIFIED, timestamp / 1000)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    resolver.openOutputStream(uri)?.use { it.write(jpegBytes) } ?: return null

    resolver.openFileDescriptor(uri, "rw")?.use { parcel ->
        val exif = ExifInterface(parcel.fileDescriptor)
        exif.setAttribute(
            ExifInterface.TAG_DATETIME,
            SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(timestamp)
        )
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        exif.setAttribute(ExifInterface.TAG_SOFTWARE, "CameraGpsPro ${BuildConfig.VERSION_NAME}")
        location?.let(exif::setGpsInfo)
        exif.saveAttributes()
    }
    return uri
}

private fun fittedTextSize(
    paint: Paint,
    text: String,
    maximumWidth: Float,
    preferredSize: Float,
    minimumSize: Float
): Float {
    paint.textSize = preferredSize
    if (paint.measureText(text) <= maximumWidth) return preferredSize
    return (preferredSize * maximumWidth / paint.measureText(text)).coerceAtLeast(minimumSize)
}
