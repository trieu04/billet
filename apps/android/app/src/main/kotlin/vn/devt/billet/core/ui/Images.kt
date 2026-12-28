package vn.devt.billet.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.CancellationException
import vn.devt.billet.core.LocalServices

/** Ảnh khoản chi trên server, tải kèm token rồi hiển thị từ cache. */
@Composable
fun PrivateImage(
    mediaId: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val media = LocalServices.current.media
    var file by remember(mediaId) { mutableStateOf<File?>(media.cached(mediaId)) }
    var failed by remember(mediaId) { mutableStateOf(false) }
    LaunchedEffect(mediaId) {
        if (file != null) return@LaunchedEffect
        try {
            file = media.load(mediaId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }
    Box(modifier.background(Billet.colors.sunken), contentAlignment = Alignment.Center) {
        when {
            file != null -> AsyncImage(file, contentDescription, Modifier.fillMaxSize(), contentScale = contentScale)
            failed -> Icon(Icons.Rounded.ImageNotSupported, "Không tải được ảnh", tint = Billet.colors.textMuted)
            else -> Skeleton(Modifier.fillMaxSize(), 0.dp)
        }
    }
}

/** Tên icon danh mục của API → icon Material tương ứng. */
val CategoryIcons: Map<String, ImageVector> = linkedMapOf(
    "coffee" to Icons.Rounded.Coffee,
    "shopping-bag" to Icons.Rounded.ShoppingBag,
    "navigation" to Icons.Rounded.Navigation,
    "home" to Icons.Rounded.Home,
    "file-text" to Icons.Rounded.Description,
    "heart" to Icons.Rounded.Favorite,
    "book-open" to Icons.Rounded.MenuBook,
    "play-circle" to Icons.Rounded.PlayCircle,
    "gift" to Icons.Rounded.CardGiftcard,
    "smartphone" to Icons.Rounded.Smartphone,
    "map-pin" to Icons.Rounded.Place,
    "star" to Icons.Rounded.Star,
    "tool" to Icons.Rounded.Build,
    "grid" to Icons.Rounded.GridView,
)

fun categoryIcon(name: String?): ImageVector = CategoryIcons[name] ?: Icons.Rounded.GridView

@Composable
fun CategoryBadge(icon: String?, color: String?, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(categoryColor(color)),
        contentAlignment = Alignment.Center,
    ) {
        // Màu danh mục là pastel sáng ở cả hai chế độ, nên icon luôn dùng Mực.
        Icon(categoryIcon(icon), null, Modifier.size(size * 0.5f), LightColors.text)
    }
}
