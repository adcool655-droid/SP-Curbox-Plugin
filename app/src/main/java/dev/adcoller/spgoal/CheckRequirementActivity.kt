package dev.adcoller.spgoal

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class CheckRequirementActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED) // locked unless proven otherwise

        val prefs = getSharedPreferences("config", MODE_PRIVATE)
        val requestId = intent.getStringExtra("request_id")
        // Exported activity: only answer the Curbox we registered with.
        if (callingPackage == null || callingPackage != prefs.getString("curbox", null) ||
            intent.action != "neth.iecal.curbox.api.CHECK_UNLOCK_CONDITION" ||
            intent.getStringExtra("condition_id") != CONDITION_ID ||
            requestId.isNullOrEmpty()
        ) {
            finish()
            return
        }

        val date = java.time.LocalDate.now().toString()
        val cost = prefs.getInt("minutes", 120) * 60_000L
        val used = if (prefs.getString("usedDay", null) == date) prefs.getLong("usedMs", 0) else 0L
        val available = Credit.trackedMs(this) - used
        val message = if (available >= cost &&
            prefs.edit().putString("usedDay", date).putLong("usedMs", used + cost).commit()
        ) {
            setResult(RESULT_OK, Intent().putExtra("request_id", requestId))
            "Unlocked. ${(available - cost) / 60_000} study min left"
        } else {
            "Study ${(cost - available + 59_999) / 60_000} more min"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
