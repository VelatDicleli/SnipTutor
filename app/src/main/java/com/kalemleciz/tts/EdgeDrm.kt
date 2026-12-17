package com.kalemleciz.tts

/**
 * Microsoft Edge TTS Sec-MS-GEC v2 token generator.
 * A line-for-line Kotlin port of edge-tts drm.py — verifiable against reference/test_vectors.txt.
 * The algorithm uses an intentionally obfuscated SHA256 + custom CS64 hash;
 * the constants are non-standard, do not change them!
 */
object EdgeDrm {

    private const val WIN_EPOCH = 11644473600.0
    private const val TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"

    private val SHA256_INITIAL = intArrayOf(
        0x6A09E667, 0xBB67AE85.toInt(), 0x3C6EF372, 0xA54FF53A.toInt(),
        0x510E527F, 0x9B05688C.toInt(), 0x1F83D9AB, 0x5BE0CD19
    )
    private val SHA256_STATE = intArrayOf(
        0xFD9FBEA2.toInt(), 0x91243CE7.toInt(), 0xBE499094.toInt(), 0xCD2E1E0A.toInt(),
        0x6C006F49, 0x04BD35AB, 0xFEB0A7E4.toInt(), 0x03EFFBD2
    )
    private val SHA256_SCHEDULE = intArrayOf(
        0xEB24BF9E.toInt(), 0x1558691F, 0xA0C09EE2.toInt(), 0x0CFA32BA,
        0xA622EE8C.toInt(), 0xD1DD9491.toInt(), 0xC0DD25A0.toInt(), 0xF9E70AB6.toInt(),
        0xF0C31573.toInt(), 0x7058CE4E, 0x7188E606, 0x00E5AB33,
        0xD258B060.toInt(), 0x72766564
    )
    private val K = intArrayOf(
        0x428A2F98, 0x71374491, 0xB5C0FBCF.toInt(), 0xE9B5DBA5.toInt(), 0x3956C25B, 0x59F111F1, 0x923F82A4.toInt(), 0xAB1C5ED5.toInt(),
        0xD807AA98.toInt(), 0x12835B01, 0x243185BE, 0x550C7DC3, 0x72BE5D74, 0x80DEB1FE.toInt(), 0x9BDC06A7.toInt(), 0xC19BF174.toInt(),
        0xE49B69C1.toInt(), 0xEFBE4786.toInt(), 0x0FC19DC6, 0x240CA1CC, 0x2DE92C6F, 0x4A7484AA, 0x5CB0A9DC, 0x76F988DA,
        0x983E5152.toInt(), 0xA831C66D.toInt(), 0xB00327C8.toInt(), 0xBF597FC7.toInt(), 0xC6E00BF3.toInt(), 0xD5A79147.toInt(), 0x06CA6351, 0x14292967,
        0x27B70A85, 0x2E1B2138, 0x4D2C6DFC, 0x53380D13, 0x650A7354, 0x766A0ABB, 0x81C2C92E.toInt(), 0x92722C85.toInt(),
        0xA2BFE8A1.toInt(), 0xA81A664B.toInt(), 0xC24B8B70.toInt(), 0xC76C51A3.toInt(), 0xD192E819.toInt(), 0xD6990624.toInt(), 0xF40E3585.toInt(), 0x106AA070,
        0x19A4C116, 0x1E376C08, 0x2748774C, 0x34B0BCB5, 0x391C0CB3, 0x4ED8AA4A, 0x5B9CCA4F, 0x682E6FF3,
        0x748F82EE, 0x78A5636F, 0x84C87814.toInt(), 0x8CC70208.toInt(), 0x90BEFFFA.toInt(), 0xA4506CEB.toInt(), 0xBEF9A3F7.toInt(), 0xC67178F2.toInt()
    )
    private val SHA256_ADJUSTMENT = 0xC9DC06A7.toInt()
    private val BLOCK_CONSTANTS = IntArray(64) { if (it == 14) SHA256_ADJUSTMENT else K[it] }
    private const val SIGMA0_ADJ = 0x059C0B80
    private const val SIGMA1_ADJ = 0x000B92C0

