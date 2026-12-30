package com.moaz.hasba

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** A computed value plus whether it is an approximation (rounded / transcendental). */
data class Val(val v: BigDecimal, val approx: Boolean = false)

class CalcError(message: String) : Exception(message)

object Msg {
    const val DIV_ZERO = "مش ممكن أقسم على صفر"
    const val SYNTAX = "الصيغة مش مظبوطة، راجع الأقواس"
    const val EMPTY = "اكتب العملية الأول"
    const val DOMAIN = "الدالة دي مش شغالة على الرقم ده"
    const val NEG_SQRT = "مفيش جذر تربيعي لعدد سالب"
    const val NEG_EVEN_ROOT = "مفيش جذر زوجي لعدد سالب"
    const val TOO_BIG = "الرقم كبير أوي، جرب رقم أصغر"
    const val FACT_RANGE = "المضروب بيشتغل على أعداد صحيحة من 0 لـ 20000"
    const val COMB_RANGE = "لازم n و k أعداد صحيحة موجبة و n ≥ k"
    const val BAD_FUNC = "الدالة دي مش معروفة"
}

object BigMath {
    val MC80 = MathContext(80, RoundingMode.HALF_UP)
    val MC50 = MathContext(50, RoundingMode.HALF_UP)

    val ZERO: BigDecimal = BigDecimal.ZERO
    val ONE: BigDecimal = BigDecimal.ONE
    val TWO: BigDecimal = BigDecimal(2)
    val HUNDRED: BigDecimal = BigDecimal(100)
    val TEN: BigDecimal = BigDecimal(10)

    const val MAX_RESULT_DIGITS = 300000
    const val MAX_FACTORIAL = 20000

    // pi, e, ln2, ln10 to ~100 digits
    val PI = BigDecimal("3.14159265358979323846264338327950288419716939937510582097494459230781640628620899862803482534211706798214808651328230664709384460955058223172535940812848111745")
    val E = BigDecimal("2.71828182845904523536028747135266249775724709369995957496696762772407663035354759457138217852516642742746639193200305992181741359662904357290033429526059563073813")
    val LN2 = BigDecimal("0.69314718055994530941723212145817656807550013436025525412068000949339362196969471560586332699641868754200")
    val LN10 = BigDecimal("2.30258509299404568401799145468436420760110148862877297603332790096757260967735248023599720508959829834")
    val TWO_PI: BigDecimal = PI.multiply(TWO, MC80)
    val HALF_PI: BigDecimal = PI.divide(TWO, MC80)
    private val EPS = BigDecimal("1E-70")

    private fun checkDigits(digits: Long) {
        if (digits > MAX_RESULT_DIGITS) throw CalcError(Msg.TOO_BIG)
    }

    // ---------- basic ----------

    fun div(a: BigDecimal, b: BigDecimal): Val {
        if (b.signum() == 0) throw CalcError(Msg.DIV_ZERO)
        return try {
            Val(a.divide(b).stripTrailingZeros(), false)
        } catch (e: ArithmeticException) {
            Val(a.divide(b, MC50), true)
        }
    }

    fun mod(a: BigDecimal, b: BigDecimal): Val {
        if (b.signum() == 0) throw CalcError(Msg.DIV_ZERO)
        return Val(a.remainder(b), false)
    }

    fun percent(a: BigDecimal): Val = Val(a.divide(HUNDRED).stripTrailingZeros(), false)

    fun abs(a: BigDecimal): Val = Val(a.abs(), false)
    fun floor(a: BigDecimal): Val = Val(a.setScale(0, RoundingMode.FLOOR), false)
    fun ceil(a: BigDecimal): Val = Val(a.setScale(0, RoundingMode.CEILING), false)
    fun round(a: BigDecimal): Val = Val(a.setScale(0, RoundingMode.HALF_UP), false)

