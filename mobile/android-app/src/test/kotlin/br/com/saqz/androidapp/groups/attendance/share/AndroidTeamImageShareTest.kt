package br.com.saqz.androidapp.groups.attendance.share

import android.app.Application
import android.content.Intent
import android.net.Uri
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceShareResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AndroidTeamImageShareTest {
    @Test
    fun chooserReceivesTheOriginalJpegWithReadPermissionAndCaption() {
        val app = RuntimeEnvironment.getApplication()
        val bytes = byteArrayOf(-1, -40, 23, 19, -1, -39)
        var result: NativeAttendanceShareResult? = null
        AndroidAttendanceShareAdapter(app).shareJpeg(bytes, "saqz-times.jpg", "Times divididos!") { result = it }
        assertEquals(NativeAttendanceShareResult.Success, result)
        val chooser = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = requireNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/jpeg", send.type)
        assertEquals("Times divididos!", send.getStringExtra(Intent.EXTRA_TEXT))
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val uri = requireNotNull(send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("content", uri.scheme)
        assertArrayEquals(bytes, app.contentResolver.openInputStream(uri)?.use { it.readBytes() })
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun emptyImageNeverOpensTheChooser() {
        val app = RuntimeEnvironment.getApplication()
        var result: NativeAttendanceShareResult? = null
        AndroidAttendanceShareAdapter(app).shareJpeg(byteArrayOf(), "saqz-times.jpg", "Times divididos!") { result = it }
        assertEquals(NativeAttendanceShareResult.Failure, result)
        assertNull(shadowOf(app).nextStartedActivity)
    }
}
