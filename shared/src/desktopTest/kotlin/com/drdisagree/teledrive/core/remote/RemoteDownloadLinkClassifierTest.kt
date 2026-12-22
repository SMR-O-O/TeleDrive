package com.drdisagree.teledrive.core.remote

import com.drdisagree.teledrive.domain.model.RemoteDownloader
import com.drdisagree.teledrive.domain.model.RemoteLinkKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteDownloadLinkClassifierTest {

    @Test
    fun classifiesMagnetLinks() {
        val magnet = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=Ubuntu"
        assertEquals(RemoteLinkKind.MAGNET, RemoteDownloadLinkClassifier.classify(magnet))
        assertEquals(RemoteDownloader.ARIA2, RemoteDownloadLinkClassifier.suggestedDownloader(magnet))
        assertTrue(RemoteDownloadLinkClassifier.isValid(magnet))
    }

    @Test
    fun classifiesTorrentUrlsIgnoringQueryParams() {
        val url = "https://example.org/releases/distro.torrent?token=abc"
        assertEquals(RemoteLinkKind.TORRENT, RemoteDownloadLinkClassifier.classify(url))
        assertEquals(RemoteDownloader.ARIA2, RemoteDownloadLinkClassifier.suggestedDownloader(url))
    }

    @Test
    fun classifiesKnownMediaSitesAndSubdomains() {
        val samples = listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://m.tiktok.com/@user/video/12345",
            "https://x.com/user/status/999",
            "https://vimeo.com/12345678"
        )
        samples.forEach { url ->
            assertEquals("Expected MEDIA for $url", RemoteLinkKind.MEDIA, RemoteDownloadLinkClassifier.classify(url))
            assertEquals(RemoteDownloader.YT_DLP, RemoteDownloadLinkClassifier.suggestedDownloader(url))
        }
    }

    @Test
    fun classifiesDirectHttpAndFtpUrls() {
        val direct = listOf(
            "https://releases.ubuntu.com/24.04/ubuntu-24.04-desktop-amd64.iso",
            "http://example.com/archive.tar.gz",
            "ftp://mirror.example.org/pub/file.zip"
        )
        direct.forEach { url ->
            assertEquals(RemoteLinkKind.DIRECT, RemoteDownloadLinkClassifier.classify(url))
            assertEquals(RemoteDownloader.ARIA2, RemoteDownloadLinkClassifier.suggestedDownloader(url))
        }
    }

    @Test
    fun rejectsBlankAndUnsupportedSchemes() {
        val invalid = listOf("", "   ", "not a url", "file:///etc/passwd", "magnet:", "https://")
        invalid.forEach { url ->
            assertEquals("Expected INVALID for '$url'", RemoteLinkKind.INVALID, RemoteDownloadLinkClassifier.classify(url))
            assertFalse(RemoteDownloadLinkClassifier.isValid(url))
        }
    }
}
