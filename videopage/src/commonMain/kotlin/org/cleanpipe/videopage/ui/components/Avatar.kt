package org.cleanpipe.videopage.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.abs

/** A round avatar. Shows the name's initials on a stable color until (or instead of) the image. */
@Composable
internal fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(colorFor(name)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initialsOf(name),
            color = Color.White.copy(alpha = 0.92f),
            fontSize = (size.value * 0.36f).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        }
    }
}

private fun initialsOf(name: String): String = name.removePrefix("@")
    .split(' ', '-', '_')
    .filter { it.isNotEmpty() }
    .take(2)
    .joinToString("") { it.first().uppercase() }
    .ifEmpty { "?" }

private val AVATAR_COLORS = listOf(
    Color(0xFF3E6B5A), Color(0xFF7A5A8C), Color(0xFF4F6A3A), Color(0xFF8C5A3E),
    Color(0xFF3E5E8C), Color(0xFF6B6B3A), Color(0xFF5A4A7A), Color(0xFF7A4A55)
)

private fun colorFor(name: String) = AVATAR_COLORS[abs(name.hashCode()) % AVATAR_COLORS.size]