    private val CS64_COEFF = arrayOf(
        0xE82E91B1.toInt() to 0xB32700D0.toInt(), 0x44DE24C6 to 0x88DFF51D.toInt(),
        0x3BEB65BC to 0x29514038, 0xC89C5933.toInt() to 0xB328CBDF.toInt(),
        0x8D1EC211.toInt() to 0xD405B4D5.toInt(), 0x314EF5D5 to 0x26E55F3C,
        0xE92491B1.toInt() to 0x607801C6, 0xF0A5B9D5.toInt() to 0x82B2C1FB.toInt(),
        0x06064CF3 to 0xFA51A3DA.toInt(), 0xDA79FA60.toInt() to 0x207CC464,
        0xBED20560.toInt() to 0x3C3C74F3, 0x89F9C9F8.toInt() to 0xD2D14B61.toInt(),
        0x35FA38C6 to 0xBB04A2C1.toInt(), 0xCB49E3C6.toInt() to 0xC5626167.toInt()
    )
    private val CS64_FACTOR = 0x82893933.toInt()
    private val CS64_ADJ0 = 0xF2F90B1A.toInt()
    private const val CS64_ADJ1 = 0x0B1A0000

    // ---------------- helpers ----------------

    private fun rol16(v: Int): Int = (v shl 16) or (v ushr 16)

    private fun sigma0(x: Int): Int = (x ushr 7) xor (x shl 25) xor (x ushr 18) xor (x shl 14) xor (x ushr 3)
    private fun sigma1(x: Int): Int = (x ushr 17) xor (x shl 15) xor (x ushr 19) xor (x shl 13) xor (x ushr 10)
    private fun bigSigma0(a: Int): Int = Integer.rotateRight(a, 2) xor Integer.rotateRight(a, 13) xor Integer.rotateRight(a, 22)
    private fun bigSigma1(e: Int): Int = Integer.rotateRight(e, 6) xor Integer.rotateRight(e, 11) xor Integer.rotateRight(e, 25)
    private fun ch(e: Int, f: Int, g: Int): Int = g xor (e and (f xor g))
    private fun maj(a: Int, b: Int, c: Int): Int = (a and b) or (c and (a or b))

    private fun expandSchedule(words: IntArray, firstWord: Int) {
        for (i in firstWord until 64) {
            val x = words[i - 2]; val y = words[i - 15]
            val s1 = (x ushr 17) xor (x shl 15) xor (x ushr 19) xor (x shl 13) xor (x ushr 10)
            val s0 = (y ushr 7) xor (y shl 25) xor (y ushr 18) xor (y shl 14) xor (y ushr 3)
            words[i] = s1 + words[i - 7] + s0 + words[i - 16]
        }
    }

