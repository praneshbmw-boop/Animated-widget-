package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import com.example.MainActivity
import com.example.R
import com.example.data.WeatherRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class VillageAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, VillageAppWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.ACTION_REFRESH_WIDGET"

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.village_app_widget)
            val prefs = context.getSharedPreferences(WeatherRepository.PREFS_NAME, Context.MODE_PRIVATE)
            val temp = prefs.getInt(WeatherRepository.KEY_TEMP, 24)
            val cond = prefs.getString(WeatherRepository.KEY_COND, "Partly Cloudy") ?: "Partly Cloudy"
            val city = prefs.getString(WeatherRepository.KEY_CITY, "Local Village") ?: "Local Village"

            views.setTextViewText(R.id.widget_weather_temp, "${temp}°C · $cond")
            views.setTextViewText(R.id.widget_weather_city, city)

            val dateStr = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Calendar.getInstance().time)
            views.setTextViewText(R.id.widget_date_text, dateStr)

            // Render crisp Google-coloured 3D-extruded clock bitmap for the Home Screen widget
            views.setImageViewBitmap(R.id.widget_clock_image, renderGoogleClockBitmap(context))

            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun renderGoogleClockBitmap(context: Context): Bitmap {
            val w = 520
            val h = 160
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val cal = Calendar.getInstance()
            val h24 = cal.get(Calendar.HOUR_OF_DAY)
            val h12 = if (h24 % 12 == 0) 12 else h24 % 12
            val hStr = h12.toString().padStart(2, '0')
            val mStr = cal.get(Calendar.MINUTE).toString().padStart(2, '0')

            val typeface = ResourcesCompat.getFont(context, R.font.fredoka)
                ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                textSize = 112f
                textAlign = Paint.Align.CENTER
            }

            val chars = listOf(
                Triple(hStr[0].toString(), 0xFF4285F4.toInt(), 0xFF18348A.toInt()),
                Triple(hStr[1].toString(), 0xFFEA4335.toInt(), 0xFF79140C.toInt()),
                Triple(":", 0xFF4285F4.toInt(), 0xFF18348A.toInt()),
                Triple(mStr[0].toString(), 0xFFFBBC05.toInt(), 0xFF875F00.toInt()),
                Triple(mStr[1].toString(), 0xFF34A853.toInt(), 0xFF11451E.toInt())
            )
            val xs = listOf(88f, 178f, 260f, 342f, 432f)
            val baseY = 118f

            chars.forEachIndexed { idx, (ch, face, deep) ->
                val x = xs[idx]
                for (layer in 6 downTo 1) {
                    paint.color = deep
                    canvas.drawText(ch, x + layer * 0.5f, baseY + layer * 2.2f, paint)
                }
                paint.color = face
                canvas.drawText(ch, x, baseY, paint)
            }

            // Tiny cozy hill & house silhouette accent at bottom edge
            val hillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 130f, 0f, 160f,
                    0xFF34A853.toInt(), 0xFF2E8B57.toInt(),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawOval(RectF(-40f, 136f, 560f, 200f), hillPaint)
            return bmp
        }
    }
}
