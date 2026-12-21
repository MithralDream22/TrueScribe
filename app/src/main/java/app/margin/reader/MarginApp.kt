package app.margin.reader

import android.app.Application
import app.margin.reader.data.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MarginApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Library.init(this)
        app.margin.reader.ui.Appearance.init(this)
        app.margin.reader.data.Categories.init(this)
    }

    companion object {
        /** Outlives screens: used for final saves when a reader closes. */
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}
