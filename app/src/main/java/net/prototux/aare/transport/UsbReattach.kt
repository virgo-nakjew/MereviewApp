package net.prototux.aare.transport

import android.hardware.usb.UsbAccessory

/**
 * Compares USB accessories without UsbAccessory.equals(), which may read the serial number.
 * Android can revoke USB permission as soon as an accessory disconnects, making that read throw
 * SecurityException while the service is trying to recover from the disconnect.
 */
internal object UsbReattach {
    data class Id(
        val manufacturer: String?,
        val model: String?,
        val description: String?,
        val version: String?,
        val uri: String?,
    )

    fun id(accessory: UsbAccessory) = Id(
        accessory.manufacturer,
        accessory.model,
        accessory.description,
        accessory.version,
        accessory.uri,
    )

    fun same(first: UsbAccessory?, second: UsbAccessory?): Boolean =
        first != null && second != null && id(first) == id(second)

    enum class Step { WAIT, OPEN, ASK, GIVE_UP }

    fun next(present: Boolean, permitted: Boolean, elapsedMs: Long): Step = when {
        present && permitted -> Step.OPEN
        present && elapsedMs >= ASK_AFTER_MS -> Step.ASK
        elapsedMs >= GIVE_UP_MS -> Step.GIVE_UP
        else -> Step.WAIT
    }

    const val FIRST_LOOK_MS = 1_500L
    const val LOOK_EVERY_MS = 500L
    const val ASK_AFTER_MS = 5_000L
    const val GIVE_UP_MS = 10_000L
}
