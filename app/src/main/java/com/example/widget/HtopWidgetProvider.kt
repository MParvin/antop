package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.ProcessInfo
import com.example.data.ProcessRepository

class HtopWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Handle custom refreshes if needed, or update on standard broadcasts
        if (Intent.ACTION_BOOT_COMPLETED == intent.action || "dev.madvin.htop.REFRESH_WIDGET" == intent.action) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisWidget = ComponentName(context, HtopWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }

    companion object {
        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_layout)
            val repository = ProcessRepository(context)
            val isRoot = repository.isRootAvailable()

            // Mode Label
            views.setTextViewText(R.id.widget_mode, if (isRoot) "Root" else "Standard")

            // Fetch and display active processes
            try {
                // Get processes (don't show system apps in widget)
                var processes = repository.getProcesses(showSystemApps = false)

                if (isRoot) {
                    // Sort by heaviest resource usage
                    processes = processes.sortedByDescending { it.cpuPercent ?: 0.0 }
                } else {
                    // Sort by most recently active
                    processes = processes.sortedByDescending { it.lastActiveTime }
                }

                // App 1
                if (processes.isNotEmpty()) {
                    val app = processes[0]
                    bindAppRow(context, views, app, isRoot, R.id.widget_app1_row, R.id.widget_app1_icon, R.id.widget_app1_name, R.id.widget_app1_stat)
                } else {
                    views.setViewVisibility(R.id.widget_app1_row, View.GONE)
                }

                // App 2
                if (processes.size > 1) {
                    val app = processes[1]
                    bindAppRow(context, views, app, isRoot, R.id.widget_app2_row, R.id.widget_app2_icon, R.id.widget_app2_name, R.id.widget_app2_stat)
                } else {
                    views.setViewVisibility(R.id.widget_app2_row, View.GONE)
                }

                // App 3
                if (processes.size > 2) {
                    val app = processes[2]
                    bindAppRow(context, views, app, isRoot, R.id.widget_app3_row, R.id.widget_app3_icon, R.id.widget_app3_name, R.id.widget_app3_stat)
                } else {
                    views.setViewVisibility(R.id.widget_app3_row, View.GONE)
                }

            } catch (e: Exception) {
                // Show fallback / error message in widget
                views.setTextViewText(R.id.widget_app1_name, "Open htop to grant access")
                views.setTextViewText(R.id.widget_app1_stat, "!")
                views.setViewVisibility(R.id.widget_app1_row, View.VISIBLE)
                views.setViewVisibility(R.id.widget_app2_row, View.GONE)
                views.setViewVisibility(R.id.widget_app3_row, View.GONE)
            }

            // Click to open main app
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val pendingIntent = PendingIntent.getActivity(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun bindAppRow(
            context: Context,
            views: RemoteViews,
            app: ProcessInfo,
            isRoot: Boolean,
            rowId: Int,
            iconId: Int,
            nameId: Int,
            statId: Int
        ) {
            views.setViewVisibility(rowId, View.VISIBLE)
            views.setTextViewText(nameId, app.appName.ifEmpty { app.packageName })

            // Icon
            val bmp = drawableToBitmap(app.icon)
            if (bmp != null) {
                views.setImageViewBitmap(iconId, bmp)
            } else {
                views.setImageViewResource(iconId, android.R.drawable.sym_def_app_icon)
            }

            // Stats
            val statText = if (isRoot) {
                val cpu = app.cpuPercent ?: 0.0
                val mem = app.memorySizeMB ?: 0L
                if (cpu > 0.0) "${cpu.toInt()}% CPU" else "${mem}MB"
            } else {
                if (app.isActiveNotification) "Active" else "Recent"
            }
            views.setTextViewText(statId, statText)
        }

        private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
            if (drawable == null) return null
            try {
                val width = drawable.intrinsicWidth.coerceAtLeast(1)
                val height = drawable.intrinsicHeight.coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, width, height)
                drawable.draw(canvas)
                return bitmap
            } catch (e: Exception) {
                return null
            }
        }
    }
}