    fun factorial(x: BigDecimal): Val {
        val i = intOf(x, Msg.FACT_RANGE)
        if (i < 0 || i > MAX_FACTORIAL) throw CalcError(Msg.FACT_RANGE)
        return Val(BigDecimal(factBig(i)), false)
    }

    fun factBig(n: Int): BigInteger {
        if (n < 2) return BigInteger.ONE
        return prod(2, n)
    }

    private fun prod(lo: Int, hi: Int): BigInteger {
        if (lo == hi) return BigInteger.valueOf(lo.toLong())
        if (hi - lo == 1) return BigInteger.valueOf(lo.toLong()).multiply(BigInteger.valueOf(hi.toLong()))
        val mid = (lo + hi) / 2
        return prod(lo, mid).multiply(prod(mid + 1, hi))
    }

    fun nCr(nv: BigDecimal, kv: BigDecimal): Val {
        val n = intOf(nv, Msg.COMB_RANGE)
        val k = intOf(kv, Msg.COMB_RANGE)
        if (n < 0 || k < 0 || k > n) throw CalcError(Msg.COMB_RANGE)
        var kk = k
        if (kk > n - kk) kk = n - kk
        var r = BigInteger.ONE
        var i = 0
        while (i < kk) {
            r = r.multiply(BigInteger.valueOf((n - i).toLong())).divide(BigInteger.valueOf((i + 1).toLong()))
            i++
        }
        return Val(BigDecimal(r), false)
    }

    fun nPr(nv: BigDecimal, kv: BigDecimal): Val {
        val n = intOf(nv, Msg.COMB_RANGE)
        val k = intOf(kv, Msg.COMB_RANGE)
        if (n < 0 || k < 0 || k > n) throw CalcError(Msg.COMB_RANGE)
        var r = BigInteger.ONE
        var i = 0
        while (i < k) {
            r = r.multiply(BigInteger.valueOf((n - i).toLong()))
            i++
        }
        return Val(BigDecimal(r), false)
    }

    private fun intOf(x: BigDecimal, msg: String): Int {
        if (x.stripTrailingZeros().scale() > 0) throw CalcError(msg)
        return try {
            x.toBigIntegerExact().intValueExact()
        } catch (e: ArithmeticException) {
            throw CalcError(msg)
        }
    }

    // ---------- roots ----------

    fun sqrt(x: BigDecimal): Val {
        if (x.signum() < 0) throw CalcError(Msg.NEG_SQRT)
        if (x.signum() == 0) return Val(ZERO)
        val st = x.stripTrailingZeros()
        if (st.scale() <= 0) {
            val n = st.toBigIntegerExact()
            val r = isqrt(n)
            if (r.multiply(r) == n) return Val(BigDecimal(r), false)
        } else if (st.scale() % 2 == 0) {
            val unscaled = st.unscaledValue()
            val r = isqrt(unscaled)
            if (r.multiply(r) == unscaled) return Val(BigDecimal(r, st.scale() / 2).stripTrailingZeros(), false)
        }
        return Val(newtonRoot(x, 2), true)
    }

    fun cbrt(x: BigDecimal): Val {
        if (x.signum() == 0) return Val(ZERO)
        if (x.signum() < 0) {
            val p = cbrt(x.negate())
            return Val(p.v.negate(), p.approx)
        }
        val st = x.stripTrailingZeros()
        if (st.scale() <= 0) {
            val n = st.toBigIntegerExact()
            val r = icbrt(n)
            if (r.multiply(r).multiply(r) == n) return Val(BigDecimal(r), false)
        }
        return Val(newtonRoot(x, 3), true)
    }

