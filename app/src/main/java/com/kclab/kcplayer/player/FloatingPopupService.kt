package com.kclab.kcplayer.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kclab.kcplayer.KCPlayerApplication
import com.kclab.kcplayer.MainActivity
import com.kclab.kcplayer.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.abs
import kotlin.math.roundToInt

class FloatingPopupService : Service() {

    companion object {
        private const val CHANNEL_ID = "kc_floating_popup_channel"
        private const val NOTIF_ID = 4409
        const val ACTION_CLOSE = "com.kclab.kcplayer.FLOATING_POPUP_CLOSE"
        const val ACTION_EXPAND = "com.kclab.kcplayer.FLOATING_POPUP_EXPAND"
        const val ACTION_TOGGLE_PLAY = "com.kclab.kcplayer.FLOATING_POPUP_TOGGLE_PLAY"

        @Volatile
        var isRunning: Boolean = false
            private set

        val expandToFullscreenTrigger = MutableStateFlow(0L)
        val closedTrigger = MutableStateFlow(0L)

        fun start(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                return
            }
            val intent = Intent(context, FloatingPopupService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingPopupService::class.java))
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootView: FrameLayout? = null
    private var videoLayout: VLCVideoLayout? = null
    private var playPauseBtn: ImageButton? = null
    private var controlsOverlay: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentScale = 1.0f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()

