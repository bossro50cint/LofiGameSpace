package com.lofi.gamespace.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.View
import android.view.WindowManager
import com.lofi.gamespace.R
import com.lofi.gamespace.overlay.OverlayService
import com.lofi.gamespace.ui.toast
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** لقطة شاشة أو تسجيل فيديو (بدون صوت). تتوقف الخدمة فور الانتهاء */
class CaptureService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var recorder: MediaRecorder? = null
    private var videoFile: ParcelFileDescriptor? = null
    private var videoUri: Uri? = null
    private var done = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishRecording()
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        if (projection != null || intent == null) return START_NOT_STICKY

        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val active = data?.let {
            manager.getMediaProjection(intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED), it)
        }
        if (active == null) {
            fail()
            return START_NOT_STICKY
        }
        active.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                finishRecording()
                stopSelf()
            }
        }, handler)
        projection = active

        if (intent.getStringExtra(EXTRA_MODE) == MODE_RECORD) {
            startRecording(active)
        } else {
            // ننتظر حتى تختفي نافذة الموافقة
            handler.postDelayed({ takeScreenshot(active) }, 700L)
        }
        return START_NOT_STICKY
    }

    private fun screenSize(): Point {
        val manager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val size = Point()
        @Suppress("DEPRECATION")
        manager.getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size)
        return size
    }

    // ---------- لقطة الشاشة ----------
    private fun takeScreenshot(active: MediaProjection) {
        val size = screenSize()
        val images = ImageReader.newInstance(size.x, size.y, PixelFormat.RGBA_8888, 2)
        reader = images
        images.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            if (done) {
                image.close()
                return@setOnImageAvailableListener
            }
            done = true
            val saved = image.use { saveScreenshot(it) }
            toast(if (saved) R.string.screenshot_saved else R.string.capture_failed)
            stopSelf()
        }, handler)
        display = active.createVirtualDisplay(
            "screenshot", size.x, size.y, resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, images.surface, null, null
        )
        // الشاشة الساكنة قد لا ترسل أي صورة، لذلك نطلب إعادة الرسم حتى تصل
        for (attempt in 1..3) {
            handler.postDelayed({ if (!done) redraw(images) }, attempt * 1000L)
        }
        handler.postDelayed({ if (!done) fail() }, 5000L)
    }

    private fun redraw(images: ImageReader) {
        Log.i(TAG, "no frame yet, asking for a redraw")
        display?.surface = null
        display?.surface = images.surface
        if (!Settings.canDrawOverlays(this)) return
        // نقطة شفافة تظهر وتختفي فيعيد أندرويد رسم الشاشة
        val windows = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dot = View(this).apply { setBackgroundColor(Color.argb(1, 0, 0, 0)) }
        val params = WindowManager.LayoutParams(
            1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        )
        windows.addView(dot, params)
        // معالج منفصل حتى تُزال النقطة ولو توقفت الخدمة قبلها
        Handler(Looper.getMainLooper()).postDelayed({ windows.removeView(dot) }, 100L)
    }

    private fun saveScreenshot(image: Image): Boolean {
        val plane = image.planes[0]
        val rowPadding = plane.rowStride - plane.pixelStride * image.width
        val padded = Bitmap.createBitmap(
            image.width + rowPadding / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888
        )
        padded.copyPixelsFromBuffer(plane.buffer)
        val bitmap = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        val name = "Neonix_${System.currentTimeMillis()}.png"
        fun write(stream: OutputStream) = stream.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uri = createMedia(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, name, "image/png",
                    Environment.DIRECTORY_PICTURES
                ) ?: return false
                val stream = contentResolver.openOutputStream(uri) ?: return false
                write(stream)
                publish(uri)
            } else {
                write(File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), name).outputStream())
            }
            true
        } catch (e: IOException) {
            false
        }
    }

    // ---------- تسجيل الفيديو ----------
    private fun startRecording(active: MediaProjection) {
        val screen = screenSize()
        // نصغّر إلى 720p تقريبًا ليناسب الهواتف المتوسطة
        val scale = minOf(1f, 720f / minOf(screen.x, screen.y))
        val width = (screen.x * scale).toInt() / 16 * 16
        val height = (screen.y * scale).toInt() / 16 * 16
        val name = "Neonix_${System.currentTimeMillis()}.mp4"

        @Suppress("DEPRECATION")
        val media = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
        recorder = media
        try {
            media.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            media.setVideoSize(width, height)
            media.setVideoFrameRate(30)
            media.setVideoEncodingBitRate(5_000_000)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uri = createMedia(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, name, "video/mp4",
                    Environment.DIRECTORY_MOVIES
                ) ?: throw IOException("no uri")
                videoUri = uri
                val file = contentResolver.openFileDescriptor(uri, "w") ?: throw IOException("no file")
                videoFile = file
                media.setOutputFile(file.fileDescriptor)
            } else {
                media.setOutputFile(File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), name).absolutePath)
            }
            media.prepare()
            display = active.createVirtualDisplay(
                "record", width, height, resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, media.surface, null, null
            )
            media.start()
            isRecording = true
            toast(R.string.recording_started)
        } catch (e: IOException) {
            abortRecording()
        } catch (e: RuntimeException) {
            abortRecording()
        }
    }

    private fun abortRecording() {
        recorder?.release()
        recorder = null
        videoFile?.close()
        videoFile = null
        videoUri?.let { contentResolver.delete(it, null, null) }
        videoUri = null
        fail()
    }

    private fun finishRecording() {
        val media = recorder ?: return
        recorder = null
        isRecording = false
        var saved = true
        try {
            media.stop()
        } catch (e: RuntimeException) {
            saved = false // تسجيل قصير جدًا
        }
        media.release()
        videoFile?.close()
        videoFile = null
        videoUri?.let { if (saved) publish(it) else contentResolver.delete(it, null, null) }
        videoUri = null
        toast(if (saved) R.string.recording_saved else R.string.capture_failed)
    }

    private fun createMedia(collection: Uri, name: String, type: String, folder: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Neonix")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        return contentResolver.insert(collection, values)
    }

    private fun publish(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, values, null, null)
        }
    }

    private fun fail() {
        done = true
        toast(R.string.capture_failed)
        stopSelf()
    }

    override fun onDestroy() {
        finishRecording()
        handler.removeCallbacksAndMessages(null)
        display?.release()
        reader?.close()
        projection?.stop()
        projection = null
        OverlayService.instance?.setHidden(false)
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.capture_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_gamepad)
            .setContentTitle(getString(R.string.capture_running))
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
            .build()
    }

    companion object {
        const val MODE_SCREENSHOT = "screenshot"
        const val MODE_RECORD = "record"
        private const val ACTION_STOP = "com.lofi.gamespace.STOP_CAPTURE"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val TAG = "NeonixCapture"
        private const val CHANNEL = "capture"
        private const val NOTIFICATION_ID = 2

        var isRecording = false
            private set

        fun start(context: Context, mode: String, resultCode: Int, data: Intent) {
            context.startForegroundService(
                Intent(context, CaptureService::class.java)
                    .putExtra(EXTRA_MODE, mode)
                    .putExtra(EXTRA_CODE, resultCode)
                    .putExtra(EXTRA_DATA, data)
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, CaptureService::class.java).setAction(ACTION_STOP))
        }
    }
}
