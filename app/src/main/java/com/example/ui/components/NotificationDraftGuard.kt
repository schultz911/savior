package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf

// Multiple sheets can overlap. Track their lifetime without copying draft contents or secrets.
internal class NotificationDraftGuard {
    private val forms = mutableMapOf<Any, () -> Unit>()
    val dirtyForms get() = forms.size
    fun register(key: Any, discard: () -> Unit) { forms[key] = discard }
    fun unregister(key: Any) { forms.remove(key) }
    fun discard() = forms.values.toList().forEach { it() }
}

internal val LocalNotificationDraftGuard = staticCompositionLocalOf<NotificationDraftGuard?> { null }

@Composable
internal fun ProtectNotificationDraft(changed: Boolean, discard: () -> Unit = {}) {
    val guard = LocalNotificationDraftGuard.current ?: return
    if (changed) {
        DisposableEffect(guard, discard) {
            val key = Any()
            guard.register(key, discard)
            onDispose { guard.unregister(key) }
        }
    }
}
