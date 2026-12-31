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
import androidx.compose.runtime.MutableState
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

/** truescribe://note/<bookId>/<highlightId> */
data class NoteLink(val bookId: String, val highlightId: String) {
    companion object {
        fun parse(uri: Uri): NoteLink? {
            if (uri.scheme != "truescribe" || uri.host != "note") return null
            val seg = uri.pathSegments
            return if (seg.size >= 2) NoteLink(seg[0], seg[1]) else null
        }
    }
}

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateListOf<Uri>()
    private val noteLink = mutableStateOf<NoteLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Every screen paints its own strip behind Android's bar, so Android needs no veil over it.
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) handleIntent(intent)
        setContent { MarginTheme { App(incoming, noteLink) } }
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
        if (uri == null) return
        val link = NoteLink.parse(uri)
        if (link != null) noteLink.value = link else incoming.add(uri)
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
private fun App(incoming: SnapshotStateList<Uri>, noteLink: MutableState<NoteLink?>) {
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

    var focusHighlight by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(noteLink.value) {
        val link = noteLink.value ?: return@LaunchedEffect
        noteLink.value = null
        if (books.any { it.id == link.bookId }) {
            focusHighlight = null
            openId = link.bookId
            focusHighlight = link.highlightId
        } else {
            snackbar.showSnackbar("That document is no longer in your library")
        }
    }

    val entry = openId?.let { id -> books.firstOrNull { it.id == id } }
    if (entry != null) {
        key(entry.id) { ReaderScreen(entry, focusHighlightId = focusHighlight, onClose = { openId = null; focusHighlight = null }) }
    } else {
        LibraryScreen(
            importing = importing,
            onImport = { import(it, openAfter = false) },
            onOpen = { openId = it.id },
            onOpenNote = { book, hid -> focusHighlight = null; openId = book.id; focusHighlight = hid },
            snackbar = snackbar,
        )
    }
}
