package com.drdisagree.teledrive.core.remote

import java.math.BigInteger
import java.security.SecureRandom
import java.util.Base64

/**
 * Pure-JVM implementation of libsodium's `crypto_box_seal` (X25519 + BLAKE2b-24 nonce +
 * XSalsa20-Poly1305) used by the GitHub Actions Secrets REST API.
 *
 * Avoids platform-specific native libraries so Android (API 26+) and Desktop targets share the
 * exact same code.
 */
object GitHubSealedBox {

    private val P_25519: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val A24: BigInteger = BigInteger.valueOf(121665)
    private val P_1305: BigInteger = BigInteger.ONE.shiftLeft(130).subtract(BigInteger.valueOf(5))
    private val BASE_POINT_U = ByteArray(32).apply { this[0] = 9 }
    private val HSALSA_ZERO_NONCE = ByteArray(16)
    private val SIGMA = intArrayOf(0x61707865, 0x3320646e, 0x79622d32, 0x6b206574) // "expand 32-byte k"
    private val BLAKE2B_IV = longArrayOf(
        0x6a09e667f3bcc908L, -0x4498517a7b3558c5L, 0x3c6ef372fe94f82bL, -0x5ab00ac5a0e2c90fL,
        0x510e527fade682d1L, -0x64fa9773d4c193e1L, 0x1f83d9abfb41bd6bL, 0x5be0cd19137e2179L
    )
    private val BLAKE2B_SIGMA = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
        intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
        intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
        intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
        intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
        intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
        intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
        intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
        intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
        intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0),
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
        intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3)
    )

    private val random = SecureRandom()

    fun seal(plaintext: String, recipientPublicKeyBase64: String): String {
        val recipientPublicKey = Base64.getDecoder().decode(recipientPublicKeyBase64.trim())
        val ephemeralPrivateKey = ByteArray(32).also(random::nextBytes)
        return Base64.getEncoder().encodeToString(
            sealBytes(plaintext.toByteArray(Charsets.UTF_8), recipientPublicKey, ephemeralPrivateKey)
        )
    }

    internal fun sealBytes(
        plaintext: ByteArray,
        recipientPublicKey: ByteArray,
        ephemeralPrivateKey: ByteArray
    ): ByteArray {
        require(recipientPublicKey.size == 32) { "Recipient public key must be 32 bytes" }
        require(ephemeralPrivateKey.size == 32) { "Ephemeral private key must be 32 bytes" }

        val ephemeralPublicKey = x25519(ephemeralPrivateKey, BASE_POINT_U)
        val sharedSecret = x25519(ephemeralPrivateKey, recipientPublicKey)
        val nonce = blake2b(ephemeralPublicKey + recipientPublicKey, outLen = 24)
        val boxKey = hsalsa20(sharedSecret, HSALSA_ZERO_NONCE)
        val boxed = secretBox(plaintext, nonce, boxKey)
        return ephemeralPublicKey + boxed
    }

    /** RFC 7748 X25519 scalar multiplication. */
    internal fun x25519(scalar: ByteArray, uCoord: ByteArray): ByteArray {
        val k = scalar.copyOf()
        k[0] = (k[0].toInt() and 248).toByte()
        k[31] = (k[31].toInt() and 127).toByte()
        k[31] = (k[31].toInt() or 64).toByte()

        val uBytes = uCoord.copyOf()
        uBytes[31] = (uBytes[31].toInt() and 127).toByte()

        val x1 = fromLittleEndian(uBytes).mod(P_25519)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = 0

        for (t in 254 downTo 0) {
            val kt = ((k[t ushr 3].toInt() ushr (t and 7)) and 1)
            swap = swap xor kt
            if (swap != 0) {
                var tmp = x2; x2 = x3; x3 = tmp
                tmp = z2; z2 = z3; z3 = tmp
            }
            swap = kt

            val a = feAdd(x2, z2)
            val aa = feMul(a, a)
            val b = feSub(x2, z2)
            val bb = feMul(b, b)
            val e = feSub(aa, bb)
            val c = feAdd(x3, z3)
            val d = feSub(x3, z3)
            val da = feMul(d, a)
            val cb = feMul(c, b)
            val daPlusCb = feAdd(da, cb)
            val daMinusCb = feSub(da, cb)
            x3 = feMul(daPlusCb, daPlusCb)
            z3 = feMul(x1, feMul(daMinusCb, daMinusCb))
            x2 = feMul(aa, bb)
            z2 = feMul(e, feAdd(aa, feMul(A24, e)))
        }

        if (swap != 0) {
            val tmpX = x2; x2 = x3; x3 = tmpX
            val tmpZ = z2; z2 = z3; z3 = tmpZ
        }

        val result = feMul(x2, z2.modPow(P_25519.subtract(BigInteger.TWO), P_25519))
        return toLittleEndian(result, 32)
    }

    /** Unkeyed BLAKE2b digest (RFC 7693). */
    internal fun blake2b(input: ByteArray, outLen: Int): ByteArray {
        require(outLen in 1..64) { "Invalid BLAKE2b output length: $outLen" }
        val h = BLAKE2B_IV.copyOf()
        h[0] = h[0] xor (0x01010000L or outLen.toLong())

        var offset = 0
        var t0 = 0L
        val block = ByteArray(128)
        while (input.size - offset > 128) {
            System.arraycopy(input, offset, block, 0, 128)
            offset += 128
            t0 += 128L
            blake2bCompress(h, block, t0, last = false)
        }
        val remaining = input.size - offset
        block.fill(0)
        if (remaining > 0) {
            System.arraycopy(input, offset, block, 0, remaining)
        }
        t0 += remaining.toLong()
        blake2bCompress(h, block, t0, last = true)

        val out = ByteArray(outLen)
        for (i in 0 until outLen) {
            out[i] = (h[i ushr 3] ushr (8 * (i and 7))).toByte()
        }
        return out
    }

    private fun blake2bCompress(h: LongArray, block: ByteArray, t0: Long, last: Boolean) {
        val m = LongArray(16) { i -> loadLe64(block, i * 8) }
        val v = LongArray(16)
        System.arraycopy(h, 0, v, 0, 8)
        System.arraycopy(BLAKE2B_IV, 0, v, 8, 8)
        v[12] = v[12] xor t0
        if (last) v[14] = v[14].inv()

        for (r in 0 until 12) {
            val s = BLAKE2B_SIGMA[r]
            g(v, 0, 4, 8, 12, m[s[0]], m[s[1]])
            g(v, 1, 5, 9, 13, m[s[2]], m[s[3]])
            g(v, 2, 6, 10, 14, m[s[4]], m[s[5]])
            g(v, 3, 7, 11, 15, m[s[6]], m[s[7]])
            g(v, 0, 5, 10, 15, m[s[8]], m[s[9]])
            g(v, 1, 6, 11, 12, m[s[10]], m[s[11]])
            g(v, 2, 7, 8, 13, m[s[12]], m[s[13]])
            g(v, 3, 4, 9, 14, m[s[14]], m[s[15]])
        }
        for (i in 0 until 8) {
            h[i] = h[i] xor v[i] xor v[i + 8]
        }
    }

    private fun g(v: LongArray, a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
        v[a] = v[a] + v[b] + x
        v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
        v[c] = v[c] + v[d]
        v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
        v[a] = v[a] + v[b] + y
        v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
        v[c] = v[c] + v[d]
        v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
    }

    /** NaCl `crypto_secretbox` (XSalsa20-Poly1305), returning `tag (16B) || ciphertext`. */
    internal fun secretBox(plaintext: ByteArray, nonce24: ByteArray, key32: ByteArray): ByteArray {
        val subKey = hsalsa20(key32, nonce24.copyOfRange(0, 16))
        val salsaNonce = nonce24.copyOfRange(16, 24)

        val paddedLen = 32 + plaintext.size
        val stream = ByteArray(paddedLen)
        var offset = 0
        var counter = 0L
        while (offset < paddedLen) {
            val block = salsa20Block(subKey, salsaNonce, counter++)
            val take = minOf(64, paddedLen - offset)
            System.arraycopy(block, 0, stream, offset, take)
            offset += take
        }

        val oneTimeKey = stream.copyOfRange(0, 32)
        val ciphertext = ByteArray(plaintext.size) { i ->
            (plaintext[i].toInt() xor stream[32 + i].toInt()).toByte()
        }
        val tag = poly1305(ciphertext, oneTimeKey)
        return tag + ciphertext
    }

    private fun hsalsa20(key32: ByteArray, nonce16: ByteArray): ByteArray {
        val x = IntArray(16)
        x[0] = SIGMA[0]
        x[1] = loadLe32(key32, 0)
        x[2] = loadLe32(key32, 4)
        x[3] = loadLe32(key32, 8)
        x[4] = loadLe32(key32, 12)
        x[5] = SIGMA[1]
        x[6] = loadLe32(nonce16, 0)
        x[7] = loadLe32(nonce16, 4)
        x[8] = loadLe32(nonce16, 8)
        x[9] = loadLe32(nonce16, 12)
        x[10] = SIGMA[2]
        x[11] = loadLe32(key32, 16)
        x[12] = loadLe32(key32, 20)
        x[13] = loadLe32(key32, 24)
        x[14] = loadLe32(key32, 28)
        x[15] = SIGMA[3]

        repeat(10) { salsaDoubleRound(x) }

        val out = ByteArray(32)
        val indices = intArrayOf(0, 5, 10, 15, 6, 7, 8, 9)
        indices.forEachIndexed { idx, stateIdx -> storeLe32(out, idx * 4, x[stateIdx]) }
        return out
    }

    private fun salsa20Block(key32: ByteArray, nonce8: ByteArray, counter: Long): ByteArray {
        val state = IntArray(16)
        state[0] = SIGMA[0]
        state[1] = loadLe32(key32, 0)
        state[2] = loadLe32(key32, 4)
        state[3] = loadLe32(key32, 8)
        state[4] = loadLe32(key32, 12)
        state[5] = SIGMA[1]
        state[6] = loadLe32(nonce8, 0)
        state[7] = loadLe32(nonce8, 4)
        state[8] = counter.toInt()
        state[9] = (counter ushr 32).toInt()
        state[10] = SIGMA[2]
        state[11] = loadLe32(key32, 16)
        state[12] = loadLe32(key32, 20)
        state[13] = loadLe32(key32, 24)
        state[14] = loadLe32(key32, 28)
        state[15] = SIGMA[3]

        val x = state.copyOf()
        repeat(10) { salsaDoubleRound(x) }

        val out = ByteArray(64)
        for (i in 0 until 16) {
            storeLe32(out, i * 4, x[i] + state[i])
        }
        return out
    }

    private fun salsaDoubleRound(x: IntArray) {
        quarterRound(x, 0, 4, 8, 12)
        quarterRound(x, 5, 9, 13, 1)
        quarterRound(x, 10, 14, 2, 6)
        quarterRound(x, 15, 3, 7, 11)
        quarterRound(x, 0, 1, 2, 3)
        quarterRound(x, 5, 6, 7, 4)
        quarterRound(x, 10, 11, 8, 9)
        quarterRound(x, 15, 12, 13, 14)
    }

    private fun quarterRound(x: IntArray, a: Int, b: Int, c: Int, d: Int) {
        x[b] = x[b] xor Integer.rotateLeft(x[a] + x[d], 7)
        x[c] = x[c] xor Integer.rotateLeft(x[b] + x[a], 9)
        x[d] = x[d] xor Integer.rotateLeft(x[c] + x[b], 13)
        x[a] = x[a] xor Integer.rotateLeft(x[d] + x[c], 18)
    }

    /** RFC 8439 / NaCl Poly1305 authenticator. */
    private fun poly1305(message: ByteArray, key32: ByteArray): ByteArray {
        val rBytes = key32.copyOfRange(0, 16)
        rBytes[3] = (rBytes[3].toInt() and 15).toByte()
        rBytes[7] = (rBytes[7].toInt() and 15).toByte()
        rBytes[11] = (rBytes[11].toInt() and 15).toByte()
        rBytes[15] = (rBytes[15].toInt() and 15).toByte()
        rBytes[4] = (rBytes[4].toInt() and 252).toByte()
        rBytes[8] = (rBytes[8].toInt() and 252).toByte()
        rBytes[12] = (rBytes[12].toInt() and 252).toByte()

        val r = fromLittleEndian(rBytes)
        val s = fromLittleEndian(key32.copyOfRange(16, 32))
        var acc = BigInteger.ZERO

        var offset = 0
        while (offset < message.size) {
            val len = minOf(16, message.size - offset)
            val block = ByteArray(len + 1)
            System.arraycopy(message, offset, block, 0, len)
            block[len] = 1
            val n = fromLittleEndian(block)
            acc = acc.add(n).multiply(r).mod(P_1305)
            offset += len
        }
        return toLittleEndian(acc.add(s), 16)
    }

    private fun feAdd(a: BigInteger, b: BigInteger): BigInteger = a.add(b).mod(P_25519)
    private fun feSub(a: BigInteger, b: BigInteger): BigInteger = a.subtract(b).mod(P_25519)
    private fun feMul(a: BigInteger, b: BigInteger): BigInteger = a.multiply(b).mod(P_25519)

    private fun fromLittleEndian(bytes: ByteArray): BigInteger =
        BigInteger(1, bytes.reversedArray())

    private fun toLittleEndian(value: BigInteger, length: Int): ByteArray {
        val bigEndian = value.toByteArray()
        val out = ByteArray(length)
        for (i in 0 until length) {
            val idx = bigEndian.size - 1 - i
            if (idx < 0) break
            out[i] = bigEndian[idx]
        }
        return out
    }

    private fun loadLe32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xff) or
            ((b[off + 1].toInt() and 0xff) shl 8) or
            ((b[off + 2].toInt() and 0xff) shl 16) or
            ((b[off + 3].toInt() and 0xff) shl 24)

    private fun storeLe32(b: ByteArray, off: Int, v: Int) {
        b[off] = v.toByte()
        b[off + 1] = (v ushr 8).toByte()
        b[off + 2] = (v ushr 16).toByte()
        b[off + 3] = (v ushr 24).toByte()
    }

    private fun loadLe64(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xffL) or
            ((b[off + 1].toLong() and 0xffL) shl 8) or
            ((b[off + 2].toLong() and 0xffL) shl 16) or
            ((b[off + 3].toLong() and 0xffL) shl 24) or
            ((b[off + 4].toLong() and 0xffL) shl 32) or
            ((b[off + 5].toLong() and 0xffL) shl 40) or
            ((b[off + 6].toLong() and 0xffL) shl 48) or
            ((b[off + 7].toLong() and 0xffL) shl 56)
}
