package org.vaachak.reader.study

internal enum class ConfirmationTouch { FORWARD, CANCEL, BLOCK }

/** A rejected touch stream stays rejected until a new DOWN, even if the overlay disappears. */
internal class ConfirmationTouchGate {
    private var forwarding = false
    private var blocked = false

    fun next(starts: Boolean, ends: Boolean, obscured: Boolean): ConfirmationTouch {
        if (starts) {
            forwarding = false
            blocked = false
        }
        return when {
            blocked -> ConfirmationTouch.BLOCK
            obscured -> {
                val result = if (forwarding) ConfirmationTouch.CANCEL else ConfirmationTouch.BLOCK
                forwarding = false
                blocked = true
                result
            }
            else -> {
                if (starts) forwarding = true
                if (ends) forwarding = false
                ConfirmationTouch.FORWARD
            }
        }
    }
}