        val notif = buildNotification()
        val fgStarted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notif)
            }
            true
        }.getOrDefault(false)

        if (!fgStarted || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this))) {
            stopSelf()
            return
        }

        runCatching { attachOverlayWindow() }.onFailure {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CLOSE -> {
                (application as? KCPlayerApplication)?.playbackManager?.stopVideoPlayback()
                closedTrigger.value = System.currentTimeMillis()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAY -> {
                (application as? KCPlayerApplication)?.playbackManager?.togglePlayPause()
                return START_NOT_STICKY
            }
            ACTION_EXPAND -> {
                expandToFullscreen()
                return START_NOT_STICKY
            }
        }
        val app = application as? KCPlayerApplication
        if (intent == null && app?.playbackManager?.playbackState?.value?.currentItem == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        videoLayout?.let { layout ->
            app?.playbackManager?.attachVideoLayout(layout)
        }
        updatePlayPauseIcon(app?.playbackManager?.playbackState?.value?.isPlaying == true)
        return START_NOT_STICKY
    }

    private fun attachOverlayWindow() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val app = application as KCPlayerApplication

        val dm = resources.displayMetrics
        val baseW = dp(248)
        val baseH = dp(144)

        val typeFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            baseW,
            baseH,
            typeFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - baseW - dp(14)).coerceAtLeast(0)
            y = (dm.heightPixels - baseH - dp(120)).coerceAtLeast(dp(48))
        }
        layoutParams = params

        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0E111E"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            clipToOutline = true
            elevation = dp(12).toFloat()
        }

        val vlcView = VLCVideoLayout(this).apply {
            keepScreenOn = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        videoLayout = vlcView
        container.addView(vlcView)
        app.playbackManager.attachVideoLayout(vlcView)

        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        controlsOverlay = overlay

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(175, 0, 0, 0), Color.TRANSPARENT)
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val btnExpand = createCircleButton(R.drawable.ic_aspect_ratio_regular, "Expand") {
            expandToFullscreen()
        }
        val btnZoomOut = createCircleButton(R.drawable.ic_fast_rewind_regular, "Zoom Out") {
            applyScale(currentScale - 0.18f)
        }
        val btnZoomIn = createCircleButton(R.drawable.ic_add_regular, "Zoom In") {
            applyScale(currentScale + 0.18f)
        }
        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        val btnClose = createCircleButton(R.drawable.ic_close_regular, "Close") {
            (application as? KCPlayerApplication)?.playbackManager?.stopVideoPlayback()
            closedTrigger.value = System.currentTimeMillis()
            stopSelf()
        }

        topBar.addView(btnExpand)
        topBar.addView(spacerView())
        topBar.addView(btnZoomOut)
        topBar.addView(spacerView())
        topBar.addView(btnZoomIn)
        topBar.addView(spacer)
        topBar.addView(btnClose)
        overlay.addView(topBar)

        val centerPlayBtn = ImageButton(this).apply {
            val sz = dp(38)
            layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(155, 0, 0, 0))
            }
            setColorFilter(Color.WHITE)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener {
                (application as? KCPlayerApplication)?.playbackManager?.togglePlayPause()
            }
        }
        playPauseBtn = centerPlayBtn
        updatePlayPauseIcon(app.playbackManager.playbackState.value.isPlaying)
        overlay.addView(centerPlayBtn)

        container.addView(overlay)

        serviceScope.launch {
            app.playbackManager.playbackState.collectLatest { state ->
                updatePlayPauseIcon(state.isPlaying)
            }
        }

        val scaleDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    applyScale(currentScale * detector.scaleFactor)
                    return true
                }
            }
        )

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (scaleDetector.isInProgress) {
                return@setOnTouchListener true
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).roundToInt()
                    val dy = (event.rawY - initialTouchY).roundToInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    val maxX = (resources.displayMetrics.widthPixels - params.width).coerceAtLeast(0)
                    val maxY = (resources.displayMetrics.heightPixels - params.height).coerceAtLeast(0)
                    params.x = (initialX + dx).coerceIn(0, maxX)
                    params.y = (initialY + dy).coerceIn(0, maxY)
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        overlay.visibility = if (overlay.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }

        rootView = container
        runCatching { wm.addView(container, params) }
    }

    private fun applyScale(newScale: Float) {
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val root = rootView ?: return
        val dm = resources.displayMetrics
        val maxScale = ((dm.widthPixels - dp(24)) / dp(248).toFloat()).coerceIn(1.0f, 1.85f)
        currentScale = newScale.coerceIn(0.68f, maxScale)
        val newW = (dp(248) * currentScale).roundToInt().coerceIn(dp(160), dm.widthPixels - dp(16))
        val newH = (dp(144) * currentScale).roundToInt().coerceIn(dp(92), dm.heightPixels - dp(40))
        params.width = newW
        params.height = newH
        params.x = params.x.coerceIn(0, (dm.widthPixels - newW).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (dm.heightPixels - newH).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(root, params) }
    }

    private fun expandToFullscreen() {
        expandToFullscreenTrigger.value = System.currentTimeMillis()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_EXPAND
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startActivity(intent)
        stopSelf()
    }

    private fun updatePlayPauseIcon(isPlaying: Boolean) {
        playPauseBtn?.post {
            playPauseBtn?.setImageResource(
                if (isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_fill
            )
        }
    }

    private fun createCircleButton(iconRes: Int, desc: String, onClick: () -> Unit): ImageButton {
        val sz = dp(26)
        return ImageButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            setImageResource(iconRes)
            contentDescription = desc
            setColorFilter(Color.WHITE)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(145, 0, 0, 0))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun spacerView(): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(6), 1)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Floating Video Popup",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                action = ACTION_EXPAND
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val closePending = PendingIntent.getService(
            this,
            11,
            Intent(this, FloatingPopupService::class.java).apply { action = ACTION_CLOSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val togglePending = PendingIntent.getService(
            this,
            12,
            Intent(this, FloatingPopupService::class.java).apply { action = ACTION_TOGGLE_PLAY },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play_fill)
            .setContentTitle("KC Player Popup")
            .setContentText("Floating video player active")
            .setContentIntent(openPending)
            .addAction(R.drawable.ic_pause_fill, "Play/Pause", togglePending)
            .addAction(R.drawable.ic_close_regular, "Close", closePending)
            .setOngoing(true)
            .build()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).roundToInt()
    }

    override fun onDestroy() {
        isRunning = false
        serviceScope.cancel()
        val app = application as? KCPlayerApplication
        videoLayout?.let { layout ->
            app?.playbackManager?.detachVideoLayout(layout)
        }
        rootView?.let { view ->
            runCatching { windowManager?.removeViewImmediate(view) }
        }
        rootView = null
        videoLayout = null
        super.onDestroy()
    }
}
