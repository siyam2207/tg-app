package com.siyam.tgapp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File

/** Loads a Telegram thumbnail through TDLib and shows it; a flat placeholder while loading/absent. */
@Composable
fun TdImage(repo: TdRepo, fileId: Int, modifier: Modifier = Modifier) {
    val path by produceState<String?>(initialValue = repo.cachedThumb(fileId), fileId) {
        if (value == null) value = if (fileId == 0) null else repo.thumbPath(fileId)
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        path?.let {
            AsyncImage(
                model = remember(it) {
                    coil.request.ImageRequest.Builder(ctx).data(File(it)).memoryCacheKey(it).crossfade(false).build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

fun seriesCover(eps: List<VideoItem>): Int = eps.firstOrNull { it.thumbFileId != 0 }?.thumbFileId ?: 0

@Composable
fun SeriesCard(
    repo: TdRepo,
    name: String,
    eps: List<VideoItem>,
    aspect: Float = 2f / 3f,
    showBadge: Boolean = true,
    radius: Dp = 10.dp,
    titleMode: Int = 0,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(aspect).clip(RoundedCornerShape(radius))) {
            TdImage(repo, seriesCover(eps), Modifier.fillMaxSize())
            if (titleMode == 0) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
                        .padding(8.dp, 28.dp, 8.dp, 8.dp),
                ) {
                    Text(
                        name,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showBadge) Text(
                "${eps.size}",
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (titleMode == 1) {
            Text(
                name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun EpisodeRow(repo: TdRepo, ep: VideoItem, showThumb: Boolean = true, progress: Float = 0f, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showThumb) {
            Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
                TdImage(repo, ep.thumbFileId, Modifier.fillMaxSize())
                val dur = formatDuration(ep.durationSec)
                if (dur.isNotBlank()) {
                    Text(
                        dur,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .background(Color(0xB3000000), RoundedCornerShape(50))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
                if (progress > 0f) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(ep.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
            val meta = listOfNotNull(
                formatDuration(ep.durationSec).ifBlank { null },
                if (ep.size > 0) "%.0f MB".format(ep.size / 1048576.0) else null,
            ).joinToString("  ·  ")
            if (meta.isNotBlank()) {
                Text(meta, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SeriesListRow(repo: TdRepo, name: String, eps: List<VideoItem>, showBadge: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TdImage(repo, seriesCover(eps), Modifier.width(60.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (showBadge) {
                Text("${eps.size} videos", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
