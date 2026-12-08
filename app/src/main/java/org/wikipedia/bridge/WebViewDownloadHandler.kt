package org.wikipedia.bridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import org.wikipedia.R
import org.wikipedia.extensions.hostActivity
import org.wikipedia.gallery.MediaDownloadReceiver

class WebViewDownloadHandler(private val webView: WebView) : DownloadListener {
    private val downloadReceiver = MediaDownloadReceiver()
    private lateinit var permissionLauncher: ActivityResultLauncher<String>

    override fun onDownloadStart(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, contentLength: Long) {
        val activity = webView.hostActivity ?: return
        if (!URLUtil.isNetworkUrl(url)) {
            Toast.makeText(activity, R.string.err_cannot_save_file, Toast.LENGTH_SHORT).show()
            return
        }
        val startDownload = {
            downloadReceiver.download(activity, url, contentDisposition, mimeType)
            Toast.makeText(activity, R.string.gallery_save_progress, Toast.LENGTH_SHORT).show()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            startDownload()
            return
        }
        permissionLauncher = activity.activityResultRegistry.register("webViewDownloadPermission", ActivityResultContracts.RequestPermission()) { isGranted ->
            permissionLauncher.unregister()
            if (isGranted) {
                startDownload()
            } else {
                Toast.makeText(activity, R.string.gallery_save_image_write_permission_rationale, Toast.LENGTH_SHORT).show()
            }
        }
        permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
}
