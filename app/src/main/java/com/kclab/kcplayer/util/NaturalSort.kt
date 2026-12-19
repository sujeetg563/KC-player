package com.kclab.kcplayer.util

/**
 * Natural alphanumeric comparator so media names like "Clip 2", "Clip 10", "EP_9", "EP_12"
 * sort in human order instead of naive lexicographical order.
 */
object NaturalSort {
    fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        val lenA = a.length
        val lenB = b.length

        while (i < lenA && j < lenB) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var numStartA = i
                while (numStartA < lenA && a[numStartA] == '0') numStartA++
                var endA = i
                while (endA < lenA && a[endA].isDigit()) endA++

                var numStartB = j
                while (numStartB < lenB && b[numStartB] == '0') numStartB++
                var endB = j
                while (endB < lenB && b[endB].isDigit()) endB++

                val sigLenA = endA - numStartA
                val sigLenB = endB - numStartB
                if (sigLenA != sigLenB) {
                    return sigLenA.compareTo(sigLenB)
                }
                for (k in 0 until sigLenA) {
                    val diff = a[numStartA + k].compareTo(b[numStartB + k])
                    if (diff != 0) return diff
                }
                // Tie-break on leading zero count
                val rawLenDiff = (endA - i).compareTo(endB - j)
                if (rawLenDiff != 0) return rawLenDiff

                i = endA
                j = endB
            } else {
                val la = ca.lowercaseChar()
                val lb = cb.lowercaseChar()
                if (la != lb) return la.compareTo(lb)
                i++
                j++
            }
        }
        return (lenA - i).compareTo(lenB - j)
    }

    val stringComparator: Comparator<String> = Comparator { a, b -> compare(a, b) }
}
