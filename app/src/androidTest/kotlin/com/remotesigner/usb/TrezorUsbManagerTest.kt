package com.remotesigner.usb

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Test

class TrezorUsbManagerTest {

    /**
     * Android 14+ (target SDK 34+) rejects mutable PendingIntents wrapping
     * implicit intents with IllegalArgumentException. The USB permission
     * intent must be explicit (setPackage) so requesting Trezor permission
     * doesn't crash the app.
     */
    @Test
    fun permissionPendingIntent_isAcceptedByCurrentAndroidVersion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = TrezorUsbManager(context)

        assertNotNull(manager.permissionPendingIntent())
    }
}