    /** n-th root: x root n */
    fun root(x: BigDecimal, nv: BigDecimal): Val {
        val n = intOf(nv, Msg.DOMAIN)
        if (n < 1) throw CalcError(Msg.DOMAIN)
        if (n == 1) return Val(x)
        if (n == 2) return sqrt(x)
        if (n == 3) return cbrt(x)
        if (x.signum() < 0) {
            if (n % 2 == 0) throw CalcError(Msg.NEG_EVEN_ROOT)
            val p = root(x.negate(), BigDecimal(n))
            return Val(p.v.negate(), p.approx)
        }
        if (x.signum() == 0) return Val(ZERO)
        val st = x.stripTrailingZeros()
        if (st.scale() <= 0) {
            val bi = st.toBigIntegerExact()
            val r = iroot(bi, n)
            if (r.pow(n) == bi) return Val(BigDecimal(r), false)
        }
        val lg = ln(x)
        return Val(exp(lg.divide(BigDecimal(n), MC80), MC80), true)
    }

    fun isqrt(n: BigInteger): BigInteger {
        if (n.signum() <= 0) return BigInteger.ZERO
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 1) / 2)
        while (true) {
            val y = x.add(n.divide(x)).shiftRight(1)
            if (y >= x) return x
            x = y
        }
    }

    fun icbrt(n: BigInteger): BigInteger {
        if (n.signum() <= 0) return BigInteger.ZERO
        var x = BigInteger.ONE.shiftLeft((n.bitLength() / 3) + 1)
        val two = BigInteger.valueOf(2)
        val three = BigInteger.valueOf(3)
        while (true) {
            val y = x.multiply(two).add(n.divide(x.multiply(x))).divide(three)
            if (y >= x) return x
            x = y
        }
    }

    fun iroot(n: BigInteger, k: Int): BigInteger {
        if (n.signum() <= 0) return BigInteger.ZERO
        var x = BigInteger.ONE.shiftLeft((n.bitLength() / k) + 1)
        val bk = BigInteger.valueOf(k.toLong())
        val bkm1 = BigInteger.valueOf((k - 1).toLong())
        while (true) {
            val y = bkm1.multiply(x).add(n.divide(x.pow(k - 1))).divide(bk)
            if (y >= x) return x
            x = y
        }
    }

    private fun newtonRoot(x: BigDecimal, k: Int): BigDecimal {
        // initial guess from magnitude
        val mag = x.abs().precision() - x.abs().scale()
        var guess: BigDecimal = if (mag > 0) {
            BigDecimal.ONE.scaleByPowerOfTen(Math.floorDiv(mag, k) + 1)
        } else {
            ONE
        }
        val bk = BigDecimal(k)
        val bkm1 = BigDecimal(k - 1)
        var i = 0
        while (i < 200) {
            val prev = guess
            val denom = guess.pow(k - 1, MC80)
            guess = bkm1.multiply(prev, MC80).add(x.divide(denom, MC80), MC80).divide(bk, MC80)
            val diff = guess.subtract(prev).abs()
            if (diff.compareTo(BigDecimal("1E-60").multiply(if (guess.abs() > ONE) guess.abs() else ONE)) < 0) break
            i++
        }
        return guess.round(MC80).stripTrailingZeros()
    }

    // ---------- powers ----------

    fun pow(b: BigDecimal, e: BigDecimal): Val {
        val isInt = e.stripTrailingZeros().scale() <= 0
        if (b.signum() == 0) {
            if (e.signum() == 0) return Val(ONE)
            if (e.signum() < 0) throw CalcError(Msg.DIV_ZERO)
            return Val(ZERO)
        }
        if (isInt) {
            val ei = try { e.toBigIntegerExact() } catch (ex: ArithmeticException) { throw CalcError(Msg.TOO_BIG) }
            if (ei.abs() > BigInteger.valueOf(1000000)) throw CalcError(Msg.TOO_BIG)
            val n = ei.toInt()
            if (n == 0) return Val(ONE)
            val bst = b.stripTrailingZeros()
            val baseDigits = (bst.precision() - bst.scale()).coerceAtLeast(1)
            checkDigits(baseDigits.toLong() * Math.abs(n.toLong()) + 2)
            if (bst.scale() <= 0 && n > 0) {
                val r = bst.toBigIntegerExact().pow(n)
                return Val(BigDecimal(r), false)
            }
            if (n > 0) {
                val r = b.pow(n, MC80)
                val exactScale = bst.scale() * n
                val approx = r.stripTrailingZeros().scale() > exactScale
                return Val(r.round(MC80).stripTrailingZeros(), approx)
            }
            val pos = pow(b, BigDecimal(-n))
            return div(ONE, pos.v)
        }
        if (b.signum() < 0) throw CalcError(Msg.DOMAIN)
        val r = exp(e.multiply(ln(b), MC80), MC80)
        return Val(r, true)
    }

    // ---------- exp / ln ----------

    fun exp(x: BigDecimal): BigDecimal = exp(x, MC80)

    fun exp(x0: BigDecimal, mc: MathContext): BigDecimal {
        if (x0.signum() == 0) return ONE
        if (x0.abs() > BigDecimal(20000)) throw CalcError(Msg.TOO_BIG)
        var k = 0
        var y = x0
        val lim = BigDecimal("0.125")
        while (y.abs().compareTo(lim) > 0) {
            y = y.divide(TWO, mc)
            k++
        }
        var sum = ONE
        var term = ONE
        var i = 1
        while (i < 400) {
            term = term.multiply(y, mc).divide(BigDecimal(i), mc)
            sum = sum.add(term, mc)
            if (term.abs().compareTo(EPS) < 0) break
            i++
        }
        var r = 0
        while (r < k) {
            sum = sum.multiply(sum, mc)
            r++
        }
        return sum
    }

    fun ln(x: BigDecimal): BigDecimal = ln(x, MC80)

    fun ln(x: BigDecimal, mc: MathContext): BigDecimal {
        if (x.signum() <= 0) throw CalcError(Msg.DOMAIN)
        var v = x
        var k = 0
        while (v.compareTo(TWO) >= 0) {
            v = v.divide(TWO)
            k++
        }
        while (v.compareTo(ONE) < 0) {
            v = v.multiply(TWO)
            k--
        }
        val z = v.subtract(ONE).divide(v.add(ONE), mc)
        val z2 = z.multiply(z, mc)
        var term = z
        var sum = z
        var n = 1
        var guard = 0
        while (guard < 5000) {
            term = term.multiply(z2, mc)
            n += 2
            val t = term.divide(BigDecimal(n), mc)
            sum = sum.add(t, mc)
            if (t.abs().compareTo(EPS) < 0) break
            guard++
        }
        val main = sum.multiply(TWO, mc)
        return main.add(LN2.multiply(BigDecimal(k), mc), mc)
    }

    fun log10(x: BigDecimal): BigDecimal = ln(x, MC80).divide(LN10, MC80)

    // ---------- trig ----------

    private fun reduceRad(x: BigDecimal): BigDecimal {
        if (x.abs().compareTo(TWO_PI) <= 0) return x
        val q = x.divide(TWO_PI, 0, RoundingMode.DOWN)
        return x.subtract(q.multiply(TWO_PI, MC80), MC80)
    }

    fun sinRad(x0: BigDecimal): BigDecimal {
        val x = reduceRad(x0)
        var term = x
        var sum = x
        val x2 = x.multiply(x, MC80)
        var n = 1
        var sign = -1
        var guard = 0
        while (guard < 400) {
            term = term.multiply(x2, MC80).divide(BigDecimal((2 * n) * (2 * n + 1)), MC80)
            val t = if (sign > 0) term else term.negate()
            sum = sum.add(t, MC80)
            if (term.abs().compareTo(EPS) < 0) break
            sign = -sign
            n++
            guard++
        }
        return snap(sum)
    }

    fun cosRad(x0: BigDecimal): BigDecimal {
        val x = reduceRad(x0)
        var term = ONE
        var sum = ONE
        val x2 = x.multiply(x, MC80)
        var n = 1
        var sign = -1
        var guard = 0
        while (guard < 400) {
            term = term.multiply(x2, MC80).divide(BigDecimal((2 * n - 1) * (2 * n)), MC80)
            val t = if (sign > 0) term else term.negate()
            sum = sum.add(t, MC80)
            if (term.abs().compareTo(EPS) < 0) break
            sign = -sign
            n++
            guard++
        }
        return snap(sum)
    }

    /** Rounds a transcendental result to the 50 significant digits we show, and kills values that
     *  are only noise away from zero (sin 180, cos 90 ...). */
    private fun snap(v: BigDecimal): BigDecimal {
        if (v.abs().compareTo(BigDecimal("1E-60")) < 0) return ZERO
        return v.round(MC50).stripTrailingZeros()
    }

    fun toRad(deg: BigDecimal): BigDecimal = deg.multiply(PI, MC80).divide(BigDecimal(180), MC80)
    fun toDeg(rad: BigDecimal): BigDecimal = rad.multiply(BigDecimal(180), MC80).divide(PI, MC80)

    fun tanRad(x: BigDecimal): BigDecimal {
        val c = cosRad(x)
        if (c.abs().compareTo(BigDecimal("1E-40")) < 0) throw CalcError(Msg.DOMAIN)
        return snap(sinRad(x).divide(c, MC80))
    }

    fun atan(x0: BigDecimal): BigDecimal {
        if (x0.signum() == 0) return ZERO
        var x = x0
        var neg = false
        if (x.signum() < 0) {
            neg = true
            x = x.negate()
        }
        var invert = false
        if (x.compareTo(ONE) > 0) {
            x = ONE.divide(x, MC80)
            invert = true
        }
        var mult = 1
        var guard = 0
        while (x.compareTo(BigDecimal("0.05")) > 0 && guard < 20) {
            val s = sqrt(ONE.add(x.multiply(x, MC80), MC80))
            x = x.divide(ONE.add(s.v, MC80), MC80)
            mult *= 2
            guard++
        }
        val x2 = x.multiply(x, MC80)
        var term = x
        var sum = x
        var n = 1
        var sign = -1
        guard = 0
        while (guard < 2000) {
            term = term.multiply(x2, MC80)
            n += 2
            val t = term.divide(BigDecimal(n), MC80)
            sum = sum.add(if (sign > 0) t else t.negate(), MC80)
            if (t.abs().compareTo(EPS) < 0) break
            sign = -sign
            guard++
        }
        var r = sum.multiply(BigDecimal(mult), MC80)
        if (invert) r = HALF_PI.subtract(r, MC80)
        if (neg) r = r.negate()
        return r.round(MC80).stripTrailingZeros()
    }

    fun asin(x: BigDecimal): BigDecimal {
        if (x.abs().compareTo(ONE) > 0) throw CalcError(Msg.DOMAIN)
        if (x.compareTo(ONE) == 0) return HALF_PI
        if (x.compareTo(ONE.negate()) == 0) return HALF_PI.negate()
        val s = sqrt(ONE.subtract(x.multiply(x, MC80), MC80))
        if (s.v.signum() == 0) return if (x.signum() > 0) HALF_PI else HALF_PI.negate()
        return atan(x.divide(s.v, MC80))
    }

    fun acos(x: BigDecimal): BigDecimal = HALF_PI.subtract(asin(x), MC80)

    fun sinh(x: BigDecimal): BigDecimal {
        val ex = exp(x)
        return ex.subtract(ONE.divide(ex, MC80), MC80).divide(TWO, MC80)
    }

    fun cosh(x: BigDecimal): BigDecimal {
        val ex = exp(x)
        return ex.add(ONE.divide(ex, MC80), MC80).divide(TWO, MC80)
    }

    fun tanh(x: BigDecimal): BigDecimal {
        val e2 = exp(x.multiply(TWO, MC80))
        return e2.subtract(ONE, MC80).divide(e2.add(ONE, MC80), MC80)
    }
}
