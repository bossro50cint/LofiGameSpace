package com.lofi.gamespace.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import com.lofi.gamespace.overlay.OverlayService

/** شاشة شفافة تطلب موافقة أندرويد على تصوير الشاشة */
class CaptureRequestActivity : Activity() {

    private val mode: String
        get() = intent.getStringExtra(EXTRA_MODE) ?: CaptureService.MODE_SCREENSHOT

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (mode == CaptureService.MODE_SCREENSHOT) OverlayService.instance?.setHidden(true)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST && resultCode == RESULT_OK && data != null) {
            CaptureService.start(this, mode, resultCode, data)
        } else {
            OverlayService.instance?.setHidden(false)
        }
        finish()
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val REQUEST = 1

        fun start(context: Context, mode: String) {
            context.startActivity(
                Intent(context, CaptureRequestActivity::class.java)
                    .putExtra(EXTRA_MODE, mode)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
