@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package br.com.saqz.webapp.notifications

import br.com.saqz.groups.domain.communication.NativeNotificationPort
import br.com.saqz.groups.domain.communication.NotificationDevice
import br.com.saqz.groups.domain.communication.NotificationPermission
import br.com.saqz.groups.domain.communication.NotificationPromptMemory
import br.com.saqz.groups.domain.communication.NotificationSubscription
import br.com.saqz.webapp.interop.WebStorage

internal class WebNotificationPort : NativeNotificationPort {
    private var changed: (() -> Unit)? = null

    override fun permission(done: (NotificationPermission) -> Unit) {
        done(when (jsPermission()) {
            "default" -> NotificationPermission.NotAsked
            "granted" -> NotificationPermission.Granted
            "denied" -> NotificationPermission.Denied
            else -> NotificationPermission.Unsupported
        })
    }

    override fun requestPermission(done: (NotificationPermission) -> Unit) = jsRequest {
        permission(done)
        changed?.invoke()
    }

    override fun promptMemory(done: (NotificationPromptMemory) -> Unit) {
        val parts = WebStorage.read("saqz-push-prompt")?.split(':')
        done(NotificationPromptMemory(parts?.firstOrNull()?.toIntOrNull() ?: 0, parts?.getOrNull(1)?.toLongOrNull() ?: 0))
    }

    override fun savePromptMemory(memory: NotificationPromptMemory) {
        WebStorage.write("saqz-push-prompt", "${memory.declined}:${memory.lastDeclinedAtMillis}")
    }

    override fun device(done: (NotificationDevice?) -> Unit) = jsDevice { id, token ->
        done(if (id.isEmpty() || token.isEmpty()) null else NotificationDevice(id, token, "WEB"))
    }

    override fun clear(done: (Boolean) -> Unit) = jsClear(done)
    override fun dismissAll() = jsDismiss("")
    override fun dismissAttendance(gameId: String) = jsDismiss(gameId)
    override fun openSettings() = jsHelp()
    override fun observe(changed: () -> Unit): NotificationSubscription {
        this.changed = changed
        return NotificationSubscription { this.changed = null }
    }
}

@JsFun("() => window.saqzBridge.pushPermission()")
private external fun jsPermission(): String

@JsFun("(done) => window.saqzBridge.requestPush(done)")
private external fun jsRequest(done: () -> Unit)

@JsFun("(done) => window.saqzBridge.pushDevice(done)")
private external fun jsDevice(done: (String, String) -> Unit)

@JsFun("(done) => window.saqzBridge.clearPush(done)")
private external fun jsClear(done: (Boolean) -> Unit)

@JsFun("(gameId) => window.saqzBridge.dismissPush(gameId)")
private external fun jsDismiss(gameId: String)

@JsFun("() => window.saqzBridge.pushHelp()")
private external fun jsHelp()
