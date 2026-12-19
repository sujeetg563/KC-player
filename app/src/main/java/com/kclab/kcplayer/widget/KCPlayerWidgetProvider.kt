package com.kclab.kcplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.kclab.kcplayer.KCPlayerApplication
import com.kclab.kcplayer.MainActivity
import com.kclab.kcplayer.R
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

class KCPlayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidgetInstance(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in CONTROL_ACTIONS) return

        // Reject forged external broadcasts targeting this exported AppWidgetProvider
        val providedToken = intent.getStringExtra(EXTRA_WIDGET_TOKEN)
        if (!isValidWidgetToken(context, providedToken)) return

        val app = context.applicationContext as? KCPlayerApplication
        val manager = app?.playbackManager

        val hasActiveItem = manager?.playbackState?.value?.currentItem != null

        when (action) {
            ACTION_PLAY_PAUSE -> {
                if (hasActiveItem) {
                    manager?.togglePlayPause()
                    refreshAllWidgets(context)
                } else {
                    launchMainApp(context)
                }
            }
            ACTION_NEXT -> {
                if (hasActiveItem) {
                    manager?.playNext()
                    refreshAllWidgets(context)
                } else {
                    launchMainApp(context)
                }
            }
            ACTION_PREV -> {
                if (hasActiveItem) {
                    manager?.playPrevious()
                    refreshAllWidgets(context)
                } else {
                    launchMainApp(context)
                }
            }
            ACTION_REFRESH -> {
                refreshAllWidgets(context)
            }
        }
    }

    private fun launchMainApp(context: Context) {
        runCatching {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(openAppIntent)
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.kclab.kcplayer.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.kclab.kcplayer.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.kclab.kcplayer.widget.ACTION_PREV"
        const val ACTION_REFRESH = "com.kclab.kcplayer.widget.ACTION_REFRESH"
        private const val EXTRA_WIDGET_TOKEN = "kc_widget_auth_token"
        private const val PREF_WIDGET_AUTH = "kc_widget_auth_prefs"
        private const val KEY_WIDGET_TOKEN = "widget_action_token"
        private val CONTROL_ACTIONS = setOf(
            ACTION_PLAY_PAUSE,
            ACTION_NEXT,
            ACTION_PREV,
            ACTION_REFRESH
        )

        @Volatile
        private var cachedToken: String? = null

        private fun getOrCreateWidgetToken(context: Context): String {
            cachedToken?.let { return it }
            synchronized(this) {
                cachedToken?.let { return it }
                val prefs = context.applicationContext.getSharedPreferences(
                    PREF_WIDGET_AUTH,
                    Context.MODE_PRIVATE
                )
                val existing = prefs.getString(KEY_WIDGET_TOKEN, null)
                if (!existing.isNullOrBlank()) {
                    cachedToken = existing
                    return existing
                }
                val bytes = ByteArray(24)
                SecureRandom().nextBytes(bytes)
                val created = bytes.joinToString("") { "%02x".format(Locale.US, it) }
                prefs.edit().putString(KEY_WIDGET_TOKEN, created).apply()
                cachedToken = created
                return created
            }
        }

        internal fun isValidWidgetToken(context: Context, candidate: String?): Boolean {
            if (candidate.isNullOrBlank()) return false
            val expected = getOrCreateWidgetToken(context)
            return MessageDigest.isEqual(
                candidate.toByteArray(Charsets.UTF_8),
                expected.toByteArray(Charsets.UTF_8)
            )
        }

        fun refreshAllWidgets(context: Context) {
            try {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val componentName = ComponentName(context, KCPlayerWidgetProvider::class.java)
                val ids = appWidgetManager.getAppWidgetIds(componentName)
                for (id in ids) {
                    updateWidgetInstance(context, appWidgetManager, id)
                }
            } catch (_: Exception) {}
        }

        private fun updateWidgetInstance(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val app = context.applicationContext as? KCPlayerApplication
            val state = app?.playbackManager?.playbackState?.value
            val currentItem = state?.currentItem
            val isPlaying = state?.isPlaying == true

            val title = currentItem?.title ?: "KC Player"
            val subtitle = when {
                currentItem != null -> "${currentItem.artistOrResolution} • ${currentItem.format}"
                else -> "Tap to play local videos & music"
            }

            val views = RemoteViews(context.packageName, R.layout.kc_player_widget)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_subtitle, subtitle)
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_fill
            )

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_logo, openAppPending)

            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                buildBroadcastPendingIntent(context, ACTION_PLAY_PAUSE, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                buildBroadcastPendingIntent(context, ACTION_NEXT, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                buildBroadcastPendingIntent(context, ACTION_PREV, 103)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildBroadcastPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, KCPlayerWidgetProvider::class.java).apply {
                this.action = action
                putExtra(EXTRA_WIDGET_TOKEN, getOrCreateWidgetToken(context))
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
