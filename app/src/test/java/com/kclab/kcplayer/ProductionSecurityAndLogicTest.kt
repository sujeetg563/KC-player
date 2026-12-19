package com.kclab.kcplayer

import com.kclab.kcplayer.downloader.ProMediaParser
import com.kclab.kcplayer.player.ZipMediaStreamServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProductionSecurityAndLogicTest {

    @Test
    fun zipServer_entryChainValidation_blocksTraversalAndExcessiveDepth() {
        assertTrue(ZipMediaStreamServer.isSafeEntryChain("movies/clip.mp4"))
        assertTrue(ZipMediaStreamServer.isSafeEntryChain("inner.zip!/clip.mp4"))
        assertTrue(ZipMediaStreamServer.isSafeEntryChain("a.zip!/b.zip!/c.zip!/clip.mp4"))

        assertFalse(ZipMediaStreamServer.isSafeEntryChain(""))
        assertFalse(ZipMediaStreamServer.isSafeEntryChain("   "))
        assertFalse(ZipMediaStreamServer.isSafeEntryChain("../secret.mp4"))
        assertFalse(ZipMediaStreamServer.isSafeEntryChain("folder/../../etc/passwd"))
        assertFalse(ZipMediaStreamServer.isSafeEntryChain("folder\\..\\secret.mp4"))
        assertFalse(ZipMediaStreamServer.isSafeEntryChain("inner.zip!/../escape.mp4"))
        assertFalse(ZipMediaStreamServer.isSafeEntryChain("a.zip!/b.zip!/c.zip!/d.zip!/too_deep.mp4"))
    }

    @Test
    fun zipServer_protectedPaths_blockedForAppInternalData() {
        assertTrue(ZipMediaStreamServer.isProtectedAppInternalPath("/data/user/0/com.kclab.kcplayer/shared_prefs/auth.xml"))
        assertTrue(ZipMediaStreamServer.isProtectedAppInternalPath("/data/data/com.kclab.kcplayer/databases/kc.db"))
        assertTrue(ZipMediaStreamServer.isProtectedAppInternalPath("/data/user/0/com.kclab.kcplayer/files/video_lock_headers/a.bin"))
        assertTrue(ZipMediaStreamServer.isProtectedAppInternalPath("/data/user/0/com.kclab.kcplayer/files/self_destruct/b.kcenc"))
        assertTrue(ZipMediaStreamServer.isProtectedAppInternalPath("/data/user/0/com.kclab.kcplayer/no_backup/secret"))

        assertFalse(ZipMediaStreamServer.isProtectedAppInternalPath("/storage/emulated/0/Download/collection.zip"))
    }

    @Test
    fun zipServer_tokenAndArchiveAllowlist_enforced() {
        assertFalse(ZipMediaStreamServer.isValidRequestToken(null))
        assertFalse(ZipMediaStreamServer.isValidRequestToken(""))
        assertFalse(ZipMediaStreamServer.isValidRequestToken("forged-token-value"))

        val tempZip = File.createTempFile("kc_allowed_test_", ".zip")
        val unregisteredZip = File.createTempFile("kc_unregistered_test_", ".zip")
        try {
            assertFalse(ZipMediaStreamServer.isAllowedArchiveFile(unregisteredZip))
            val registered = ZipMediaStreamServer.registerAllowedArchive(tempZip)
            assertNotNull(registered)
            assertTrue(ZipMediaStreamServer.isAllowedArchiveFile(tempZip))
            assertFalse(ZipMediaStreamServer.isAllowedArchiveFile(unregisteredZip))
        } finally {
            tempZip.delete()
            unregisteredZip.delete()
        }
    }

    @Test
    fun proMediaParser_sanitizeFileName_removesUnsafeCharacters() {
        val cleaned = ProMediaParser.sanitizeFileName("../../evil/name:with*bad?chars\r\n.mp4")
        assertFalse(cleaned.contains("/"))
        assertFalse(cleaned.contains("\\"))
        assertFalse(cleaned.contains("\r"))
        assertFalse(cleaned.contains("\n"))
        assertFalse(cleaned.contains("*"))
        assertFalse(cleaned.contains("?"))
        assertTrue(cleaned.isNotBlank())

        assertEquals("KC_Media", ProMediaParser.sanitizeFileName("   ///   "))
    }

    @Test
    fun youtubeExtractor_normalizeUrl_rejectsNonHttpSchemes() {
        assertEquals("", com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("file:///etc/passwd"))
        assertEquals("", com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("content://media/external/video/1"))
        assertEquals("", com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("javascript:alert(1)"))
        assertEquals("", com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("data:text/html,<h1>x</h1>"))
        assertEquals("", com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("ftp://example.com/file.mp4"))
        assertEquals("", com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("not a url at all"))

        assertEquals(
            "https://youtu.be/abc123",
            com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("Watch this https://youtu.be/abc123")
        )
        assertEquals(
            "https://youtube.com/watch?v=12345",
            com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl("youtube.com/watch?v=12345")
        )
    }

    @Test
    fun cloudAndBackup_originMatching_preventsLookalikeDomainTokenLeak() {
        val headersByKey = mapOf(
            "https://mycloud.com:443" to mapOf("Authorization" to "Basic secret"),
            "https://www.googleapis.com:443/drive/" to mapOf("Authorization" to "Bearer gdrive")
        )

        assertEquals(
            "Basic secret",
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("https://mycloud.com/videos/clip.mp4", headersByKey)["Authorization"]
        )
        assertEquals(
            "Basic secret",
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("https://MYCLOUD.COM:443/videos/clip.mp4", headersByKey)["Authorization"]
        )
        assertTrue(
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("https://mycloud.com.attacker.net/videos/clip.mp4", headersByKey).isEmpty()
        )
        assertTrue(
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("http://mycloud.com/videos/clip.mp4", headersByKey).isEmpty()
        )
        assertTrue(
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("https://mycloud.com:8443/videos/clip.mp4", headersByKey).isEmpty()
        )
        assertEquals(
            "Bearer gdrive",
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("https://www.googleapis.com/drive/v3/files/123", headersByKey)["Authorization"]
        )
        assertTrue(
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("https://www.googleapis.com/other/v1/info", headersByKey).isEmpty()
        )
        assertTrue(
            com.kclab.kcplayer.util.CloudAndBackupManager
                .matchOriginHeaders("https://www.googleapis.com.evil.com/drive/v3/files", headersByKey).isEmpty()
        )
    }

    @Test
    fun cloudAndBackup_backupKeyFilter_blocksSensitiveKeys() {
        assertFalse(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("private_vault_pin"))
        assertFalse(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("custom_update_apk_url"))
        assertFalse(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("cloud_accounts_json_v1"))
        assertFalse(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("cloud_indexed_media_v1"))
        assertFalse(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("user_auth_token"))
        assertFalse(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("vault_secret_salt"))

        assertTrue(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("themeMode"))
        assertTrue(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("accentColor"))
        assertTrue(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("videoViewMode"))
        assertTrue(com.kclab.kcplayer.util.CloudAndBackupManager.isSafeBackupPrefKey("subtitleFontSize"))
    }

    @Test
    fun fileTools_sanitizeRenamePrefix_blocksTraversal() {
        val cleaned = com.kclab.kcplayer.util.FileToolsHelper.sanitizeRenamePrefix("../../evil/clip:name*?\"<>|")
        assertFalse(cleaned.contains("/"))
        assertFalse(cleaned.contains("\\"))
        assertFalse(cleaned.contains(".."))
        assertTrue(cleaned.isNotBlank())
        assertEquals("KC_Media", com.kclab.kcplayer.util.FileToolsHelper.sanitizeRenamePrefix("///...///"))
    }
}
