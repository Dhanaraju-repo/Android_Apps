package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.io.File
import java.io.FileOutputStream

object LauncherIconGenerator {
    fun generateIcons(context: Context) {
        val densities = mapOf(
            "mdpi" to 48,
            "hdpi" to 72,
            "xhdpi" to 96,
            "xxhdpi" to 144,
            "xxxhdpi" to 192
        )
        
        densities.forEach { (density, size) ->
            val resDir = File(context.filesDir.parentFile, "res")
            val dir = File(resDir, "mipmap-$density").apply { mkdirs() }
            
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#FFF7ED")
            }
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
            
            paint.color = android.graphics.Color.parseColor("#2563EB")
            canvas.drawCircle(size / 2f, size / 2f, size * 0.38f, paint)
            
            val iconFile = File(dir, "ic_launcher.png")
            FileOutputStream(iconFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            
            val roundFile = File(dir, "ic_launcher_round.png")
            FileOutputStream(roundFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        }
    }
}
