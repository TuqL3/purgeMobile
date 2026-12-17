package com.purge.mobile

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews

const val EXTRA_CLEAN_SAFE = "clean_safe"

/** "8,3 GB free · 83%"; [fmt] turns bytes into text. */
fun freeText(free: Long, total: Long, fmt: (Long) -> String) =
    Msg("widget_free", fmt(free), percentFree(free, total))

fun percentFree(free: Long, total: Long) = if (total > 0) (free * 100 / total).toInt() else 0

fun cleanSafeIntent(ctx: Context) =
    Intent(ctx, MainActivity::class.java).putExtra(EXTRA_CLEAN_SAFE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun freeAndTotal() = StatFs(Environment.getExternalStorageDirectory().path).let { it.availableBytes to it.totalBytes }

class FreeSpaceWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val (free, total) = freeAndTotal()
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val clean = PendingIntent.getActivity(ctx, 1, cleanSafeIntent(ctx), PendingIntent.FLAG_IMMUTABLE)
        val views = RemoteViews(ctx.packageName, R.layout.widget_free).apply {
            setTextViewText(R.id.widget_text, freeText(free, total, ctx::fmt).text(ctx))
            setProgressBar(R.id.widget_bar, 100, 100 - percentFree(free, total), false) // bar shows used space
            setOnClickPendingIntent(R.id.widget_root, open)
            setOnClickPendingIntent(R.id.widget_clean, clean)
        }
        ids.forEach { mgr.updateAppWidget(it, views) }
    }

    companion object {
        /** Refresh every placed widget, e.g. after a delete. */
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, FreeSpaceWidget::class.java))
            if (ids.isNotEmpty()) FreeSpaceWidget().onUpdate(ctx, mgr, ids)
        }
    }
}

class CleanTile : TileService() {
    override fun onStartListening() {
        val (free, total) = freeAndTotal()
        qsTile?.apply { state = Tile.STATE_INACTIVE; subtitle = freeText(free, total, ::fmtBytes).text(this@CleanTile); updateTile() }
    }

    private fun fmtBytes(b: Long) = fmt(b)

    @Suppress("DEPRECATION")
    override fun onClick() {
        val i = cleanSafeIntent(this)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 2, i, PendingIntent.FLAG_IMMUTABLE))
        else startActivityAndCollapse(i)
    }
}
