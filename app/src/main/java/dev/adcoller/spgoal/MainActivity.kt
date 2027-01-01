package dev.adcoller.spgoal

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import neth.iecal.curbox.api.ICurboxApi
import kotlin.concurrent.thread

const val BIND_ACTION = "neth.iecal.curbox.api.BIND"
const val CONDITION_ID = "sp_study_credit"
private const val PERMISSION_ACTION = "neth.iecal.curbox.api.REQUEST_PERMISSION"
private const val REQUEST_APPROVAL = 1

class MainActivity : Activity() {
    private var bound = false
    private var askIfNeeded = false // one approval prompt per tap on Save
    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("config", MODE_PRIVATE) }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            val api = ICurboxApi.Stub.asInterface(service)
            thread {
                // null means Curbox has not approved this app yet.
                val result = runCatching {
                    check(api.apiVersion() >= 3) { "Curbox is too old" }
                    if (!api.isGranted) null
                    else api.execute("REGISTER_UNLOCK_CONDITION", Bundle().apply {
                        putString("id", CONDITION_ID)
                        putString("label", "Spend study time (Super Productivity)")
                        putString("activity", CheckRequirementActivity::class.java.name)
                    }) ?: "FAILED"
                }.getOrElse { it.message ?: "FAILED" }
                runOnUiThread {
                    when {
                        result != null -> status.text = "Registration: $result"
                        askIfNeeded -> requestApproval(name.packageName)
                        else -> status.text = "Not approved in Curbox"
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val access = Button(this).apply {
            text = "Allow notification access"
            setOnClickListener {
                startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        val minutes = EditText(this).apply {
            hint = "Study minutes per unlock"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.getInt("minutes", 120).toString())
        }
        val group = EditText(this).apply {
            hint = "Curbox focus group (blank = off)"
            setText(prefs.getString("group", ""))
        }
        status = TextView(this)
        val save = Button(this).apply {
            text = "Save and register"
            setOnClickListener {
                val mins = minutes.text.toString().toIntOrNull()?.coerceIn(1, 1440) ?: 120
                minutes.setText(mins.toString())
                prefs.edit().putInt("minutes", mins)
                    .putString("group", group.text.toString().trim()).apply()
                askIfNeeded = true
                register()
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(48, 48, 48, 48)
            addView(access); addView(minutes); addView(group); addView(save); addView(status)
        })
    }

    private fun register() {
        unbind()
        // Prefer the release build if both release and debug Curbox are installed.
        val pkg = packageManager.queryIntentServices(Intent(BIND_ACTION), 0)
            .map { it.serviceInfo.packageName }
            .minByOrNull { it.length }
        if (pkg == null) {
            status.text = "Curbox not found"
            return
        }
        prefs.edit().putString("curbox", pkg).apply()
        status.text = "Connecting…"
        bound = bindService(Intent(BIND_ACTION).setPackage(pkg), connection, Context.BIND_AUTO_CREATE)
        if (!bound) status.text = "Could not bind to Curbox"
    }

    // Must be started for a result, or Curbox cannot tell who is asking.
    private fun requestApproval(pkg: String) {
        askIfNeeded = false
        status.text = "Waiting for approval in Curbox…"
        try {
            startActivityForResult(Intent(PERMISSION_ACTION).setPackage(pkg), REQUEST_APPROVAL)
        } catch (e: ActivityNotFoundException) {
            status.text = "Could not open the Curbox approval screen"
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_APPROVAL) return
        if (resultCode == RESULT_OK) register() else status.text = "Not approved in Curbox"
    }

    private fun unbind() {
        if (bound) unbindService(connection)
        bound = false
    }

    override fun onDestroy() {
        unbind()
        super.onDestroy()
    }
}
