package app.margin.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import app.margin.reader.data.BookEntry
import app.margin.reader.data.Library
import app.margin.reader.data.Prefs
import app.margin.reader.reader.ReaderController
import app.margin.reader.ui.LibraryScreen
import app.margin.reader.ui.MarginTheme
import app.margin.reader.ui.ReaderScreen
import kotlinx.coroutines.launch

/** Lets the activity forward hardware keys (volume, page up/down) to the open reader. */
object KeyBus {
    var reader: ReaderController? = null
}

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateListOf<Uri>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent { MarginTheme { App(incoming) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val uri: Uri? = when (i?.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (uri != null) incoming.add(uri)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val r = KeyBus.reader
        if (r != null) {
            val volume = Prefs.volumeKeys(this)
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> if (volume) { r.view.nextPage(); return true }
                KeyEvent.KEYCODE_VOLUME_UP -> if (volume) { r.view.prevPage(); return true }
                KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_SPACE -> { r.view.nextPage(); return true }
                KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_DPAD_LEFT -> { r.view.prevPage(); return true }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun App(incoming: SnapshotStateList<Uri>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    val books by Library.books.collectAsState()

    fun import(uris: List<Uri>, openAfter: Boolean) {
        scope.launch {
            importing = true
            val dm = context.resources.displayMetrics
            val aspect = maxOf(dm.widthPixels, dm.heightPixels).toFloat() / minOf(dm.widthPixels, dm.heightPixels)
            var last: BookEntry? = null
            for (u in uris) {
                try {
                    last = Library.import(context, u, aspect)
                } catch (e: Throwable) {
                    snackbar.showSnackbar(e.message ?: "Could not open this file")
                }
            }
            importing = false
            if (openAfter || uris.size == 1) last?.let { openId = it.id }
        }
    }

    // Files opened from other apps ("Open with…", "Share…").
    LaunchedEffect(incoming.size) {
        if (incoming.isNotEmpty()) {
            val list = incoming.toList()
            incoming.clear()
            openId = null
            import(list, openAfter = true)
        }
    }

    val entry = openId?.let { id -> books.firstOrNull { it.id == id } }
    if (entry != null) {
        key(entry.id) { ReaderScreen(entry, onClose = { openId = null }) }
    } else {
        LibraryScreen(
            importing = importing,
            onImport = { import(it, openAfter = false) },
            onOpen = { openId = it.id },
            snackbar = snackbar,
        )
    }
}
