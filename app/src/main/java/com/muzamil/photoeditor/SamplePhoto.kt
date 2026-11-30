package com.muzamil.photoeditor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader

/**
 * Launch extra: open the Default UI sample with [samplePhoto] already loaded,
 * skipping the photo picker. Used by the `:baselineprofile` generator, and
 * handy for trying the editor on an emulator without photos:
 * `adb shell am start -n com.muzamil.photoeditor/.MainActivity --ez photoforge.sample true`
 */
const val EXTRA_SAMPLE_PHOTO = "photoforge.sample"

/** A generated 1600×1200 "photo" (sky gradient, sun, hills), so no asset ships with the app. */
fun samplePhoto(): Bitmap {
    val w = 1600
    val h = 1200
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF4A90D9.toInt(), 0xFFF6C177.toInt(), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    paint.shader = null
    paint.color = 0xFFFFE08A.toInt()
    canvas.drawCircle(w * 0.75f, h * 0.3f, h * 0.1f, paint)
    paint.color = 0xFF3E7B4F.toInt()
    canvas.drawOval(-w * 0.2f, h * 0.65f, w * 0.7f, h * 1.4f, paint)
    paint.color = 0xFF2F6040.toInt()
    canvas.drawOval(w * 0.35f, h * 0.72f, w * 1.3f, h * 1.5f, paint)
    return bmp
}
