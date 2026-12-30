package com.moaz.hasba

import java.math.BigDecimal

/** Context for evaluation: angle mode and stored values. */
data class Ctx(val deg: Boolean, val ans: BigDecimal, val mem: BigDecimal)

private enum class T { NUM, IDENT, OP, LP, RP, COMMA, BANG, PCT, END }

private data class Tok(val t: T, val s: String)

object Expr {

    private val BINARY_WORDS = setOf("mod", "ncr", "npr", "root")

    fun normalize(s: String): String = s
        .replace("×", "*")
        .replace("÷", "/")
        .replace("−", "-")
        .replace("–", "-")
        .replace("π", "pi")
        .replace("ⁿ√", "root")
        .replace("√", "sqrt")
        .replace("∛", "cbrt")

    fun eval(input: String, ctx: Ctx): Val {
        val src = normalize(input)
        if (src.isBlank()) throw CalcError(Msg.EMPTY)
        val toks = lex(src)
        val p = Parser(toks, ctx)
        val v = p.parseExpr()
        if (!p.atEnd()) throw CalcError(Msg.SYNTAX)
        return v
    }

    private fun lex(s: String): List<Tok> {
        val out = ArrayList<Tok>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == ' ' || c == '\t' || c == '\n' -> i++
                c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> {
                    val st = i
                    var dots = 0
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                        if (s[i] == '.') dots++
                        i++
                    }
                    if (dots > 1) throw CalcError(Msg.SYNTAX)
                    var num = s.substring(st, i)
                    if (num.startsWith(".")) num = "0$num"
                    if (num.endsWith(".")) num = num.dropLast(1)
                    out.add(Tok(T.NUM, num))
                }
                c.isLetter() -> {
                    val st = i
                    while (i < s.length && s[i].isLetter()) i++
                    out.add(Tok(T.IDENT, s.substring(st, i).lowercase()))
                }
                c == '+' || c == '-' || c == '*' || c == '/' || c == '^' -> {
                    out.add(Tok(T.OP, c.toString()))
                    i++
                }
                c == '(' -> { out.add(Tok(T.LP, "(")); i++ }
                c == ')' -> { out.add(Tok(T.RP, ")")); i++ }
                c == ',' -> { out.add(Tok(T.COMMA, ",")); i++ }
                c == '!' -> { out.add(Tok(T.BANG, "!")); i++ }
                c == '%' -> { out.add(Tok(T.PCT, "%")); i++ }
                else -> throw CalcError(Msg.SYNTAX)
            }
        }
        out.add(Tok(T.END, ""))
        return out
    }

    private class Parser(val toks: List<Tok>, val ctx: Ctx) {
        var i = 0

        fun peek(): Tok = toks[i]
        fun next(): Tok = toks[i++]
        fun atEnd(): Boolean = peek().t == T.END

        fun parseExpr(): Val {
            var acc = parseTerm()
            while (true) {
                val tk = peek()
                if (tk.t == T.OP && (tk.s == "+" || tk.s == "-")) {
                    next()
                    val rhs = parseTerm()
                    acc = if (tk.s == "+") {
                        Val(acc.v.add(rhs.v), acc.approx || rhs.approx)
                    } else {
                        Val(acc.v.subtract(rhs.v), acc.approx || rhs.approx)
                    }
                } else break
            }
            return acc
        }

        private fun startsPrimary(tk: Tok): Boolean = when (tk.t) {
            T.NUM, T.LP -> true
            T.IDENT -> !BINARY_WORDS.contains(tk.s)
            else -> false
        }

        fun parseTerm(): Val {
            var acc = parseUnary()
            while (true) {
                val tk = peek()
                if (tk.t == T.OP && (tk.s == "*" || tk.s == "/")) {
                    next()
                    val rhs = parseUnary()
                    acc = if (tk.s == "*") {
                        Val(acc.v.multiply(rhs.v), acc.approx || rhs.approx)
                    } else {
                        val d = BigMath.div(acc.v, rhs.v)
                        Val(d.v, d.approx || acc.approx || rhs.approx)
                    }
                } else if (tk.t == T.IDENT && BINARY_WORDS.contains(tk.s) && tk.s != "root") {
                    next()
                    val rhs = parseUnary()
                    acc = when (tk.s) {
                        "mod" -> BigMath.mod(acc.v, rhs.v)
                        "ncr" -> BigMath.nCr(acc.v, rhs.v)
                        else -> BigMath.nPr(acc.v, rhs.v)
                    }
                } else if (startsPrimary(tk)) {
                    val rhs = parseUnary()
                    acc = Val(acc.v.multiply(rhs.v), acc.approx || rhs.approx)
                } else break
            }
            return acc
        }

        fun parseUnary(): Val {
            val tk = peek()
            if (tk.t == T.OP && (tk.s == "-" || tk.s == "+")) {
                next()
                val v = parseUnary()
                return if (tk.s == "-") Val(v.v.negate(), v.approx) else v
            }
            return parsePower()
        }

        fun parsePower(): Val {
            val base = parsePostfix()
            val tk = peek()
            if (tk.t == T.OP && tk.s == "^") {
                next()
                val ex = parseUnary()
                val r = BigMath.pow(base.v, ex.v)
                return Val(r.v, r.approx || base.approx || ex.approx)
            }
            if (tk.t == T.IDENT && tk.s == "root") {
                next()
                val n = parseUnary()
                return BigMath.root(base.v, n.v)
            }
            return base
        }

        fun parsePostfix(): Val {
            var v = parsePrimary()
            while (true) {
                val tk = peek()
                if (tk.t == T.BANG) {
                    next()
                    v = BigMath.factorial(v.v)
                } else if (tk.t == T.PCT) {
                    next()
                    v = BigMath.percent(v.v)
                } else break
            }
            return v
        }

        fun parsePrimary(): Val {
            val tk = peek()
            when (tk.t) {
                T.NUM -> {
                    next()
                    return Val(BigDecimal(tk.s))
                }
                T.LP -> {
                    next()
                    val v = parseExpr()
                    if (peek().t != T.RP) throw CalcError(Msg.SYNTAX)
                    next()
                    return v
                }
                T.IDENT -> {
                    next()
                    val name = tk.s
                    if (peek().t == T.LP) {
                        next()
                        val args = ArrayList<Val>()
                        if (peek().t != T.RP) {
                            args.add(parseExpr())
                            while (peek().t == T.COMMA) {
                                next()
                                args.add(parseExpr())
                            }
                        }
                        if (peek().t != T.RP) throw CalcError(Msg.SYNTAX)
                        next()
                        return call(name, args)
                    }
                    return constant(name)
                }
                else -> throw CalcError(Msg.SYNTAX)
            }
        }

        private fun constant(name: String): Val = when (name) {
            "pi" -> Val(BigMath.PI, true)
            "e" -> Val(BigMath.E, true)
            "ans" -> Val(ctx.ans)
            "m" -> Val(ctx.mem)
            else -> throw CalcError(Msg.BAD_FUNC)
        }

        private fun one(name: String, args: List<Val>): BigDecimal {
            if (args.size != 1) throw CalcError(Msg.SYNTAX)
            return args[0].v
        }

        private fun call(name: String, args: List<Val>): Val {
            when (name) {
                "sqrt" -> return BigMath.sqrt(one(name, args))
                "cbrt" -> return BigMath.cbrt(one(name, args))
                "abs" -> return BigMath.abs(one(name, args))
                "floor" -> return BigMath.floor(one(name, args))
                "ceil" -> return BigMath.ceil(one(name, args))
                "round" -> return BigMath.round(one(name, args))
                "ln" -> return Val(BigMath.ln(one(name, args)), true)
                "log" -> {
                    val x = one(name, args)
                    if (x.signum() <= 0) throw CalcError(Msg.DOMAIN)
                    return Val(BigMath.log10(x), true)
                }
                "exp" -> return Val(BigMath.exp(one(name, args)), true)
                "sin" -> return trig(name, args, 0)
                "cos" -> return trig(name, args, 1)
                "tan" -> return trig(name, args, 2)
                "asin" -> return invTrig(name, args, 0)
                "acos" -> return invTrig(name, args, 1)
                "atan" -> return invTrig(name, args, 2)
                "sinh" -> return Val(BigMath.sinh(one(name, args)), true)
                "cosh" -> return Val(BigMath.cosh(one(name, args)), true)
                "tanh" -> return Val(BigMath.tanh(one(name, args)), true)
                "root" -> {
                    if (args.size != 2) throw CalcError(Msg.SYNTAX)
                    return BigMath.root(args[0].v, args[1].v)
                }
                else -> throw CalcError(Msg.BAD_FUNC)
            }
        }

        private fun trig(name: String, args: List<Val>, which: Int): Val {
            val x = one(name, args)
            val r = if (ctx.deg) BigMath.toRad(x) else x
            val v = when (which) {
                0 -> BigMath.sinRad(r)
                1 -> BigMath.cosRad(r)
                else -> BigMath.tanRad(r)
            }
            return Val(v, true)
        }

        private fun invTrig(name: String, args: List<Val>, which: Int): Val {
            val x = one(name, args)
            val rad = when (which) {
                0 -> BigMath.asin(x)
                1 -> BigMath.acos(x)
                else -> BigMath.atan(x)
            }
            val v = if (ctx.deg) BigMath.toDeg(rad) else rad
            return Val(v, true)
        }
    }
}
