package me.naptila.arkswitch.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import me.naptila.arkswitch.R
import me.naptila.arkswitch.ShortcutLaunchActivity

object ShortcutHelper {
    const val ACTION_LAUNCH_SERVER = "me.naptila.arkswitch.ACTION_LAUNCH_SERVER"
    const val EXTRA_SERVER = "server"

    fun requestPinShortcut(context: Context, target: ServerTarget): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return false
        }
        val intent = Intent(context, ShortcutLaunchActivity::class.java).apply {
            action = ACTION_LAUNCH_SERVER
            putExtra(EXTRA_SERVER, target.id)
        }
        val (shortcutId, shortLabel, longLabel, fallbackRes) = when (target) {
            ServerTarget.OFFICIAL -> Quad(
                "pin_launch_official",
                context.getString(R.string.shortcut_official_short),
                context.getString(R.string.shortcut_official_long),
                R.drawable.ic_shortcut_official,
            )
            ServerTarget.BILIBILI -> Quad(
                "pin_launch_bilibili",
                context.getString(R.string.shortcut_bilibili_short),
                context.getString(R.string.shortcut_bilibili_long),
                R.drawable.ic_shortcut_bilibili,
            )
        }

        val icon = buildBadgedGameIcon(context, target)
            ?: IconCompat.createWithResource(context, fallbackRes)

        val info = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(shortLabel)
            .setLongLabel(shortLabel)
            .setIcon(icon)
            .setIntent(intent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }

    private fun buildBadgedGameIcon(context: Context, target: ServerTarget): IconCompat? {
        return runCatching {
            val drawable = context.packageManager.getApplicationIcon(target.packageName)
            val size = 192
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)

            // Draw a refined pill badge in bottom-right corner
            val badgeText = if (target == ServerTarget.OFFICIAL) "官" else "B"
            val badgeBgColor = if (target == ServerTarget.OFFICIAL) {
                Color.parseColor("#0284C7")
            } else {
                Color.parseColor("#FB7299")
            }

            val badgeR = 34f
            val cx = size - badgeR - 10f
            val cy = size - badgeR - 10f

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, badgeR + 4.5f, ringPaint)

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = badgeBgColor
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, badgeR, fillPaint)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fm = textPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(badgeText, cx, baseline, textPaint)

            IconCompat.createWithBitmap(bmp)
        }.getOrNull()
    }

    private data class Quad(
        val id: String,
        val shortLabel: String,
        val longLabel: String,
        val fallbackRes: Int,
    )
}
