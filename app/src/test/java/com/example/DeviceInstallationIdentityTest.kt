package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceInstallationIdentityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists installationId across restarts when environment fingerprint matches`() {
        val storageFile = File(tempFolder.root, "no_backup/identity.json")
        val first = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_1",
            deviceName = "Zebra TC21",
            appPackage = "com.aistudio.kapikluska.kf5f",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_device_1"
        )
        assertFalse(first.cloneRegenerated)
        assertTrue(first.installationId.length in 8..64)

        val second = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_2",
            deviceName = "Zebra TC21",
            appPackage = "com.aistudio.kapikluska.kf5f",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_device_1"
        )
        assertFalse(second.cloneRegenerated)
        assertEquals(first.installationId, second.installationId)
        assertEquals("sess_2", second.sessionId)
    }

    @Test
    fun `regenerates distinct installationId when cloned package cert installTime or androidId changes`() {
        val storageFile = File(tempFolder.root, "no_backup/identity_clone.json")
        val original = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_orig",
            deviceName = "Phone 1",
            appPackage = "com.aistudio.kapikluska.kf5f",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_original"
        )

        val clonedByPackage = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_clone_pkg",
            deviceName = "Phone 1 Clone",
            appPackage = "com.aistudio.kapikluska.kf5f.clone",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_original"
        )
        assertTrue(clonedByPackage.cloneRegenerated)
        assertNotEquals(original.installationId, clonedByPackage.installationId)

        val clonedByCert = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_clone_cert",
            deviceName = "Phone 2",
            appPackage = "com.aistudio.kapikluska.kf5f.clone",
            appVersion = "1.4",
            certSha256 = "bb".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_original"
        )
        assertTrue(clonedByCert.cloneRegenerated)
        assertNotEquals(clonedByPackage.installationId, clonedByCert.installationId)

        val clonedByAndroidId = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_clone_aid",
            deviceName = "Phone 3",
            appPackage = "com.aistudio.kapikluska.kf5f.clone",
            appVersion = "1.4",
            certSha256 = "bb".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_second_device"
        )
        assertTrue(clonedByAndroidId.cloneRegenerated)
        assertNotEquals(clonedByCert.installationId, clonedByAndroidId.installationId)
    }
}
