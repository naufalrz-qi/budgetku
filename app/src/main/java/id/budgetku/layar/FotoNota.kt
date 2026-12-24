package id.budgetku.layar

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Foto kecil yang membesar saat ditekan. [onBuang] null berarti hanya untuk dilihat. */
@Composable
fun DeretFoto(nama: List<String>, berkas: (String) -> File, onBuang: ((String) -> Unit)? = null) {
    var dibuka by rememberSaveable { mutableStateOf<String?>(null) }
    if (nama.isEmpty()) return
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        nama.forEachIndexed { ke, satu ->
            Box {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(84.dp).clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainer).clickable { dibuka = satu },
                ) {
                    val gambar = muatFoto(berkas(satu), kecilkan = 4)
                    if (gambar != null) {
                        Image(gambar, "Foto nota ${ke + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                if (onBuang != null) {
                    IconButton(
                        onClick = { onBuang(satu) },
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-14).dp),
                    ) {
                        Icon(
                            Ikon.Silang, contentDescription = "Buang foto ${ke + 1}", tint = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier.background(MaterialTheme.colorScheme.inverseSurface, CircleShape).padding(4.dp).size(16.dp),
                        )
                    }
                }
            }
        }
    }
    dibuka?.let { FotoPenuh(berkas(it)) { dibuka = null } }
}

@Composable
private fun FotoPenuh(berkas: File, onTutup: () -> Unit) {
    var besar by remember { mutableFloatStateOf(1f) }
    var geser by remember { mutableStateOf(Offset.Zero) }
    Dialog(onTutup, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
                detectTransformGestures { _, pindah, kali, _ ->
                    besar = (besar * kali).coerceIn(1f, 5f)
                    val batas = Offset(size.width * (besar - 1) / 2, size.height * (besar - 1) / 2)
                    geser = (geser + pindah).let {
                        Offset(it.x.coerceIn(-batas.x, batas.x), it.y.coerceIn(-batas.y, batas.y))
                    }
                }
            },
        ) {
            val gambar = muatFoto(berkas, kecilkan = 1)
            if (gambar == null) {
                if (!berkas.exists()) Text("Fotonya tidak ditemukan.", color = Color.White)
            } else {
                Image(
                    gambar, "Foto nota", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = besar
                        scaleY = besar
                        translationX = geser.x
                        translationY = geser.y
                    },
                )
            }
            IconButton(
                onClick = onTutup,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
                modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp),
            ) { Icon(Ikon.Silang, contentDescription = "Tutup foto") }
        }
    }
}

/** null selama dimuat, atau kalau berkasnya hilang. */
@Composable
private fun muatFoto(berkas: File, kecilkan: Int): ImageBitmap? =
    produceState<ImageBitmap?>(null, berkas) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(berkas.path, BitmapFactory.Options().apply { inSampleSize = kecilkan })?.asImageBitmap()
        }
    }.value
