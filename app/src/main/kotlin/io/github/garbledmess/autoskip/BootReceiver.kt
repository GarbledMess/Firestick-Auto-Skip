package io.github.garbledmess.autoskip

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Some Fire OS builds drop enabled accessibility services after an update or reboot; put ours back if we can. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs(context).masterEnabled) SelfEnabler.enableViaSecureSettings(context)
    }
}
