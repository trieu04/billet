package vn.devt.billet.feature.expense

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import java.io.File
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletTheme
import vn.devt.billet.core.ui.InlineError
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.PermissionPrimer
import vn.devt.billet.core.ui.PermissionStatus
import vn.devt.billet.core.ui.PrimerPermission
import vn.devt.billet.core.ui.rememberPermission

/** Màn chụp luôn tối để ảnh nổi bật, bất kể chế độ sáng tối của app. */
@Composable
fun CaptureScreen(files: CaptureFiles, onClose: () -> Unit, onPhoto: (ReviewArgs) -> Unit) {
    BilletTheme(dark = true) { CaptureContent(files, onClose, onPhoto) }
}

@Composable
private fun CaptureContent(files: CaptureFiles, onClose: () -> Unit, onPhoto: (ReviewArgs) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val permission = rememberPermission(PrimerPermission.Camera)
    val samples = remember { pickVariants(PlaceholderPhotos) }

    var front by rememberSaveable { mutableStateOf(false) }
    var flash by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val blink = remember { Animatable(0f) }

    val granted = permission.status == PermissionStatus.Granted && !LocalInspectionMode.current
    val controller = remember(granted) { if (granted) createController(context) else null }
    val zoom = rememberZoom(controller)

    LaunchedEffect(controller, front) {
        val wanted = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        runCatching { controller?.cameraSelector = wanted }
    }
    LaunchedEffect(controller, flash) {
        controller?.imageCaptureFlashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }
    DisposableEffect(controller, owner) {
        controller?.initializationFuture?.addListener({
            // Máy không có camera, hoặc camera đang bị app khác giữ.
            runCatching { controller.bindToLifecycle(owner) }
                .onFailure { error = "Camera chưa khả dụng. Bạn có thể chọn ảnh từ thư viện." }
        }, ContextCompat.getMainExecutor(context))
        onDispose { controller?.unbind() }
    }

    fun open(failure: String, load: suspend () -> ReviewArgs) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                onPhoto(load())
            } catch (reason: CancellationException) {
                throw reason
            } catch (_: Exception) {
                error = failure
            } finally {
                busy = false
            }
        }
    }
    val library = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            open("Không thể đọc ảnh. Hãy thử ảnh khác hoặc chụp ảnh mới.") {
                ReviewArgs(files.importFrom(uri), Instant.now())
            }
        }
    }
    val shoot: () -> Unit = {
        if (controller != null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                blink.snapTo(0.7f)
                blink.animateTo(0f, tween(220))
            }
            open("Không thể chụp ảnh. Hãy thử lại hoặc chọn ảnh từ thư viện.") {
                ReviewArgs(controller.take(context, files.create()), Instant.now())
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Billet.colors.canvas).systemBarsPadding(),
        Arrangement.SpaceBetween,
        Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            RoundIcon(Icons.Rounded.Close, "Đóng", onClose)
            Text(
                "Thêm chi tiêu",
                Modifier.semantics { heading() },
                Billet.colors.text,
                style = Billet.type.titleMedium,
            )
            RoundIcon(
                if (flash) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                if (flash) "Tắt đèn flash" else "Bật đèn flash",
                { flash = !flash },
                enabled = controller != null && !front,
                active = flash && !front,
            )
        }
        Box(
            Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 12.dp)
                .aspectRatio(PHOTO_RATIO)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Billet.colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            if (controller != null) {
                AndroidView(
                    factory = { PreviewView(it).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } },
                    modifier = Modifier.fillMaxSize().semantics { contentDescription = "Khung ngắm camera" },
                    update = { it.controller = controller },
                )
                Box(Modifier.fillMaxSize().alpha(blink.value).background(Color.White))
                ZoomPills(zoom, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
                    controller.setZoomRatio(it)
                }
            } else if (!LocalInspectionMode.current) {
                PermissionPrimer(
                    PrimerPermission.Camera,
                    denied = permission.status == PermissionStatus.Denied,
                    onAllow = permission.request,
                    onLater = {
                        library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    laterLabel = "Chọn ảnh từ thư viện",
                )
            }
        }
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            InlineError(error, Modifier.padding(horizontal = 20.dp).padding(top = 12.dp))
            SampleStrip(samples, !busy) { sample ->
                open("Không mở được ảnh mẫu.") {
                    ReviewArgs(files.fromSample(sample), Instant.now(), sample.categoryCode)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp).padding(bottom = 20.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                RoundIcon(Icons.Rounded.PhotoLibrary, "Chọn ảnh từ thư viện", {
                    library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, enabled = !busy, large = true)
                Shutter(enabled = controller != null && !busy, busy = busy, onClick = shoot)
                RoundIcon(
                    Icons.Rounded.Cameraswitch,
                    "Đổi camera",
                    { front = !front },
                    enabled = controller != null && !busy,
                    large = true,
                )
            }
        }
    }
}

