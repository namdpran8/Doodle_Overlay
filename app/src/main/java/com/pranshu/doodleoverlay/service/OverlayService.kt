package com.pranshu.doodleoverlay.service

import android.R.attr.description
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.Log

import com.pranshu.doodleoverlay.R
import com.pranshu.doodleoverlay.ui.MainActivity

/**
 * Foreground service that displays a floating overlay with the doodle image
 * Supports: opacity control, position locking, resizing, and show/hide toggle
 *
 * IMPORTANT: This overlay is VISUAL ASSISTANCE ONLY
 * It does NOT automate touches or interact with other apps
 */
class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var controlPanelView: View? = null

    private var isOverlayVisible = true
    private var isPositionLocked = true // Start LOCKED (touch pass-through)
    private var overlayParams: WindowManager.LayoutParams? = null

    // For dragging
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    // For resizing (pinch to zoom)
    private var scaleGestureDetector: ScaleGestureDetector? = null
    private var scaleFactor = 1.0f

    companion object {
        const val EXTRA_BITMAP = "extra_bitmap"
        var currentBitmap: Bitmap? = null // Shared bitmap reference
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "overlay_service_channel"
        private const val TAG = "OverlayService"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service started")

        // Start as foreground service
        startForeground(NOTIFICATION_ID, createNotification())

        if (overlayView == null) {
            createOverlay()
        }
        return START_STICKY
    }

    /**
     * Create notification channel for Android 8.0+
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Doodle overlay is running"
                setShowBadge(false)
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }

    /**
     * Create notification for foreground service
     */
    private fun createNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle("Doodle Overlay Active")
        .setContentText("Overlay is running. Tap to return to app.")
        .setSmallIcon(android.R.drawable.ic_menu_edit)
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    /**
     * Create and display the floating overlay
     */
    private fun createOverlay() {
        Log.d(TAG, "Creating overlay...")

        try {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

            // Check if bitmap exists
            if (currentBitmap == null) {
                Log.e(TAG, "No bitmap available!")
                Toast.makeText(this, "No image to display", Toast.LENGTH_SHORT).show()
                stopSelf()
                return
            }

            Log.d(TAG, "Bitmap size: ${currentBitmap?.width}x${currentBitmap?.height}")

            // Create overlay view
            overlayView = LayoutInflater.from(this).inflate(R.layout.overlay_layout, null)
            val imageView = overlayView?.findViewById<ImageView>(R.id.overlayImageView)

            // Set the doodle image
            currentBitmap?.let { bitmap ->
                imageView?.setImageBitmap(bitmap)
                Log.d(TAG, "Bitmap set to ImageView")
            }

            // Setup scale gesture detector for pinch-to-zoom
            scaleGestureDetector = ScaleGestureDetector(this, ScaleListener(imageView))

            // Overlay layout parameters
            val overlayParams = createWindowLayoutParams()

            // Add overlay to window
            windowManager?.addView(overlayView, overlayParams)
            Log.d(TAG, "Overlay added to window manager")

            // Setup touch listener for dragging and scaling
            setupOverlayTouchListener(overlayView, overlayParams)

            // Create control panel
            createControlPanel()

            Toast.makeText(this, "Overlay started!", Toast.LENGTH_SHORT).show()

        } catch (e: Exception) {
            Log.e(TAG, "Error creating overlay", e)
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    /**
     * Create window layout parameters for overlay
     */
    private fun createWindowLayoutParams(): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, // Let touches pass through!
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 100
        }
    }

    /**
     * Setup touch listener for dragging and pinch-to-zoom
     */
    private fun setupOverlayTouchListener(view: View?, params: WindowManager.LayoutParams) {
        view?.setOnTouchListener { v, event ->
            // Handle scaling
            scaleGestureDetector?.onTouchEvent(event)

            // Handle dragging only if not locked
            if (!isPositionLocked) {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                    }

                    MotionEvent.ACTION_MOVE -> {
                        // Only move if not scaling
                        if (!scaleGestureDetector!!.isInProgress) {
                            params.x = initialX + (event.rawX - initialTouchX).toInt()
                            params.y = initialY + (event.rawY - initialTouchY).toInt()
                            windowManager?.updateViewLayout(overlayView, params)
                        }
                    }
                }
            }
            true
        }
    }

    /**
     * Scale gesture listener for pinch-to-zoom
     */
    private inner class ScaleListener(private val imageView: ImageView?) :
        ScaleGestureDetector.SimpleOnScaleGestureListener() {

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scaleFactor *= detector.scaleFactor
            scaleFactor = scaleFactor.coerceIn(0.5f, 3.0f) // Min 50%, Max 300%

            imageView?.scaleX = scaleFactor
            imageView?.scaleY = scaleFactor

            return true
        }
    }

    /**
     * Create floating control panel
     */
    private fun createControlPanel() {
        controlPanelView = LayoutInflater.from(this).inflate(R.layout.control_panel_layout, null)

        val controlParams = createControlPanelParams()

        // Opacity slider
        val opacitySlider = controlPanelView?.findViewById<SeekBar>(R.id.opacitySlider)
        opacitySlider?.progress = 70 // Default 70% opacity
        opacitySlider?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                overlayView?.alpha = progress / 100f
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Lock position button
        controlPanelView?.findViewById<View>(R.id.lockButton)?.setOnClickListener {
            isPositionLocked = !isPositionLocked
            // Update button appearance (you can add visual feedback)
        }

        // Toggle visibility button
        controlPanelView?.findViewById<View>(R.id.toggleButton)?.setOnClickListener {
            isOverlayVisible = !isOverlayVisible
            overlayView?.visibility = if (isOverlayVisible) View.VISIBLE else View.GONE
        }

        // Close overlay button
        controlPanelView?.findViewById<View>(R.id.closeButton)?.setOnClickListener {
            stopSelf()
        }

        // Add control panel to window
        try {
            windowManager?.addView(controlPanelView, controlParams)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Make control panel draggable
        setupControlPanelDragging(controlParams)
    }

    /**
     * Create layout parameters for control panel
     */
    private fun createControlPanelParams(): WindowManager.LayoutParams {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 50
        }
    }

    /**
     * Setup dragging for control panel
     */
    private fun setupControlPanelDragging(params: WindowManager.LayoutParams) {
        val dragHandle = controlPanelView?.findViewById<View>(R.id.dragHandle)

        dragHandle?.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                }

                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager?.updateViewLayout(controlPanelView, params)
                }
            }
            true
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        // Remove views from window
        overlayView?.let { windowManager?.removeView(it) }
        controlPanelView?.let { windowManager?.removeView(it) }

        // Clean up bitmap
        currentBitmap = null
    }
}


