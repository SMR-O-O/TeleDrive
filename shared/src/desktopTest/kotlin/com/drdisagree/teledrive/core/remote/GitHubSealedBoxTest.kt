package com.drdisagree.teledrive.core.remote

import com.drdisagree.teledrive.data.repository.RemoteDownloadRepositoryImpl
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class GitHubSealedBoxTest {

    @Test
    fun x25519MatchesRfc7748Section6_1() {
        val aliceSk = hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val basePoint = ByteArray(32).apply { this[0] = 9 }
        val expectedAlicePk = "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"
        assertEquals(expectedAlicePk, GitHubSealedBox.x25519(aliceSk, basePoint).toHex())

        val bobPk = hex("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
        val expectedShared = "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742"
        assertEquals(expectedShared, GitHubSealedBox.x25519(aliceSk, bobPk).toHex())
    }

    @Test
    fun blake2bMatchesDigestSize24() {
        val digest = GitHubSealedBox.blake2b("abc".toByteArray(Charsets.UTF_8), outLen = 24)
        assertEquals("56a17e38cc371a46b12c32f18e0c61de2a84e9c2555b114e", digest.toHex())
    }

    @Test
    fun secretBoxMatchesNaclOfficialVector() {
        // Official NaCl crypto_secretbox test vector (key = 1b275564..., nonce = 69696ee9...)
        val key = hex("1b27556473e985d462cd51197a9a46c76009549eac6474f206c4ee0844f68389")
        val nonce = hex("69696ee955b62b73cd62bda875fc73d68219e0036b7a0b37")
        val plaintext = hex(
            "be075fc53c81f2d5cf141316ebeb0c7b5228c52a4c62cbd44b66849b64244ffce5ecbaaf33bd751a1ac728d45e6c61296cdc3c01233561f41db66cce314adb310e3be8250c46f06dceea3a7fa1348057e2f6556ad6b1318a024a838f21af1fde048977eb48f59ffd4924ca1c60902e52f0a089bc76897040e082f937763848645e0705"
        )
        val expected =
            "f3ffc7703f9400e52a7dfb4b3d3305d98e993b9f48681273c29650ba32fc76ce48332ea7164d96a4476fb8c531a1186ac0dfc17c98dce87b4da7f011ec48c97271d2c20f9b928fe2270d6fb863d51738b48eeee314a7cc8ab932164548e526ae90224368517acfeabd6bb3732bc0e9da99832b61ca01b6de56244a9e88d5f9b37973f622a43d14a6599b1f654cb45a74e355a5"
        assertEquals(expected, GitHubSealedBox.secretBox(plaintext, nonce, key).toHex())
    }

    @Test
    fun sealBytesMatchesIndependentReferenceVector() {
        val recipientPk = hex("07a37cbc142093c8b755dc1b10e86cb426374ad16aa853ed0bdfc0b2b86d1c7c")
        val ephemeralSk = hex("2122232425262728292a2b2c2d2e2f303132333435363738393a3b3c3d3e3f40")
        val plaintext = "hello-github-actions-secret".toByteArray(Charsets.UTF_8)
        val expected =
            "5869aff450549732cbaaed5e5df9b30a6da31cb0e5742bad5ad4a1a768f1a67b2d0bc2e1ad4e174261cb46c595cee1c12abdf267ef732b1e1cbc8f8f01aca73f3c4af84dc76743a6b5c1a0"
        assertEquals(expected, GitHubSealedBox.sealBytes(plaintext, recipientPk, ephemeralSk).toHex())
    }

    @Test
    fun normalizeRcloneConfigEncodesRawIniAndTrimsExistingBase64() {
        val rawIni = "[gdrive]\ntype = drive\nscope = drive\n"
        val encoded = RemoteDownloadRepositoryImpl.normalizeRcloneConfig(rawIni)
        assertEquals(
            rawIni.trim(),
            Base64.getDecoder().decode(encoded).toString(Charsets.UTF_8)
        )

        val alreadyBase64 = "W2dkcml2ZV0K\n  dHlwZSA9IGRyaXZl"
        assertEquals(
            "W2dkcml2ZV0KdHlwZSA9IGRyaXZl",
            RemoteDownloadRepositoryImpl.normalizeRcloneConfig(alreadyBase64)
        )
    }

    private fun hex(s: String): ByteArray = ByteArray(s.length / 2) { i ->
        s.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