    /** Line-for-line port of python _sha256_rounds — the register-rotated 8-word block structure is preserved */
    private fun sha256Rounds(state: IntArray, words: IntArray, firstRound: Int): IntArray {
        var a = state[0]; var b = state[1]; var c = state[2]; var d = state[3]
        var e = state[4]; var f = state[5]; var g = state[6]; var h = state[7]
        val constants = if (firstRound == 14) BLOCK_CONSTANTS else K
        val aligned = minOf(64, ((firstRound + 7) / 8) * 8)
        for (index in firstRound until aligned) {
            val t1 = h + bigSigma1(e) + ch(e, f, g) + constants[index] + words[index]
            val t2 = bigSigma0(a) + maj(a, b, c)
            val na = t1 + t2
            h = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = na
        }
        var index = aligned
        while (index < 64) {
            var t1 = h + bigSigma1(e) + ch(e, f, g) + constants[index] + words[index]
            d += t1
            h = t1 + bigSigma0(a) + maj(a, b, c)
            t1 = g + bigSigma1(d) + ch(d, e, f) + constants[index + 1] + words[index + 1]
            c += t1
            g = t1 + bigSigma0(h) + maj(h, a, b)
            t1 = f + bigSigma1(c) + ch(c, d, e) + constants[index + 2] + words[index + 2]
            b += t1
            f = t1 + bigSigma0(g) + maj(g, h, a)
            t1 = e + bigSigma1(b) + ch(b, c, d) + constants[index + 3] + words[index + 3]
            a += t1
            e = t1 + bigSigma0(f) + maj(f, g, h)
            t1 = d + bigSigma1(a) + ch(a, b, c) + constants[index + 4] + words[index + 4]
            h += t1
            d = t1 + bigSigma0(e) + maj(e, f, g)
            t1 = c + bigSigma1(h) + ch(h, a, b) + constants[index + 5] + words[index + 5]
            g += t1
            c = t1 + bigSigma0(d) + maj(d, e, f)
            t1 = b + bigSigma1(g) + ch(g, h, a) + constants[index + 6] + words[index + 6]
            f += t1
            b = t1 + bigSigma0(c) + maj(c, d, e)
            t1 = a + bigSigma1(f) + ch(f, g, h) + constants[index + 7] + words[index + 7]
            e += t1
            a = t1 + bigSigma0(b) + maj(b, c, d)
            index += 8
        }
        return intArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun sha256Init(data: ByteArray): IntArray {
        // data = first 7 bytes; line-for-line port of python _sha256_init
        val words = IntArray(64)
        words[14] = ((data[0].toInt() and 0xFF) shl 16) or ((data[1].toInt() and 0xFF) shl 8) or (data[2].toInt() and 0xFF)
        words[15] = ((data[3].toInt() and 0xFF) shl 24) or ((data[4].toInt() and 0xFF) shl 16) or
            ((data[5].toInt() and 0xFF) shl 8) or (data[6].toInt() and 0xFF)
        for (i in 16 until 30) {
            var value = SHA256_SCHEDULE[i - 16]
            if (i - 2 >= 14) {
                value += if (i == 16) (sigma1(words[i - 2]) xor SIGMA1_ADJ) else sigma1(words[i - 2])
            }
            if (i - 7 >= 14) value += words[i - 7]
            if (i - 15 >= 14) {
                value += if (i == 29) (sigma0(words[i - 15]) xor SIGMA0_ADJ) else sigma0(words[i - 15])
            }
            words[i] = value
        }
        words[30] = sigma1(words[28]) + words[23] + sigma0(words[15]) + words[14] + SHA256_ADJUSTMENT - K[14]
        expandSchedule(words, 31)
        val working = sha256Rounds(SHA256_STATE.copyOf(), words, 14)
        return IntArray(8) { SHA256_INITIAL[it] + working[it] }
    }

    private fun sha256Digest(data: ByteArray): ByteArray {
        val length = 57 + data.size
        val zeroPad = Math.floorMod(55 - length, 64)
        val rest = data.copyOfRange(7, data.size)
        val padded = ByteArray(rest.size + 1 + zeroPad + 8)
        System.arraycopy(rest, 0, padded, 0, rest.size)
        padded[rest.size] = 0x80.toByte()
        val bitLen = length.toLong() * 8
        for (i in 0 until 8) padded[padded.size - 8 + i] = (bitLen ushr (56 - i * 8)).toByte()
        var state = sha256Init(data.copyOfRange(0, 7))
        var offset = 0
        while (offset < padded.size) {
            val words = IntArray(64)
            for (i in 0 until 16) {
                val o = offset + i * 4
                words[i] = ((padded[o].toInt() and 0xFF) shl 24) or ((padded[o + 1].toInt() and 0xFF) shl 16) or
                    ((padded[o + 2].toInt() and 0xFF) shl 8) or (padded[o + 3].toInt() and 0xFF)
            }
            expandSchedule(words, 16)
            val working = sha256Rounds(state.copyOf(), words, 0)
            state = IntArray(8) { state[it] + working[it] }
            offset += 64
        }
        val out = ByteArray(32)
        for (i in 0 until 8) for (j in 0 until 4) out[i * 4 + j] = (state[i] ushr (24 - j * 8)).toByte()
        return out
    }

    private fun wordsLe4Even(data: ByteArray): IntArray {
        val padLen = Math.floorMod(-data.size, 4)
        val padded = ByteArray(data.size + padLen)
        System.arraycopy(data, 0, padded, 0, data.size)
        var words = IntArray(0)
        if (padded.isNotEmpty()) {
            words = IntArray(padded.size / 4)
            for (i in words.indices) {
                val o = i * 4
                words[i] = (padded[o].toInt() and 0xFF) or ((padded[o + 1].toInt() and 0xFF) shl 8) or
                    ((padded[o + 2].toInt() and 0xFF) shl 16) or ((padded[o + 3].toInt() and 0xFF) shl 24)
            }
        }
        if (words.size % 2 == 1) words = words + 0
        return words
    }

    private fun cs64Digest(data: ByteArray, digest: ByteArray): Pair<Int, Int> {
        var keyA = (digest[0].toInt() and 0xFF) or ((digest[1].toInt() and 0xFF) shl 8) or
            ((digest[2].toInt() and 0xFF) shl 16) or ((digest[3].toInt() and 0xFF) shl 24)
        var keyB = (digest[4].toInt() and 0xFF) or ((digest[5].toInt() and 0xFF) shl 8) or
            ((digest[6].toInt() and 0xFF) shl 16) or ((digest[7].toInt() and 0xFF) shl 24)
        keyA = keyA or 1; keyB = keyB or 1
        val factors = intArrayOf(keyA * CS64_FACTOR, keyB * CS64_FACTOR)
        val terms = mutableListOf<Int>()
        val offsets = mutableListOf<Int>()
        for ((index, pair) in CS64_COEFF.withIndex()) {
            terms.add(pair.first * factors[index % 2])
            offsets.add(pair.second)
        }
        val input = ByteArray(1 + data.size)
        System.arraycopy(data, 0, input, 1, data.size)
        for ((index, word) in wordsLe4Even(input).withIndex()) {
            var term = word * (if (index % 2 == 0) keyA else keyB)
            var off = rol16(word) * (if (index % 2 == 0) 0xEF0569FB.toInt() else 0xC31713DB.toInt())
            if (index == 0) {
                term += CS64_ADJ0 * factors[0]
                off += CS64_ADJ1
            }
            terms.add(term)
            offsets.add(off)
        }
        var swapAcc = 0; var swapLast = 0; var state = 0; var acc = 0
        var index = 0
        while (index < terms.size) {
            val x = terms[index]; val y = terms[index + 1]
            var t = rol16(offsets[index] + x)
            var q = t * 0x76F50F34
            swapAcc += rol16(q) * 0xC3EFEA97.toInt() + q
            t = rol16(offsets[index + 1] + y)
            q = t * 0x1881CE3C
            swapLast = rol16(q) * 0x35BD1EC9 + q
            swapAcc += swapLast

            state = state * keyA + x
            state = rol16(state) * 0xCF98B111.toInt()
            state = rol16(state) * 0x87085B9F.toInt()
            state = rol16(state) * 0x12CEB96D
            state = rol16(state) * 0x257E1D83
            acc += state
            t = state * keyB + y
            t = rol16(t) * 0xA27416F5.toInt()
            t = rol16(t) * 0xD38396FF.toInt()
            state = rol16(rol16(t) * 0x7C932B89) * 0xBFA49F69.toInt()
            acc += state
            index += 2
        }
        return (swapLast xor state) to (swapAcc xor acc)
    }

    private fun ByteArray.hexUpper(): String = joinToString("") { "%02X".format(it) }

    /** Token for a fixed timestamp — for verification against test vectors. */
    fun generateForTimestamp(unixTimestamp: Double): String {
        var ticks = unixTimestamp + WIN_EPOCH
        ticks -= ticks % 300
        ticks *= 10_000_000.0
        val input = String.format(java.util.Locale.US, "%.0f%s", ticks, TOKEN).toByteArray(Charsets.US_ASCII)
        val digest = sha256Digest(input)
        val (c1, c2) = cs64Digest(input, digest)
        val cs64Bytes = ByteArray(8)
        for (j in 0 until 4) {
            cs64Bytes[j] = (c1 ushr (j * 8)).toByte()
            cs64Bytes[4 + j] = (c2 ushr (j * 8)).toByte()
        }
        return cs64Bytes.hexUpper() + "-" + digest.hexUpper()
    }

    fun generate(): String = generateForTimestamp(System.currentTimeMillis() / 1000.0)
}
