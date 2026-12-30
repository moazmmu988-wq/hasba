package com.moaz.hasba

import java.math.BigDecimal

data class Shown(val text: String, val plain: String, val digits: Int, val truncated: Boolean)

object Fmt {

    const val MAX_SHOWN_DIGITS = 1000
    const val HEAD = 100
    const val TAIL = 100

    /** Exact digits, no separators, no trailing zeros. This is what the copy button copies. */
    fun plain(v: BigDecimal): String {
        val s = v.stripTrailingZeros()
        if (s.signum() == 0) return "0"
        return s.toPlainString()
    }

    fun digitCount(s: String): Int = s.count { it.isDigit() }

    /** Thousands separators on the integer part only. */
    fun grouped(s: String): String {
        val neg = s.startsWith("-")
        val body = if (neg) s.substring(1) else s
        val dot = body.indexOf('.')
        val intPart = if (dot >= 0) body.substring(0, dot) else body
        val fracPart = if (dot >= 0) body.substring(dot) else ""
        val sb = StringBuilder()
        var count = 0
        for (i in intPart.indices.reversed()) {
            sb.append(intPart[i])
            count++
            if (count % 3 == 0 && i > 0) sb.append(',')
        }
        val groupedInt = sb.reverse().toString()
        return (if (neg) "-" else "") + groupedInt + fracPart
    }

    fun shown(v: BigDecimal): Shown {
        val p = plain(v)
        val digits = digitCount(p)
        if (digits > MAX_SHOWN_DIGITS) {
            val neg = p.startsWith("-")
            val body = if (neg) p.substring(1) else p
            val head = body.take(HEAD)
            val tail = body.takeLast(TAIL)
            val sign = if (neg) "-" else ""
            val text = "$sign$head…$tail\n\n(إجمالي $digits رقم — اضغط نسخ تاخد الرقم كامل)"
            return Shown(text, p, digits, true)
        }
        return Shown(grouped(p), p, digits, false)
    }

    fun short(s: String, max: Int = 46): String =
        if (s.length <= max) s else s.take(max - 1) + "…"
}
