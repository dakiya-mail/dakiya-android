package email.dakiya.android.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.ui.theme.Dk
import okhttp3.Request

/** Contact pictures, fetched with the session (they are not public) and kept while the app runs. */
private val photos = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/**
 * What a picture with see-through parts is drawn in: near-black artwork (a black logo), near-white, or colour. Only
 * near-black on the dark theme and near-white on the light one would vanish, so only those get a backing there;
 * colour shows on either and is drawn on nothing. A picture with no see-through parts is left as it is (null).
 */
enum class Backing { Light, Dark, Colour }

/**
 * What a picture's pixels (ARGB, as a Bitmap gives them) call for, decided as the web decides: near-black is artwork
 * whose strongest channel is low, so a saturated red still counts as colour; near-white is artwork whose weakest is high.
 */
fun backingFromPixels(pixels: IntArray): Backing? {
    if (pixels.isEmpty()) return null
    var clear = 0
    var weight = 0.0
    var strongest = 0.0
    var weakest = 0.0
    for (p in pixels) {
        val alpha = (p ushr 24) / 255.0
        if (alpha < 0.9) clear += 1
        if (alpha == 0.0) continue
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        strongest += alpha * maxOf(r, g, b) / 255.0
        weakest += alpha * minOf(r, g, b) / 255.0
        weight += alpha
    }
    // A few soft edges are not see-through enough to matter.
    if (clear.toDouble() / pixels.size < 0.03 || weight == 0.0) return null
    return when {
        strongest / weight < 0.3 -> Backing.Light
        weakest / weight > 0.8 -> Backing.Dark
        else -> Backing.Colour
    }
}

/** Looks at a picture, small, for what it needs. */
fun backingOf(bitmap: Bitmap): Backing? {
    if (!bitmap.hasAlpha()) return null
    val small = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
    val pixels = IntArray(32 * 32)
    small.getPixels(pixels, 0, 32, 0, 0, 32, 32)
    return backingFromPixels(pixels)
}

/** A picture's bytes made a Bitmap: an SVG (a sender's logo) drawn, anything else decoded small. */
fun decodePicture(bytes: ByteArray, contentType: String?): Bitmap? {
    if (contentType.orEmpty().startsWith("image/svg")) return drawSvg(String(bytes))
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 256) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** What each picture was found to need, by address. */
private val backings = java.util.concurrent.ConcurrentHashMap<String, Backing>()

/**
 * The colour behind a picture, from the theme: near-black artwork gets the light backing where the theme is dark,
 * near-white the dark backing where it is light, and otherwise nothing; a picture with no see-through parts, the
 * quiet grey an empty picture has (never seen behind it).
 */
fun backingColor(backing: Backing?, c: email.dakiya.android.ui.theme.DakiyaColors, otherwise: Color = c.selected): Color {
    val dark = c.bg.luminance() < 0.5f
    return when (backing) {
        Backing.Light -> if (dark) c.pictureLight else Color.Transparent
        Backing.Dark -> if (dark) Color.Transparent else c.pictureDark
        Backing.Colour -> Color.Transparent
        null -> otherwise
    }
}

/** Pictures the server answered for with nothing that could be shown: not asked for again while the app runs. */
private val unloadable: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

private suspend fun loadPhoto(api: DakiyaApi, path: String): Bitmap? {
    photos.get(path)?.let { return it }
    return withContext(Dispatchers.IO) {
        runCatching {
            val url = if (path.startsWith("/")) api.url(path) else path
            api.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                // Answered, but with no picture: passed over from now on. Not reaching the server at all is tried again.
                if (!r.isSuccessful) return@use null.also { unloadable.add(path) }
                // Small enough for a list: pictures are decoded at about the size they are shown; a logo's SVG is drawn.
                decodePicture(r.body!!.bytes(), r.header("content-type")) ?: null.also { unloadable.add(path) }
            }
        }.getOrNull()?.also { bitmap ->
            backingOf(bitmap)?.let { backings[path] = it }
            photos.put(path, bitmap)
        }
    }
}

