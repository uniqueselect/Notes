package com.unique.select.notes.attachments

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AttachmentStorageTest {
    @Test fun legacyPlainAttachmentsAreEncryptedWhenFirstRead() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(context.filesDir, "attachments").apply { mkdirs() }
        val plain = "legacy-image-payload".toByteArray()
        val legacy = File(directory, "legacy-test.jpg").apply { writeBytes(plain) }
        assertArrayEquals(plain, requireNotNull(AttachmentStorage.readPlainBytes(legacy.absolutePath)))
        assertFalse(legacy.readBytes().contentEquals(plain))
        legacy.delete()
    }

    @Test fun attachmentsAreEncryptedAtRestAndReadableByTheApp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val plain = "private-image-payload-for-encryption-test".toByteArray()
        val path = AttachmentStorage.saveEncryptedBytes(context, plain, "test")
        val stored = File(path).readBytes()
        assertFalse(stored.toString(Charsets.UTF_8).contains("private-image-payload"))
        assertArrayEquals(plain, requireNotNull(AttachmentStorage.readPlainBytes(path)))
        File(path).delete()
    }

    @Test fun largeAttachmentCanBeDecryptedDirectlyToFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val plain = ByteArray(2 * 1024 * 1024) { (it % 251).toByte() }
        val path = AttachmentStorage.saveEncryptedBytes(context, plain, "stream-test")
        val destination = File(context.cacheDir, "stream-test-output.bin")
        AttachmentStorage.copyPlainTo(path, destination)
        assertArrayEquals(plain, destination.readBytes())
        File(path).delete()
        destination.delete()
    }

}
