package de.andreasgiemza.turnus

import android.app.Application
import android.content.Context
import de.andreasgiemza.turnus.data.Store
import de.andreasgiemza.turnus.reminder.Reminders
import de.andreasgiemza.turnus.widget.TurnusWidget
import java.io.File

/**
 * Android creates this object before anything else of the app runs. It does not matter whether the
 * user opens the app, taps on the widget or a reminder is due: the data is always loaded first.
 */
class TurnusApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.open(File(filesDir, "turnus.json"), onChange = { refresh(this) })
        refresh(this)
    }
}

/** Updates everything outside of the app: the next alarm, the notifications and the widget. */
fun refresh(context: Context) {
    Reminders.update(context)
    TurnusWidget.update(context)
}
