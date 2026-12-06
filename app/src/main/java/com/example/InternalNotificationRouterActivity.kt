package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.example.security.AppSecurityManager

/**
 * Non-exported trampoline Activity for internal notification PendingIntents.
 * Because android:exported="false" is enforced by the Android OS across process deaths,
 * only Savio₹'s own PendingIntents can launch this activity; it re-signs the intent
 * with the current process's fresh token and forwards it to MainActivity.
 */
class InternalNotificationRouterActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = intent
        val forward = AppSecurityManager.signInternalIntent(
            Intent(this, MainActivity::class.java).apply {
                action = incoming?.action
                incoming?.extras?.let { putExtras(it) }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        )
        startActivity(forward)
        finish()
    }
}
