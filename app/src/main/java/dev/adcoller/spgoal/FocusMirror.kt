package dev.adcoller.spgoal

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import neth.iecal.curbox.api.ICurboxApi
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/** Keeps Curbox focus in step with SP tracking. */
class FocusMirror(private val context: Context, private val tracking: () -> Boolean) : ServiceConnection {
    private val prefs = context.getSharedPreferences("config", Context.MODE_PRIVATE)
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var api: ICurboxApi? = null
    private var bound = false

    fun sync() {
        val wanted = tracking()
        if (api == null) {
            val pkg = prefs.getString("curbox", null) ?: return
            if (!bound) bound = context.bindService(
                Intent(BIND_ACTION).setPackage(pkg), this, Context.BIND_AUTO_CREATE)
            return // onServiceConnected calls sync again
        }
        worker.execute { runCatching { apply(wanted) } }
    }

    private fun apply(wanted: Boolean) {
        val curbox = api ?: return
        val name = prefs.getString("group", "").orEmpty()
        val state = JSONObject(curbox.query("FOCUS_ACTIVE") ?: return)
        val active = state.optString("active") == "true"
        val ours = prefs.getString("startedGroup", null)
        if (wanted && !active && name.isNotEmpty()) {
            val groups = JSONArray(curbox.list("FOCUS_GROUPS") ?: return)
            val id = (0 until groups.length()).map { groups.getJSONObject(it) }
                .firstOrNull { it.optString("name").equals(name, ignoreCase = true) }
                ?.optString("id") ?: return
            val result = curbox.execute("START_FOCUS", Bundle().apply {
                putString("target", id)
                putInt("minutes", 720) // ends earlier when SP stops
            })
            if (result == "OK") prefs.edit().putString("startedGroup", id).apply()
        } else if (!wanted && ours != null) {
            // Never stop a session that was started by hand for another group.
            if (!active || state.optString("focus_group_id") != ours ||
                curbox.execute("STOP_FOCUS", Bundle()) == "OK"
            ) prefs.edit().remove("startedGroup").apply()
        }
    }

    override fun onServiceConnected(name: ComponentName, service: IBinder) {
        api = ICurboxApi.Stub.asInterface(service)
        context.mainExecutor.execute { sync() }
    }

    override fun onServiceDisconnected(name: ComponentName) { api = null }

    fun close() {
        if (bound) context.unbindService(this)
        bound = false
        api = null
        worker.shutdown()
    }
}
