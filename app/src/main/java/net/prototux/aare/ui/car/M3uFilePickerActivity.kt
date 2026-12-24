package net.prototux.aare.ui.car

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Runs the system document picker outside the car-host Compose tree.
 * This avoids requiring an ActivityResultRegistryOwner from the car screen.
 */
internal class M3uFilePickerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                    "audio/x-mpegurl",
                    "application/vnd.apple.mpegurl",
                    "application/x-mpegURL",
                    "application/octet-stream",
                    "text/plain"
                ))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            try {
                startActivityForResult(picker, REQUEST_PICK_M3U)
            } catch (_: Exception) {
                finish()
            }
        }
    }

    @Deprecated("Uses the platform document-picker result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK_M3U && resultCode == RESULT_OK) {
            val uri: Uri? = data?.data
            if (uri != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                sendBroadcast(
                    Intent(M3U_PICKER_ACTION)
                        .setPackage(packageName)
                        .putExtra(M3U_PICKER_URI, uri.toString())
                )
            }
        }
        finish()
    }

    private companion object {
        const val REQUEST_PICK_M3U = 7314
    }
}
