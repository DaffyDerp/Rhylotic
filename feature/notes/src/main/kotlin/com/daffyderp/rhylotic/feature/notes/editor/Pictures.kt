package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Decoding a note's pictures, shared by Write and Read: each picture is decoded no larger than
 * the page it is shown on (a 4032 × 3024 photo on a 1,000 px page becomes 1,000 × 750, about 3 MB,
 * not 2016 × 1512 at 12 MB), off the main thread, and kept by (picture, page width) in a cache big
 * enough for several page-wide pictures, so restyling a picture's line never decodes it again.
 */
object Pictures {
    /** A picture's size in pixels, read from its header (cheap: no pixels are decoded). */
    data class Size(val width: Int, val height: Int)

    private val bounds = object : android.util.LruCache<String, Size>(256) {}

    /** The picture's size without decoding it; null if the file is missing or not a picture. */
    fun bounds(file: java.io.File): Size? {
        bounds.get(file.path)?.let { return it }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        return Size(o.outWidth, o.outHeight).also { bounds.put(file.path, it) }
    }

    /** The size a [source]-sized picture is decoded at for a page [pageWidth] px wide: never wider than the page, never enlarged. */
    fun sizeFor(source: Size, pageWidth: Int): Size {
        val w = minOf(source.width, pageWidth.coerceAtLeast(1))
        val h = (source.height.toLong() * w / source.width).toInt().coerceAtLeast(1)
        return Size(w, h)
    }

    /** How many pictures have been decoded (for tests: a restyle must not decode again). */
    val decodes = AtomicInteger()

    /**
     * Decodes [file] for a page [pageWidth] px wide (see [sizeFor]): sampled down by a power of
     * two while that stays at least the page's width, then scaled to it. Call off the main thread.
     */
    fun decode(file: java.io.File, pageWidth: Int): Bitmap? {
        decodes.incrementAndGet()
        val src = bounds(file) ?: return null
        val want = sizeFor(src, pageWidth)
        var sample = 1
        while (src.width / (sample * 2) >= want.width) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        if (raw.width <= want.width) return raw
        val out = Bitmap.createScaledBitmap(raw, want.width, (raw.height.toLong() * want.width / raw.width).toInt().coerceAtLeast(1), true)
        if (out !== raw) raw.recycle()
        return out
    }

    /** Decoded pictures by (target, page width): an eighth of the app's memory, at most 48 MB. */
    private val cache = object : android.util.LruCache<String, Bitmap>(
        minOf(Runtime.getRuntime().maxMemory() / 8, 48L * 1024 * 1024).toInt().coerceAtLeast(16 * 1024 * 1024),
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun key(target: String, pageWidth: Int) = "$pageWidth|$target"

    fun cached(target: String, pageWidth: Int): Bitmap? = cache.get(key(target, pageWidth))
    fun keep(target: String, pageWidth: Int, bitmap: Bitmap) { cache.put(key(target, pageWidth), bitmap) }

    /** The cached picture, or decodes it here and keeps it (call off the main thread, or in previews). */
    fun load(target: String, file: java.io.File, pageWidth: Int): Bitmap? =
        cached(target, pageWidth) ?: decode(file, pageWidth)?.also { keep(target, pageWidth, it) }

    /** Where decoding runs: one background thread, so pictures arrive in the order asked. */
    val background: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "rhylotic-pictures").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }

    /** For tests: forget every decoded picture and size. */
    fun clear() { cache.evictAll(); bounds.evictAll() }
}
