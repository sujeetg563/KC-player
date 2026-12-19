package com.kclab.kcplayer.util

/**
 * Pure-Kotlin dependency-free QR Code generator (Byte mode, Error Correction L, Version 1..6)
 * for offline LAN share URLs so scanning works instantaneously on Android & iOS cameras.
 */
object SimpleQrEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val ecCodewords: Int,
        val alignCenters: IntArray
    )

    private val versions = listOf(
        VersionSpec(1, 21, 19, 7, intArrayOf()),
        VersionSpec(2, 25, 34, 10, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, intArrayOf(6, 26)),
        VersionSpec(5, 37, 108, 26, intArrayOf(6, 30)),
        VersionSpec(6, 41, 136, 36, intArrayOf(6, 34))
    )

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun computeEcc(data: IntArray, ecCount: Int): IntArray {
        val gen = rsGeneratorPoly(ecCount)
        val res = IntArray(ecCount)
        for (b in data) {
            val factor = b xor res[0]
            System.arraycopy(res, 1, res, 0, ecCount - 1)
            res[ecCount - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecCount) {
                    res[j] = res[j] xor gfMul(gen[j + 1], factor)
                }
            }
        }
        return res
    }

    fun encode(text: String): Array<BooleanArray>? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        // Byte mode: 4-bit mode (0100) + 8-bit length + payload + terminator
        val spec = versions.firstOrNull { bytes.size + 2 <= it.dataCodewords } ?: return null
        val n = spec.size
        val bits = ArrayList<Int>(spec.dataCodewords * 8)

        fun pushBits(value: Int, count: Int) {
            for (shift in (count - 1) downTo 0) {
                bits.add((value ushr shift) and 1)
            }
        }

        pushBits(0b0100, 4)
        pushBits(bytes.size, 8)
        for (b in bytes) {
            pushBits(b.toInt() and 0xFF, 8)
        }
        val totalDataBits = spec.dataCodewords * 8
        val terminator = minOf(4, totalDataBits - bits.size)
        pushBits(0, terminator)
        while (bits.size % 8 != 0) bits.add(0)
        var padIdx = 0
        while (bits.size < totalDataBits) {
            pushBits(if (padIdx % 2 == 0) 0xEC else 0x11, 8)
            padIdx++
        }

        val dataCodewords = IntArray(spec.dataCodewords) { idx ->
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[idx * 8 + b]
            v
        }

        val allCodewords: IntArray = if (spec.version <= 4) {
            val ec = computeEcc(dataCodewords, spec.ecCodewords)
            dataCodewords + ec
        } else {
            // Version 5: 1 block? Spec L for v5 is 1 block of 108 + 26 EC. Version 6 L is 2 blocks of 68 data + 18 EC.
            if (spec.version == 5) {
                val ec = computeEcc(dataCodewords, spec.ecCodewords)
                dataCodewords + ec
            } else {
                val b1 = dataCodewords.copyOfRange(0, 68)
                val b2 = dataCodewords.copyOfRange(68, 136)
                val ec1 = computeEcc(b1, 18)
                val ec2 = computeEcc(b2, 18)
                val merged = IntArray(136 + 36)
                var pos = 0
                for (i in 0 until 68) {
                    merged[pos++] = b1[i]
                    merged[pos++] = b2[i]
                }
                for (i in 0 until 18) {
                    merged[pos++] = ec1[i]
                    merged[pos++] = ec2[i]
                }
                merged
            }
        }

        val modules = Array(n) { BooleanArray(n) }
        val isFunction = Array(n) { BooleanArray(n) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until n && c in 0 until n) {
                modules[r][c] = dark
                isFunction[r][c] = true
            }
        }

        fun drawFinder(row: Int, col: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val rr = row + dr
                    val cc = col + dc
                    if (rr !in 0 until n || cc !in 0 until n) continue
                    val dark = (dr in 0..6 && dc in 0..6) && (
                        dr == 0 || dr == 6 || dc == 0 || dc == 6 ||
                            (dr in 2..4 && dc in 2..4)
                        )
                    setFunc(rr, cc, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, n - 7)
        drawFinder(n - 7, 0)

        for (i in 8 until n - 8) {
            val dark = (i % 2 == 0)
            setFunc(6, i, dark)
            setFunc(i, 6, dark)
        }

        if (spec.alignCenters.isNotEmpty()) {
            for (r in spec.alignCenters) {
                for (c in spec.alignCenters) {
                    if (isFunction[r][c]) continue
                    for (dr in -2..2) {
                        for (dc in -2..2) {
                            val dark = kotlin.math.max(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1
                            setFunc(r + dr, c + dc, dark)
                        }
                    }
                }
            }
        }

        // Reserve format info + dark module
        setFunc(4 * spec.version + 9, 8, true)
        for (i in 0..8) {
            if (i != 6) {
                setFunc(8, i, false)
                setFunc(i, 8, false)
            }
        }
        for (i in 0 until 8) setFunc(8, n - 1 - i, false)
        for (i in 0 until 7) setFunc(n - 1 - i, 8, false)

        // Place data bits zig-zag
        var bitIdx = 0
        val totalBits = allCodewords.size * 8
        var col = n - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            for (step in 0 until n) {
                val r = if (upward) (n - 1 - step) else step
                for (cOff in 0..1) {
                    val c = col - cOff
                    if (!isFunction[r][c]) {
                        val bit = if (bitIdx < totalBits) {
                            val byteVal = allCodewords[bitIdx ushr 3]
                            ((byteVal ushr (7 - (bitIdx and 7))) and 1) == 1
                        } else false
                        modules[r][c] = bit
                        bitIdx++
                    }
                }
            }
            col -= 2
            upward = !upward
        }

        // Apply Mask 0 ((r + c) % 2 == 0) + ECC-L Format bits (111011111000100 for L mask 0)
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (!isFunction[r][c] && ((r + c) % 2 == 0)) {
                    modules[r][c] = !modules[r][c]
                }
            }
        }

        val formatBits = 0b111011111000100
        val fmtCoords1 = intArrayOf(0, 1, 2, 3, 4, 5, 7, 8)
        for (i in 0..7) {
            val bit = ((formatBits ushr (14 - i)) and 1) == 1
            modules[8][fmtCoords1[i]] = bit
        }
        val fmtRows1 = intArrayOf(7, 5, 4, 3, 2, 1, 0)
        for (i in 0..6) {
            val bit = ((formatBits ushr (6 - i)) and 1) == 1
            modules[fmtRows1[i]][8] = bit
        }
        for (i in 0..6) {
            val bit = ((formatBits ushr (14 - i)) and 1) == 1
            modules[n - 1 - i][8] = bit
        }
        for (i in 7..14) {
            val bit = ((formatBits ushr (14 - i)) and 1) == 1
            modules[8][n - 15 + i] = bit
        }

        return modules
    }
}

