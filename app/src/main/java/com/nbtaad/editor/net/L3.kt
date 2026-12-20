package com.nbtaad.editor.net

import java.math.BigInteger
import java.security.MessageDigest

/**
 * The shared BMW "L3" SecurityAccess handshake: turns a `27 01`/`27 11` requestSeed response into
 * the `27 02`/`27 12` sendKey payload that unlocks a coding write or a flash.
 */
object L3 {
    // Вграден L3 ключ за NBT-Evo (BTLD 00001FFD), RSA-1024, e=3
    private const val DEFAULT_MODULUS_HEX =
        "a7377db232dc7d2075623164169f63f483757727b62a3a55d302aef645995ff2" +
        "27de0736bdb43bbc7135a9d015a8824c4b44e7eb71453bf11f65b9f7befc8941" +
        "3f21e6061dbd4811cdd6284f2bcf1ebdd9651d0582990bdc68c940bbf912280f" +
        "0f9a8072744c6d47ebcdb0d6d404381fb6372c891392f134bb454610a117abbb"

    private const val DEFAULT_PRIVATE_EXPONENT_HEX =
        "6f7a53cc21e8536af8ec20ed646a42a3024e4f6fcec6d18e8cac74a42e663ff6" +
        "c53eaf79d3cd7d284b791be00e7056dd87834547a0d8d2a0bf9926a529fdb0d5" +
        "1627f63d4eb279e1faa034f18db8378355c67afc978f7a1df64aad8971042630" +
        "1f144b6bf29c0c5c8ae1d5bc87b134910bc9f2621fa01dc7ee5b2163971909bb"

    val DEFAULT_KEY: Key = Key(DEFAULT_MODULUS_HEX, DEFAULT_PRIVATE_EXPONENT_HEX, 3)

    class Key(modulusHex: String, privateExponentHex: String, publicExponent: Int = 3) {
        val modulus: BigInteger = BigInteger(modulusHex, 16)
        val privateExponent: BigInteger = BigInteger(privateExponentHex, 16)
        val publicExponent: BigInteger = BigInteger.valueOf(publicExponent.toLong())
        val nBytes: Int = (modulus.bitLength() + 7) / 8
    }

    /**
     * Builds the sendKey payload (the bytes after `27 02`/`27 12`) from the 8-byte seed in the
     * requestSeed response.
     */
    fun signSeed(
        seed: ByteArray,
        key: Key = DEFAULT_KEY,
        btld: Int = 0x00001FFD,
        userId: Int = 0x00000000,
        modLen: Int = key.nBytes,
    ): ByteArray {
        require(seed.size == 8) { "seed must be 8 bytes, got ${seed.size}" }
        val block = ByteArray(16)
        writeBe32(block, 0, userId)
        writeBe32(block, 4, btld)
        seed.copyInto(block, 8)

        val digest = MessageDigest.getInstance("MD5").digest(block)
        val m = RsaE3.leToBigInt(digest)
        val s = m.modPow(key.privateExponent, key.modulus)
        check(s.modPow(key.publicExponent, key.modulus) == m) {
            "L3 signature failed self-verification — this key does not match this BTLD"
        }
        val sig = RsaE3.wordSwap(RsaE3.bigIntToLe(s, modLen))
        val wordCount = modLen / 4
        val prefix = byteArrayOf(
            (wordCount ushr 24).toByte(), (wordCount ushr 16).toByte(),
            (wordCount ushr 8).toByte(), wordCount.toByte(),
        )
        return prefix + sig
    }

    private fun writeBe32(out: ByteArray, at: Int, v: Int) {
        out[at] = (v ushr 24).toByte(); out[at + 1] = (v ushr 16).toByte()
        out[at + 2] = (v ushr 8).toByte(); out[at + 3] = v.toByte()
    }
}
