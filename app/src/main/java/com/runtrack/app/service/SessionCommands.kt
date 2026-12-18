package com.runtrack.app.service

/** Main-thread commands from both the notification and the Run screen. */
internal class SessionCommands {
    var starting = false
    var closing = false
    private val pending = mutableListOf<String>()

    fun defer(action: String): Boolean {
        if (closing) return true
        if (!starting) return false
        pending.add(action)
        return true
    }

    fun ready(execute: (String) -> Unit) {
        starting = false
        val queued = pending.toList()
        pending.clear()
        for (action in queued) {
            if (closing) break
            execute(action)
        }
    }

    fun reset() {
        starting = false
        closing = false
        pending.clear()
    }
}
