package com.rheerkens.androidkeyboard.ai

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ResultReceiver
import android.util.DisplayMetrics
import android.view.Display
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import com.rheerkens.androidkeyboard.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.nio.ByteBuffer

/**
 * Android requires a foreground service before getMediaProjection. Only the ready signal crosses
 * the service boundary. The prompt owns the grant and releases the projection after one frame.
 */
class ScreenCaptureService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val receiver = intent?.let { IntentCompat.getParcelableExtra(it, READY, ResultReceiver::class.java) }
        try {
            val label = getString(R.string.ai_capture_notification)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.ai_capture_channel), NotificationManager.IMPORTANCE_LOW)
            )
            val notification = Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle(label)
                .setOngoing(true)
                .build()
            val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
            ServiceCompat.startForeground(this, NOTIFICATION, notification, type)
            if (receiver == null) stopSelf(startId) else receiver.send(Activity.RESULT_OK, null)
        } catch (_: RuntimeException) {
            receiver?.send(Activity.RESULT_CANCELED, null)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "read-screen"
        private const val NOTIFICATION = 7301
        private const val READY = "ready"

        /** Always ask Android for a new grant. No chooser for a different app or display. */
        fun consent(activity: Activity): Intent? {
            if (activity.window.decorView.display?.displayId != Display.DEFAULT_DISPLAY) return null
            val manager = activity.getSystemService(MediaProjectionManager::class.java) ?: return null
            return if (Build.VERSION.SDK_INT >= 34) {
                manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else manager.createScreenCaptureIntent()
        }

        /** Called only by the foreground prompt after consent, under its timeout and lifecycle. */
        suspend fun capture(activity: Activity, grant: Intent): Bitmap? {
            val manager = activity.getSystemService(MediaProjectionManager::class.java) ?: return null
            val ready = CompletableDeferred<Boolean>()
            val signal = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                    ready.complete(resultCode == Activity.RESULT_OK)
                }
            }
            val service = Intent(activity, ScreenCaptureService::class.java).putExtra(READY, signal)
            return try {
                // This activity is in the foreground. Start normally so cancellation before
                // onStartCommand cannot leave an outstanding foreground-start deadline. The
                // service promotes itself before signalling that projection can begin.
                activity.startService(service) ?: return null
                if (!ready.await() || !activity.hasWindowFocus() || activity.isFinishing) return null
                val projection = manager.getMediaProjection(Activity.RESULT_OK, grant) ?: return null
                try {
                    projection.oneFrame(activity)
                } finally {
                    projection.stop()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                null
            } finally {
                activity.stopService(service)
            }
        }
    }
}

private suspend fun MediaProjection.oneFrame(activity: Activity): Bitmap? {
    val display = activity.window.decorView.display ?: return null
    if (display.displayId != Display.DEFAULT_DISPLAY) return null
    val metrics = DisplayMetrics()
    @Suppress("DEPRECATION")
    display.getRealMetrics(metrics)
    // Render at the same bounded size as a picked photo, even on a large display.
    val (width, height) = InputImages.fit(metrics.widthPixels, metrics.heightPixels)
    val frame = CompletableDeferred<Bitmap?>()
    val main = Handler(Looper.getMainLooper())
    val callback = object : MediaProjection.Callback() {
        override fun onStop() { frame.complete(null) }
    }
    registerCallback(callback, main)
    try {
        ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).use { reader ->
            reader.setOnImageAvailableListener({
                if (!frame.isCompleted) {
                    try {
                        reader.acquireLatestImage()?.use { frame.complete(it.screenBitmap()) }
                    } catch (_: RuntimeException) {
                        frame.complete(null)
                    }
                }
            }, main)
            val mirror = createVirtualDisplay("Lowkey", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, main) ?: return null
            try {
                return frame.await()
            } finally {
                frame.cancel()
                mirror.release()
            }
        }
    } finally {
        unregisterCallback(callback)
    }
}

private fun Image.screenBitmap(): Bitmap? {
    val plane = planes.singleOrNull() ?: return null
    if (plane.pixelStride != 4) return null
    val pixels = screenPixels(plane.buffer, width, height, plane.rowStride) ?: return null
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        copyPixelsFromBuffer(pixels)
        setHasAlpha(false)
    }
}

/** Some displays align rows to more than four bytes. The last row may have no trailing padding. */
internal fun screenPixels(buffer: ByteBuffer, width: Int, height: Int, rowStride: Int): ByteBuffer? {
    val row = width * 4
    if (rowStride < row || buffer.remaining() < rowStride.toLong() * (height - 1) + row) return null
    val source = buffer.slice()
    if (rowStride == row) return source
    val packed = ByteBuffer.allocate(row * height)
    repeat(height) { y ->
        source.limit(y * rowStride + row)
        source.position(y * rowStride)
        packed.put(source)
    }
    packed.flip()
    return packed
}