/** A person's picture in a circle, or their initials while there is none. */
@Composable
fun Avatar(api: DakiyaApi, name: String, photoPath: String?, size: Dp = 40.dp, tint: Color? = null, shape: Shape = CircleShape) =
    Avatar(api, name, listOfNotNull(photoPath), size, tint, shape)

/**
 * A person's picture in a circle, the first of [photoPaths] that loads (one that is missing or cannot be read gives
 * way to the next, as the web's do), or their initials while none has.
 */
@Composable
fun Avatar(api: DakiyaApi, name: String, photoPaths: List<String>, size: Dp = 40.dp, tint: Color? = null, shape: Shape = CircleShape) {
    val c = Dk.colors
    // The first already at hand that is not after one still to be tried.
    var shown by remember(photoPaths) {
        mutableStateOf(photoPaths.firstOrNull { it !in unloadable }?.let { first -> photos.get(first)?.let { first to it } })
    }
    LaunchedEffect(photoPaths) {
        if (shown != null) return@LaunchedEffect
        for (path in photoPaths) {
            if (path in unloadable) continue
            val bitmap = loadPhoto(api, path) ?: continue
            shown = path to bitmap
            break
        }
    }
    val (path, bitmap) = shown ?: (null to null)
    // A picture with see-through parts gets a backing its artwork shows on.
    val behind = if (bitmap != null && path != null) backingColor(backings[path], c) else tint?.copy(alpha = 0.22f) ?: c.selected
    Box(Modifier.size(size).clip(shape).background(behind), contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        else Text(remember(name) { initials(name) }, color = c.text2, fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.Medium)
    }
}

private fun drawSvg(text: String, size: Int = 192): Bitmap? = runCatching {
    val svg = com.caverock.androidsvg.SVG.getFromString(text)
    svg.documentWidth = size.toFloat()
    svg.documentHeight = size.toFloat()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    // On nothing: a logo that has a background of its own keeps it, and one without gets a backing that suits it.
    val canvas = android.graphics.Canvas(bitmap)
    svg.renderToCanvas(canvas)
    bitmap
}.getOrNull()

/**
 * The picture at `uri` as a square of 256 pixels, cut from its middle, as a `data:` address small enough for the
 * gateway to keep: PNG when it has see-through parts, JPEG otherwise. Null when it cannot be read. For account and
 * contact pictures alike.
 */
suspend fun squarePicture(context: android.content.Context, uri: android.net.Uri): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        // Decoded near the size kept: a phone camera's photo is far larger than needed.
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
        val decoded = resolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }!!
        // A photo taken sideways says so in its EXIF; turned upright here so the square is cut from what one sees.
        val turn = resolver.openInputStream(uri)!!.use {
            when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
        val bitmap = if (turn == 0) decoded else android.graphics.Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, android.graphics.Matrix().apply { postRotate(turn.toFloat()) }, true)
        val side = minOf(bitmap.width, bitmap.height)
        val square = android.graphics.Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        val small = android.graphics.Bitmap.createScaledBitmap(square, 256, 256, true)
        val out = java.io.ByteArrayOutputStream()
        // See-through parts are kept as PNG, which JPEG would fill with black; anything else is JPEG, being smaller.
        val clear = small.hasAlpha() && IntArray(256 * 256).also { small.getPixels(it, 0, 256, 0, 0, 256, 256) }.any { (it ushr 24) < 255 }
        if (clear) small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out) else small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, out)
        (if (clear) "data:image/png;base64," else "data:image/jpeg;base64,") + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
    }.getOrNull()
}

/** A picture held as a `data:` address (one just chosen, not yet saved), drawn as a Bitmap; null when it is not one. */
fun dataPicture(address: String): Bitmap? = runCatching {
    val bytes = android.util.Base64.decode(address.substringAfter("base64,"), android.util.Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()
