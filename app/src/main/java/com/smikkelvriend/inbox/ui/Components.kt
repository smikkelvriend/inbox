package com.smikkelvriend.inbox.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smikkelvriend.inbox.data.Source
import java.io.File

private val avatarPalette = listOf(
    0xFFD6E4FF, 0xFFFFE0D6, 0xFFD9F2E3, 0xFFF3DDF7, 0xFFFFF0C2, 0xFFD5F0F5, 0xFFF9DCE5, 0xFFE3E0FA,
).map { Color(it) }
private val avatarInk = listOf(
    0xFF2049A8, 0xFFA8441F, 0xFF1D7A45, 0xFF7E2E91, 0xFF8A6500, 0xFF136D7D, 0xFFA02654, 0xFF4B3BAE,
).map { Color(it) }

@Composable
fun Avatar(name: String, path: String?, size: Dp, source: Source? = null, modifier: Modifier = Modifier) {
    val bitmap = remember(path) {
        path?.let { p -> runCatching { if (File(p).exists()) BitmapFactory.decodeFile(p)?.asImageBitmap() else null }.getOrNull() }
    }
    Box(modifier.size(size)) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape))
        } else {
            val i = (name.hashCode() and 0x7fffffff) % avatarPalette.size
            Box(Modifier.size(size).clip(CircleShape).background(avatarPalette[i]), contentAlignment = Alignment.Center) {
                Text(Format.initials(name), color = avatarInk[i], fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.38f).sp)
            }
        }
        if (source != null) {
            val badge = size * 0.36f
            Box(
                Modifier.align(Alignment.BottomEnd).size(badge)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                    .clip(CircleShape).background(Color(source.color)),
                contentAlignment = Alignment.Center,
            ) {
                Text(source.label.first().toString(), color = Color.White, fontSize = (badge.value * 0.5f).sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}