private fun createController(context: android.content.Context) = LifecycleCameraController(context).apply {
    setEnabledUseCases(CameraController.IMAGE_CAPTURE)
    val portrait = ResolutionSelector.Builder()
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .build()
    previewResolutionSelector = portrait
    imageCaptureResolutionSelector = portrait
    isPinchToZoomEnabled = true
    isTapToFocusEnabled = true
}

private suspend fun CameraController.take(context: android.content.Context, target: File): File =
    suspendCancellableCoroutine { continuation ->
        takePicture(
            ImageCapture.OutputFileOptions.Builder(target).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) = continuation.resume(target)
                override fun onError(exception: ImageCaptureException) = continuation.resumeWithException(exception)
            },
        )
    }

private data class Zoom(val ratio: Float, val min: Float, val max: Float)

@Composable
private fun rememberZoom(controller: LifecycleCameraController?): Zoom {
    var ratio by remember { mutableFloatStateOf(1f) }
    var min by remember { mutableFloatStateOf(1f) }
    var max by remember { mutableFloatStateOf(1f) }
    DisposableEffect(controller) {
        val observer = Observer<androidx.camera.core.ZoomState> {
            ratio = it.zoomRatio
            min = it.minZoomRatio
            max = it.maxZoomRatio
        }
        controller?.zoomState?.observeForever(observer)
        onDispose { controller?.zoomState?.removeObserver(observer) }
    }
    return Zoom(ratio, min, max)
}

@Composable
private fun ZoomPills(zoom: Zoom, modifier: Modifier, onSelect: (Float) -> Unit) {
    val presets = ZoomPresets.filter { it in zoom.min..zoom.max }
    if (presets.size < 2) return
    val active = presets.last { it <= zoom.ratio + 0.05f || it == presets.first() }
    Row(
        modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(4.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        presets.forEach { preset ->
            val selected = preset == active
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable(role = Role.Button) { onSelect(preset) }
                    .semantics {
                        this.selected = selected
                        contentDescription = "Mức zoom ${zoomLabel(preset)}"
                    },
                Alignment.Center,
            ) {
                Text(
                    zoomLabel(if (selected) zoom.ratio else preset),
                    color = if (selected) Billet.colors.accentText else Color.White,
                    style = Billet.type.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun SampleStrip(photos: List<PlaceholderPhoto>, enabled: Boolean, onSelect: (PlaceholderPhoto) -> Unit) {
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text(
                "Không tiện chụp? Chọn ảnh mẫu",
                Modifier.weight(1f),
                Billet.colors.textSecondary,
                style = Billet.type.labelMedium,
            )
            LinkButton("Nhập tay", { onSelect(manualEntryPhoto()) }, enabled = enabled)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(photos, key = { it.id }) { photo ->
                Column(
                    Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled, role = Role.Button) { onSelect(photo) }
                        .semantics(mergeDescendants = true) { contentDescription = "Dùng ảnh mẫu ${photo.label}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        photo.thumbnailUri,
                        null,
                        Modifier.size(64.dp).clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop,
                    )
                    Text(
                        photo.label,
                        Modifier.padding(top = 4.dp).size(width = 68.dp, height = 18.dp),
                        Billet.colors.textSecondary,
                        style = Billet.type.labelSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    large: Boolean = false,
) {
    Box(
        Modifier
            .size(if (large) 56.dp else 48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(if (active) Billet.colors.accent else Billet.colors.surface)
            .clickable(enabled, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Icon(icon, label, Modifier.size(24.dp), if (active) Billet.colors.onAccent else Billet.colors.text) }
}

@Composable
private fun Shutter(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val inner by animateFloatAsState(if (pressed) 0.86f else 1f, label = "shutter")
    Box(
        Modifier
            .size(84.dp)
            .alpha(if (enabled || busy) 1f else 0.4f)
            .border(4.dp, Billet.colors.text, CircleShape)
            .clip(CircleShape)
            .clickable(interactions, null, enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Chụp ảnh" },
        Alignment.Center,
    ) {
        Box(Modifier.size(66.dp).scale(inner).clip(CircleShape).background(Billet.colors.accent))
        AnimatedVisibility(busy, enter = fadeIn(), exit = fadeOut()) {
            CircularProgressIndicator(Modifier.size(32.dp), Billet.colors.onAccent, strokeWidth = 3.dp)
        }
    }
}
