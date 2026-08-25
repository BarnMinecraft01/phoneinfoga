package com.phoneinfoga.android

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.net.toUri
import com.phoneinfoga.android.core.PhoneInfogaEngine
import com.phoneinfoga.android.data.SettingsRepository
import com.phoneinfoga.android.ui.PhoneInfogaApp
import com.phoneinfoga.android.ui.theme.PhoneInfogaTheme

class MainActivity : ComponentActivity() {

    private val engine by lazy { PhoneInfogaEngine() }
    private val settings by lazy { SettingsRepository(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sharedNumber = intent
            ?.takeIf { it.action == Intent.ACTION_SEND && it.type == "text/plain" }
            ?.getStringExtra(Intent.EXTRA_TEXT)

        setContent {
            PhoneInfogaTheme {
                PhoneInfogaApp(
                    engine = engine,
                    settings = settings,
                    initialNumber = sharedNumber,
                    onOpenLink = ::openLink,
                    onCopy = ::copyToClipboard,
                    onShare = ::shareText,
                )
            }
        }
    }

    private fun openLink(url: String) {
        val uri: Uri = runCatching { url.toUri() }.getOrElse {
            toast("Malformed link")
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            toast("No app can open this link")
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("PhoneInfoga scan", text))
    }

    private fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.action_share)))
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
