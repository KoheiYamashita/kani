package jp.a0235.kani

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import jp.a0235.kani.service.OverlayService

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(intent, REQUEST_OVERLAY)
            return
        }

        launchOverlay()
    }

    @Deprecated("Use registerForActivityResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OVERLAY) {
            if (Settings.canDrawOverlays(this)) {
                launchOverlay()
            } else {
                finish()
            }
        }
    }

    private fun launchOverlay() {
        val autoListen = intent?.action == Intent.ACTION_ASSIST
        val serviceIntent = Intent(this, OverlayService::class.java).apply {
            putExtra(OverlayService.EXTRA_AUTO_LISTEN, autoListen)
            putExtra(OverlayService.EXTRA_SHOW, true)
        }
        startForegroundService(serviceIntent)
        finish()
    }

    companion object {
        private const val REQUEST_OVERLAY = 1001
    }
}
