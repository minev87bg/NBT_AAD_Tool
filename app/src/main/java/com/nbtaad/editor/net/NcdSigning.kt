package com.nbtaad.editor.net

import java.math.BigInteger
import java.security.MessageDigest

/**
 * The coding signature the NBT EVO head unit (CAFD `00001EF6`) re-checks at **every boot**: raw
 * RSA, exponent e=3, no padding, over an MD5 digest of datagroups `0x3000`-`0x300F`, stored in
 * datagroup `0x3010`. Edit a datagroup without recomputing this and the change reverts on reboot —
 * this is the one thing that makes a coding write durable.
 */
object NcdSigning {
    val CONTENT_DATAGROUPS: List<Int> = (0x3000..0x300F).toList()
    const val SIGNATURE_DATAGROUP: Int = 0x3010

    // Вграден NCD ключ за NBT-Evo (BTLD 00001FFD), RSA-1024, e=3
    private const val DEFAULT_MODULUS_HEX =
        "b918f3d4fa6d0ff536649a8c2dab8152e3c4b4984218980ab427a3ae9bfa4792" +
        "40a8b98fc5d4390d9cc1491af2d672acfe2437087a0998c39ff9ecabd53eb4fb" +
        "c406975e689ccdd61cf62e83bdfb2891eae84be62b6482c4015de9c67a39797a" +
        "93827ef172244b60f97d9f5abd6c6ebc8dd5be71a93acc82b75d34ddd0d72325"

    private const val DEFAULT_PRIVATE_EXPONENT_HEX =
        "7b65f7e3519e0aa3799867081e725637428323102c10655c781a6d1f12a6da61" +
        "80707bb52e8d7b5e6880db674c8ef71dfec2cf5afc0665d7bffbf31d38d478a6" +
        "b38fb7ae5eac4adf49e0fb87f1a7022dbf712024f9910d0e7a530c608103497a" +
        "079024f60cfce3997caa396a975ef88592e1b2c12d3e3f1e605e8dc35d0a1e73"

    val DEFAULT_KEY: Key = Key(DEFAULT_MODULUS_HEX, DEFAULT_PRIVATE_EXPONENT_HEX, 3)

    class Key(modulusHex: String, privateExponentHex: String?, publicExponent: Int = 3) {
        val modulus: BigInteger = BigInteger(modulusHex, 16)
        val privateExponent: BigInteger? = privateExponentHex?.let { BigInteger(it, 16) }
        val publicExponent: BigInteger = BigInteger.valueOf(publicExponent.toLong())
        /** Modulus size in bytes, same rounding the toolkit uses: `(bitLength + 7) / 8`. */
        val nBytes: Int = (modulus.bitLength() + 7) / 8
    }

    /** MD5 over the content datagroups' raw pages, concatenated in ascending order — no separators. */
    fun contentDigest(mem: Map<Int, Int>): ByteArray {
        val pages = Ncd.pages(mem, CONTENT_DATAGROUPS)
        val content = java.io.ByteArrayOutputStream()
        for (dg in CONTENT_DATAGROUPS) pages[dg]?.let { content.write(it) }
        return MessageDigest.getInstance("MD5").digest(content.toByteArray())
    }

    /** Signs a digest with the private exponent. Needs [Key.privateExponent]. */
    fun signDigest(digest: ByteArray, key: Key = DEFAULT_KEY): ByteArray {
        val d = key.privateExponent ?: error("this key has no private exponent (public-only key?)")
        val m = RsaE3.leToBigInt(digest)
        val s = m.modPow(d, key.modulus)
        return RsaE3.wordSwap(RsaE3.bigIntToLe(s, key.nBytes))
    }

    /** The signature datagroup's payload: big-endian 32-bit word count, then the signature bytes. */
    fun signaturePage(sig: ByteArray, key: Key = DEFAULT_KEY): ByteArray {
        val wordCount = key.nBytes / 4
        val prefix = byteArrayOf(
            (wordCount ushr 24).toByte(), (wordCount ushr 16).toByte(),
            (wordCount ushr 8).toByte(), wordCount.toByte(),
        )
        return prefix + sig
    }

    /** Edits [mem]'s signature datagroup to match its current coding content. Call after any byte edit. */
    fun resign(mem: MutableMap<Int, Int>, key: Key = DEFAULT_KEY): ByteArray {
        val sig = signDigest(contentDigest(mem), key)
        val page = signaturePage(sig, key)
        for (i in page.indices) mem[(SIGNATURE_DATAGROUP shl 8) or i] = page[i].toInt() and 0xFF
        return sig
    }

    /**
     * Reproduces the ECU's own CheckCodingSignature math — needs only the public modulus, so this
     * works even on a key recovered with no private exponent. Fails closed on any shape mismatch.
     */
    fun verify(mem: Map<Int, Int>, key: Key = DEFAULT_KEY): Boolean {
        val digest = contentDigest(mem)
        val sigPage = Ncd.pages(mem, listOf(SIGNATURE_DATAGROUP))[SIGNATURE_DATAGROUP] ?: return false
        if (sigPage.size < 4 + key.nBytes) return false
        val sig = sigPage.copyOfRange(4, 4 + key.nBytes)
        val d = RsaE3.leToBigInt(RsaE3.wordSwap(sig)).modPow(key.publicExponent, key.modulus)
        if (d.bitLength() > 8 * digest.size) return false
        val recovered = RsaE3.bigIntToLe(d, digest.size)
        return recovered.contentEquals(digest)
    }
}
