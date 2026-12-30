package com.moaz.hasba

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class MathTest {

    private val ctx = Ctx(deg = true, ans = BigDecimal("0"), mem = BigDecimal("0"))

    private fun ev(s: String): Val = Expr.eval(s, ctx)

    // ---- exact big integers ----

    @Test
    fun factorial100IsExact() {
        assertEquals("93326215443944152681699238856266700490715968264381621468592963895217599993229915608941463976156518286253697920827223758251185210916864000000000000000000000000", Fmt.plain(ev("100!").v))
    }

    @Test
    fun twoTo1000IsExact() {
        assertEquals("10715086071862673209484250490600018105614048117055336074437503883703510511249361224931983788156958581275946729175531468251871452856923140435984577574698574803934567774824230985421074605062371141877954182153046474983581941267398767559165543946077062914571196477686542167660429831652624386837205668069376", Fmt.plain(ev("2^1000").v))
    }

    @Test
    fun elevenNinesToSevenIsExact() {
        assertEquals("99999999993000000000209999999996500000000034999999999790000000000699999999999", Fmt.plain(ev("99999999999^7").v))
    }

    @Test
    fun factorial10000IsFastAndRight() {
        val t0 = System.nanoTime()
        val v = ev("10000!")
        val ms = (System.nanoTime() - t0) / 1_000_000
        val p = Fmt.plain(v.v)
        assertEquals(35660, p.length)
        assertEquals("28462596809170545189", p.take(20))
        assertEquals("00000000000000000000", p.takeLast(20))
        assertTrue("10000! took $ms ms", ms < 3000)
    }

    @Test
    fun twoTo100000IsFastAndRight() {
        val t0 = System.nanoTime()
        val v = ev("2^100000")
        val ms = (System.nanoTime() - t0) / 1_000_000
        val p = Fmt.plain(v.v)
        assertEquals(30103, p.length)
        assertEquals("99900209301438450794", p.take(20))
        assertEquals("55304734389883109376", p.takeLast(20))
        assertTrue("2^100000 took $ms ms", ms < 3000)
    }

    // ---- decimals ----

    @Test
    fun oneThirdIsFiftyDigitsAndApproximate() {
        val v = ev("1/3")
        assertEquals("0." + "3".repeat(50), Fmt.plain(v.v))
        assertTrue(v.approx)
    }

    @Test
    fun exactDivisionStaysExact() {
        val v = ev("1/8")
        assertEquals("0.125", Fmt.plain(v.v))
        assertTrue(!v.approx)
    }

    @Test
    fun divisionByZeroIsArabicError() {
        try {
            ev("1/0")
            assertTrue(false)
        } catch (e: CalcError) {
            assertEquals(Msg.DIV_ZERO, e.message)
        }
    }

    // ---- trig ----

    @Test
    fun sin30DegreesIsHalf() {
        assertEquals("0.5", Fmt.plain(ev("sin(30)").v))
    }

    @Test
    fun cos60DegreesIsHalf() {
        assertEquals("0.5", Fmt.plain(ev("cos(60)").v))
    }

    @Test
    fun sin90DegreesIsOne() {
        assertEquals("1", Fmt.plain(ev("sin(90)").v))
    }

    @Test
    fun radiansModeGivesRadians() {
        val r = Expr.eval("sin(0)", Ctx(false, BigDecimal.ZERO, BigDecimal.ZERO))
        assertEquals("0", Fmt.plain(r.v))
        val r2 = Expr.eval("sin(pi/2)", Ctx(false, BigDecimal.ZERO, BigDecimal.ZERO))
        assertEquals("1", Fmt.plain(r2.v))
    }

    @Test
    fun asinInDegreesIsExactlyThirty() {
        val v = ev("asin(0.5)")
        assertEquals("30", Fmt.plain(v.v.round(BigMath.MC50)))
    }

    @Test
    fun acosAndAtanInDegrees() {
        assertEquals("60", Fmt.plain(ev("acos(0.5)").v.round(BigMath.MC50)))
        assertEquals("45", Fmt.plain(ev("atan(1)").v.round(BigMath.MC50)))
    }

    // ---- roots, logs ----

    @Test
    fun sqrtIsExactForPerfectSquares() {
        val v = ev("sqrt(16)")
        assertEquals("4", Fmt.plain(v.v))
        assertTrue(!v.approx)
    }

    @Test
    fun sqrtTwoHasFiftyDigits() {
        assertEquals("1.41421356237309504880168872420969807856967187537694", Fmt.plain(ev("sqrt(2)").v).take(52))
    }

    @Test
    fun cbrt27IsThree() {
        assertEquals("3", Fmt.plain(ev("cbrt(27)").v))
    }

    @Test
    fun nthRootWorks() {
        assertEquals("3", Fmt.plain(ev("27 root 3").v))
        assertEquals("2", Fmt.plain(ev("16 root 4").v))
    }

    @Test
    fun lnOfEIsOne() {
        val d = Fmt.plain(ev("ln(e)").v).toDouble()
        assertTrue("ln(e) was " + d, Math.abs(d - 1.0) < 1e-20)
    }

    @Test
    fun log10Of1000IsThree() {
        val d = Fmt.plain(ev("log(1000)").v).toDouble()
        assertTrue("log(1000) was " + d, Math.abs(d - 3.0) < 1e-20)
    }

    // ---- combinatorics ----

    @Test
    fun nCrAndNPr() {
        assertEquals("10", Fmt.plain(ev("5 nCr 2").v))
        assertEquals("20", Fmt.plain(ev("5 nPr 2").v))
        assertEquals("120", Fmt.plain(ev("5!").v))
    }

    @Test
    fun modAndPercent() {
        assertEquals("2", Fmt.plain(ev("17 mod 5").v))
        assertEquals("0.5", Fmt.plain(ev("50%").v))
    }

    // ---- parser ----

    @Test
    fun precedence() {
        assertEquals("14", Fmt.plain(ev("2+3*4").v))
        assertEquals("20", Fmt.plain(ev("(2+3)*4").v))
        assertEquals("14", Fmt.plain(ev("2(3+4)").v))
        assertEquals("-5", Fmt.plain(ev("-(2+3)").v))
        assertEquals("512", Fmt.plain(ev("2^3^2").v))
    }

    @Test
    fun unbalancedParensIsSyntaxError() {
        try {
            ev("(2+3")
            assertTrue(false)
        } catch (e: CalcError) {
            assertEquals(Msg.SYNTAX, e.message)
        }
    }

    @Test
    fun ansAndMemoryConstants() {
        val c = Ctx(deg = true, ans = BigDecimal("42"), mem = BigDecimal("7"))
        assertEquals("49", Fmt.plain(Expr.eval("Ans+M", c).v))
    }

    // ---- formatting ----

    @Test
    fun thousandSeparators() {
        assertEquals("1,234,567", Fmt.grouped("1234567"))
        assertEquals("-12,345.5", Fmt.grouped("-12345.5"))
        assertEquals("999", Fmt.grouped("999"))
    }

    @Test
    fun bigResultsAreTruncatedForDisplay() {
        val v = ev("2^100000")
        val shown = Fmt.shown(v.v)
        assertTrue(shown.truncated)
        assertEquals(30103, shown.digits)
        assertTrue(shown.text.contains("إجمالي 30103 رقم"))
        assertTrue(shown.text.startsWith("إجمالي"))
        assertTrue(shown.plain.length == 30103)
    }
}
