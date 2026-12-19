package com.kclab.kcplayer

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.kclab.kcplayer.player.ZipMediaStreamServer
import com.kclab.kcplayer.updater.InAppUpdaterManager
import com.kclab.kcplayer.widget.KCPlayerWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KCPlayerRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("KC Player", appName)
  }

  @Test
  fun `widget provider rejects missing or forged action tokens`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertFalse(KCPlayerWidgetProvider.isValidWidgetToken(context, null))
    assertFalse(KCPlayerWidgetProvider.isValidWidgetToken(context, ""))
    assertFalse(KCPlayerWidgetProvider.isValidWidgetToken(context, "spoofed_external_token"))
  }

  @Test
  fun `updater trusts only https github hosts and compares versions accurately`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val updater = InAppUpdaterManager(app)

    assertTrue(updater.isHttpsUrl("https://github.com/org/repo/releases/download/v1.0/app.apk"))
    assertTrue(updater.isTrustedGitHubHost("https://github.com/org/repo/releases/download/v1.0/app.apk"))
    assertTrue(updater.isTrustedGitHubHost("https://objects.githubusercontent.com/github-production-release-asset/app.apk"))
    assertTrue(updater.isTrustedGitHubHost("https://release-assets.githubusercontent.com/app.apk"))

    assertFalse(updater.isHttpsUrl("http://github.com/org/repo/app.apk"))
    assertFalse(updater.isTrustedGitHubHost("https://evil-github.com/app.apk"))
    assertFalse(updater.isTrustedGitHubHost("https://github.com.attacker.net/app.apk"))
    assertFalse(updater.isTrustedGitHubHost("https://example.com/app.apk"))

    assertTrue(updater.isRemoteVersionNewer("v2.0.0", 0, "1.9.9", 10))
    assertTrue(updater.isRemoteVersionNewer("1.2.10", 0, "1.2.2", 10))
    assertFalse(updater.isRemoteVersionNewer("1.2.2", 10, "1.2.2", 10))
    assertTrue(updater.isRemoteVersionNewer("1.2.2", 11, "1.2.2", 10))
    assertFalse(updater.isRemoteVersionNewer("1.1.0", 9, "1.2.0", 10))
  }

  @Test
  fun `zip stream resolver includes valid token and rejects traversal`() {
    val tempZip = File.createTempFile("kc_robo_zip_", ".zip")
    try {
      val validUri = ZipMediaStreamServer.buildZipMediaUri(tempZip.absolutePath, "clips/sample.mp4")
      val httpUrl = ZipMediaStreamServer.resolveToHttpUrl(validUri)
      assertNotNull(httpUrl)
      val parsed = Uri.parse(httpUrl)
      assertEquals("127.0.0.1", parsed.host)
      assertEquals("/zipstream", parsed.path)
      val token = parsed.getQueryParameter("token")
      assertTrue(ZipMediaStreamServer.isValidRequestToken(token))

      val traversalUri = ZipMediaStreamServer.buildZipMediaUri(tempZip.absolutePath, "../../etc/passwd")
      assertNull(ZipMediaStreamServer.resolveToHttpUrl(traversalUri))
    } finally {
      tempZip.delete()
    }
  }
}
