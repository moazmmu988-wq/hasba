package com.moaz.hasba

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.math.BigDecimal
import java.security.MessageDigest
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val BG = 0xFF0B0B0F.toInt()
    private val CARD = 0xFF15151C.toInt()
    private val KEY = 0xFF1C1C25.toInt()
    private val KEY_OP = 0xFF26262F.toInt()
    private val GOLD = 0xFFE8B65A.toInt()
    private val TEXT = 0xFFF2F2F7.toInt()
    private val MUTED = 0xFF8A8A99.toInt()

    private lateinit var store: Store
    private lateinit var exprText: TextView
    private lateinit var resultText: TextView
    private lateinit var statusText: TextView
    private lateinit var degButton: TextView
    private lateinit var tab1: TextView
    private lateinit var tab2: TextView
    private lateinit var pad1: LinearLayout
    private lateinit var pad2: LinearLayout

    private var expr: String = ""
    private var lastPlain: String = "0"
    private var lastApprox: Boolean = false
    private var lastMs: Long = -1
    private var justEvaluated: Boolean = false
    private var page: Int = 1

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var busy = false

    private lateinit var fontRegular: Typeface
    private lateinit var fontBold: Typeface

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        fontRegular = Typeface.createFromAsset(assets, "fonts/tajawal_regular.ttf")
        fontBold = Typeface.createFromAsset(assets, "fonts/tajawal_bold.ttf")
        expr = store.expression
        lastPlain = store.ans
        buildUi()
        refreshExpr()
        showResult(BigDecimal(lastPlain), false)
        setPage(1)
        updateDegLabel()
        Log.i(
            TAG,
            "OPEN deg=${if (store.deg) 1 else 0} ans_sha=${sha(lastPlain)} ans_digits=${Fmt.digitCount(lastPlain)} " +
                "mem_sha=${sha(store.memory)} hist=${store.history().size} expr_len=${expr.length}"
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdownNow()
    }

    // ---------------- UI ----------------

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radius).toFloat()
        return d
    }

    private fun keyBg(color: Int): RippleDrawable {
        val base = rounded(color, 14)
        return RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        t.setTextColor(color)
        t.typeface = if (bold) fontBold else fontRegular
        return t
    }

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(BG)
        root.setPadding(dp(10), dp(8), dp(10), dp(8))
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL

        // header
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val title = label("حاسبة", 20f, GOLD, true)
        title.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        header.addView(title)

        degButton = chip("DEG")
        degButton.contentDescription = "k:deg"
        degButton.setOnClickListener { toggleDeg() }
        header.addView(degButton)

        val histChip = chip("السجل")
        histChip.contentDescription = "k:hist"
        histChip.setOnClickListener { showHistory() }
        header.addView(histChip)
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)))

        // display card
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(CARD, 18)
        card.setPadding(dp(12), dp(10), dp(12), dp(10))

        exprText = label("", 15f, MUTED)
        exprText.layoutDirection = View.LAYOUT_DIRECTION_LTR
        exprText.textDirection = View.TEXT_DIRECTION_LTR
        exprText.gravity = Gravity.RIGHT
        exprText.maxLines = 2
        exprText.ellipsize = TextUtils.TruncateAt.START
        card.addView(exprText)

        val scroller = ScrollView(this)
        scroller.isVerticalScrollBarEnabled = true
        resultText = label("0", 30f, GOLD, true)
        resultText.layoutDirection = View.LAYOUT_DIRECTION_LTR
        resultText.textDirection = View.TEXT_DIRECTION_LTR
        resultText.gravity = Gravity.RIGHT
        resultText.setTextIsSelectable(true)
        resultText.gravity = Gravity.BOTTOM or Gravity.RIGHT
        resultText.minHeight = dp(92)
        scroller.addView(resultText, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(scroller, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100)))

        val statusRow = LinearLayout(this)
        statusRow.orientation = LinearLayout.HORIZONTAL
        statusRow.gravity = Gravity.CENTER_VERTICAL
        statusText = label("", 12f, MUTED)
        statusText.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        statusRow.addView(statusText)
        val copy = chip("نسخ")
        copy.contentDescription = "k:copy"
        copy.setOnClickListener { copyResult() }
        statusRow.addView(copy)
        card.addView(statusRow)

        root.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // memory row
        val memRow = LinearLayout(this)
        memRow.orientation = LinearLayout.HORIZONTAL
        for ((text, desc, act) in listOf(
            Triple("MC", "k:mc", "mc"),
            Triple("MR", "k:mr", "mr"),
            Triple("M+", "k:mplus", "mplus"),
            Triple("M-", "k:mminus", "mminus")
        )) {
            val b = smallKey(text, desc)
            b.setOnClickListener { memoryAction(act) }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            lp.setMargins(dp(3), 0, dp(3), 0)
            memRow.addView(b, lp)
        }
        val memLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))
        memLp.topMargin = dp(6)
        root.addView(memRow, memLp)

        // tabs
        val tabRow = LinearLayout(this)
        tabRow.orientation = LinearLayout.HORIZONTAL
        tab1 = tabButton("أساسي", "k:tab1")
        tab2 = tabButton("دوال", "k:tab2")
        tab1.setOnClickListener { setPage(1) }
        tab2.setOnClickListener { setPage(2) }
        tabRow.addView(tab1, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        tabRow.addView(tab2, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        val tabLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36))
        tabLp.topMargin = dp(6)
        root.addView(tabRow, tabLp)

        // pads
        pad1 = buildPad(pageOne())
        pad2 = buildPad(pageTwo())
        val padLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        padLp.topMargin = dp(4)
        root.addView(pad1, padLp)
        root.addView(pad2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // equals
        val eq = TextView(this)
        eq.text = "="
        eq.contentDescription = "k:eq"
        eq.gravity = Gravity.CENTER
        eq.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        eq.typeface = fontBold
        eq.setTextColor(0xFF121216.toInt())
        eq.background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(GOLD, 16), null)
        eq.isClickable = true
        eq.setOnClickListener { evaluate() }
        val eqLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
        eqLp.topMargin = dp(6)
        root.addView(eq, eqLp)

        setContentView(root)
    }

    private fun chip(text: String): TextView {
        val t = label(text, 13f, GOLD, true)
        t.gravity = Gravity.CENTER
        t.background = rounded(KEY_OP, 12)
        t.setPadding(dp(12), dp(6), dp(12), dp(6))
        t.isClickable = true
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(dp(4), 0, 0, 0)
        t.layoutParams = lp
        return t
    }

    private fun smallKey(text: String, desc: String): TextView {
        val t = label(text, 13f, TEXT, true)
        t.gravity = Gravity.CENTER
        t.contentDescription = desc
        t.background = keyBg(KEY_OP)
        t.isClickable = true
        return t
    }

    private fun tabButton(text: String, desc: String): TextView {
        val t = label(text, 14f, MUTED, true)
        t.gravity = Gravity.CENTER
        t.contentDescription = desc
        t.isClickable = true
        return t
    }

    private class K(val label: String, val desc: String, val text: String, val wrap: String, val kind: Int)

    private fun key(label: String, desc: String, text: String = "", wrap: String = "", kind: Int = 0) =
        K(label, desc, text, wrap, kind)

    private fun pageOne(): List<List<K>> = listOf(
        listOf(key("C", "k:clear", kind = 1), key("مسح", "k:back", kind = 2), key("(", "k:lpar", "("), key(")", "k:rpar", ")"), key("÷", "k:div", "÷", kind = 3), key("^", "k:pow", "^", kind = 3)),
        listOf(key("7", "k:7", "7"), key("8", "k:8", "8"), key("9", "k:9", "9"), key("×", "k:mul", "×", kind = 3), key("√", "k:sqrt", wrap = "√("), key("∛", "k:cbrt", wrap = "∛(")),
        listOf(key("4", "k:4", "4"), key("5", "k:5", "5"), key("6", "k:6", "6"), key("−", "k:sub", "−", kind = 3), key("%", "k:pct", "%"), key("x!", "k:fact", "!")),
        listOf(key("1", "k:1", "1"), key("2", "k:2", "2"), key("3", "k:3", "3"), key("+", "k:add", "+", kind = 3), key("mod", "k:mod", " mod ", kind = 3), key("1/x", "k:inv", wrap = "1/(")),
        listOf(key("0", "k:0", "0"), key(".", "k:dot", "."), key("Ans", "k:ans", "Ans"), key("π", "k:pi", "π"), key("e", "k:e", "e"), key("ⁿ√", "k:nroot", " root ", kind = 3)),
        listOf(key("sin", "k:sin", wrap = "sin("), key("cos", "k:cos", wrap = "cos("), key("tan", "k:tan", wrap = "tan("), key("sin⁻¹", "k:asin", wrap = "asin("), key("cos⁻¹", "k:acos", wrap = "acos("), key("tan⁻¹", "k:atan", wrap = "atan("))
    )

    private fun pageTwo(): List<List<K>> = listOf(
        listOf(key("C", "k:clear2", kind = 1), key("مسح", "k:back2", kind = 2), key("(", "k:lpar2", "("), key(")", "k:rpar2", ")"), key("÷", "k:div2", "÷", kind = 3), key("^", "k:pow2", "^", kind = 3)),
        listOf(key("7", "k:7b", "7"), key("8", "k:8b", "8"), key("9", "k:9b", "9"), key("×", "k:mul2", "×", kind = 3), key("ln", "k:ln", wrap = "ln("), key("log", "k:log", wrap = "log(")),
        listOf(key("4", "k:4b", "4"), key("5", "k:5b", "5"), key("6", "k:6b", "6"), key("−", "k:sub2", "−", kind = 3), key("exp", "k:exp", wrap = "exp("), key("abs", "k:abs", wrap = "abs(")),
        listOf(key("1", "k:1b", "1"), key("2", "k:2b", "2"), key("3", "k:3b", "3"), key("+", "k:add2", "+", kind = 3), key("nCr", "k:ncr", " nCr ", kind = 3), key("nPr", "k:npr", " nPr ", kind = 3)),
        listOf(key("0", "k:0b", "0"), key(".", "k:dot2", "."), key("Ans", "k:ans2", "Ans"), key("π", "k:pi2", "π"), key("e", "k:e2", "e"), key("mod", "k:mod2", " mod ", kind = 3)),
        listOf(key("sinh", "k:sinh", wrap = "sinh("), key("cosh", "k:cosh", wrap = "cosh("), key("tanh", "k:tanh", wrap = "tanh("), key("floor", "k:floor", wrap = "floor("), key("ceil", "k:ceil", wrap = "ceil("), key("round", "k:round", wrap = "round("))
    )

    private fun buildPad(rows: List<List<K>>): LinearLayout {
        val pad = LinearLayout(this)
        pad.orientation = LinearLayout.VERTICAL
        for (row in rows) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            for (k in row) {
                val b = TextView(this)
                b.text = k.label
                b.contentDescription = k.desc
                b.gravity = Gravity.CENTER
                val isDigit = k.text.length == 1 && k.text[0].isDigit() || k.desc == "k:dot"
                b.setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    when {
                        isDigit -> 21f
                        k.label.length > 4 -> 10f
                        k.kind == 3 -> 17f
                        k.label.length > 3 -> 12f
                        else -> 15f
                    }
                )
                b.typeface = fontRegular
                b.setTextColor(if (k.kind == 3) GOLD else TEXT)
                b.background = keyBg(if (k.kind == 3) KEY_OP else KEY)
                b.isClickable = true
                b.setOnClickListener { onKey(k) }
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                lp.setMargins(dp(3), dp(3), dp(3), dp(3))
                r.addView(b, lp)
            }
            val rlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            rlp.setMargins(0, dp(1), 0, dp(1))
            pad.addView(r, rlp)
        }
        return pad
    }

    private fun setPage(p: Int) {
        page = p
        pad1.visibility = if (p == 1) View.VISIBLE else View.GONE
        pad2.visibility = if (p == 2) View.VISIBLE else View.GONE
        tab1.setTextColor(if (p == 1) GOLD else MUTED)
        tab2.setTextColor(if (p == 2) GOLD else MUTED)
        tab1.background = if (p == 1) rounded(KEY_OP, 12) else null
        tab2.background = if (p == 2) rounded(KEY_OP, 12) else null
        Log.i(TAG, "PAGE $p")
    }

    // ---------------- keys ----------------

    private fun endsWithValue(): Boolean {
        if (expr.isEmpty()) return false
        val c = expr.last()
        if (c.isDigit() || c == ')' || c == '!' || c == '%' || c == 'π') return true
        return expr.endsWith("Ans") || expr.endsWith("pi") || expr.endsWith("e") && expr.length > 1 && !expr[expr.length - 2].isLetter()
    }

    private fun onKey(k: K) {
        when (k.kind) {
            1 -> { expr = ""; lastPlain = "0"; justEvaluated = false; showResult(BigDecimal.ZERO, false); statusText.text = "" }
            2 -> backspace()
            else -> {
                if (k.wrap.isNotEmpty()) {
                    if (justEvaluated) { expr = "" }
                    expr = if (expr.isNotEmpty() && endsWithValue()) k.wrap + expr + ")" else expr + k.wrap
                } else {
                    if (justEvaluated) {
                        val numericStart = k.text.isNotEmpty() && (k.text[0].isDigit() || k.text[0] == '.' ||
                            k.text == "Ans" || k.text == "π" || k.text == "e" || k.text == "(")
                        expr = if (numericStart) "" else if (Fmt.digitCount(lastPlain) > 1000) "Ans" else lastPlain
                    }
                    expr += k.text
                }
                justEvaluated = false
            }
        }
        refreshExpr()
    }

    private fun backspace() {
        if (expr.isEmpty()) return
        val tokens = listOf(
            "sinh(", "cosh(", "tanh(", "asin(", "acos(", "atan(",
            "sqrt(", "cbrt(", "floor(", "ceil(", "round(", "abs(", "exp(",
            "sin(", "cos(", "tan(", "log(", "ln(", "root(", "Ans", " nCr ", " nPr ", " mod ", " root ", "π"
        )
        var cut = 1
        for (t in tokens) {
            if (expr.endsWith(t)) { cut = t.length; break }
        }
        expr = expr.dropLast(cut)
        justEvaluated = false
    }

    private fun refreshExpr() {
        exprText.text = if (expr.isEmpty()) " " else expr
        store.expression = expr
    }

    private fun toggleDeg() {
        store.deg = !store.deg
        updateDegLabel()
        Log.i(TAG, "DEG ${if (store.deg) 1 else 0}")
    }

    private fun updateDegLabel() {
        degButton.text = if (store.deg) "DEG" else "RAD"
        degButton.setTextColor(if (store.deg) GOLD else 0xFF7FB6E8.toInt())
    }

    // ---------------- memory ----------------

    private fun memoryAction(act: String) {
        when (act) {
            "mc" -> {
                store.memory = "0"
                reportMemory(act)
            }
            "mr" -> {
                val m = store.memory
                if (justEvaluated) { expr = ""; justEvaluated = false }
                expr += (if (Fmt.digitCount(m) > 1000) "M" else m)
                refreshExpr()
                reportMemory(act)
            }
            else -> {
                val e = expr.trim()
                if (e.isEmpty()) {
                    applyMemory(act, lastPlain)
                    return
                }
                if (busy) return
                busy = true
                val ctx = Ctx(store.deg, store.ansValue(), store.memValue())
                worker.execute {
                    var plain: String? = null
                    var err: String? = null
                    try {
                        val v = Expr.eval(e, ctx)
                        val shown = if (v.approx) v.v.round(BigMath.MC50) else v.v
                        plain = Fmt.plain(shown)
                    } catch (ce: CalcError) {
                        err = ce.message
                    } catch (t: Throwable) {
                        err = Msg.SYNTAX
                    }
                    handler.post {
                        busy = false
                        val p = plain
                        if (p == null) showError(err ?: Msg.SYNTAX) else applyMemory(act, p)
                    }
                }
            }
        }
    }

    private fun applyMemory(act: String, value: String) {
        val cur = try { BigDecimal(value) } catch (e: Exception) { BigDecimal.ZERO }
        store.memory = Fmt.plain(
            if (act == "mplus") store.memValue().add(cur) else store.memValue().subtract(cur)
        )
        reportMemory(act)
    }

    private fun reportMemory(act: String) {
        Log.i(TAG, "MEM act=$act value_sha=${sha(store.memory)} value_len=${store.memory.length}")
        Toast.makeText(this, "الذاكرة: ${Fmt.short(Fmt.grouped(store.memory), 24)}", Toast.LENGTH_SHORT).show()
    }

    // ---------------- evaluate ----------------

    private fun evaluate() {
        if (busy) return
        val e = expr.trim()
        if (e.isEmpty()) {
            showError(Msg.EMPTY)
            return
        }
        busy = true
        statusText.text = "بحسب…"
        val deg = store.deg
        val ctx = Ctx(deg, store.ansValue(), store.memValue())
        worker.execute {
            val t0 = System.nanoTime()
            try {
                val v = Expr.eval(e, ctx)
                val ms = (System.nanoTime() - t0) / 1_000_000
                // approximate results are shown to 50 significant digits, exact ones keep every digit
                val shownValue = if (v.approx) v.v.round(BigMath.MC50) else v.v
                val plain = Fmt.plain(shownValue)
                handler.post { onResult(e, Val(shownValue, v.approx), plain, ms) }
            } catch (ce: CalcError) {
                val ms = (System.nanoTime() - t0) / 1_000_000
                handler.post {
                    busy = false
                    showError(ce.message ?: Msg.SYNTAX)
                    Log.i(TAG, "ERROR expr=${safe(e)} msg=${safe(ce.message ?: "")} ms=$ms")
                }
            } catch (t: Throwable) {
                val ms = (System.nanoTime() - t0) / 1_000_000
                handler.post {
                    busy = false
                    showError(Msg.SYNTAX)
                    Log.i(TAG, "ERROR expr=${safe(e)} msg=throwable:${safe(t.javaClass.simpleName)} ms=$ms")
                }
            }
        }
    }

    private fun onResult(e: String, v: Val, plain: String, ms: Long) {
        busy = false
        justEvaluated = true
        lastPlain = plain
        lastApprox = v.approx
        lastMs = ms
        store.ans = plain
        showResult(v.v, v.approx)
        val digits = Fmt.digitCount(plain)
        val truncated = digits > Fmt.MAX_SHOWN_DIGITS
        statusText.text = buildString {
            append("$ms م.ث · $digits رقم")
            if (truncated) append(" · أول ${Fmt.HEAD} وآخر ${Fmt.TAIL}")
            if (v.approx) append(" · تقريبي")
        }
        store.pushHistory(e, plain)
        Log.i(
            TAG,
            "RESULT expr=${safe(e)} sha=${sha(plain)} digits=$digits ms=$ms approx=${if (v.approx) 1 else 0} head=${safe(plain.take(24))} tail=${safe(plain.takeLast(24))} hist=${store.history().size}"
        )
    }

    private fun showResult(v: BigDecimal, approx: Boolean) {
        val shown = Fmt.shown(v)
        resultText.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (shown.truncated) 22f else 30f)
        resultText.text = if (approx && !shown.truncated) "≈ " + shown.text else shown.text
    }

    private fun showError(msg: String) {
        resultText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        resultText.text = msg
        statusText.text = "خطأ"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun copyResult() {
        val text = lastPlain
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("hasba", text))
        Toast.makeText(this, "اتنسخ ${Fmt.digitCount(text)} رقم", Toast.LENGTH_SHORT).show()
        Log.i(TAG, "COPY sha=${sha(text)} len=${text.length}")
    }

    // ---------------- history ----------------

    private fun showHistory() {
        val list = store.history()
        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(dp(8), dp(8), dp(8), dp(8))
        container.setBackgroundColor(CARD)
        val sv = ScrollView(this)
        val inner = LinearLayout(this)
        inner.orientation = LinearLayout.VERTICAL
        if (list.isEmpty()) {
            val empty = label("مفيش عمليات لسه", 14f, MUTED)
            empty.setPadding(dp(12), dp(20), dp(12), dp(20))
            inner.addView(empty)
        } else {
            for ((idx, h) in list.withIndex()) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.VERTICAL
                row.setPadding(dp(12), dp(10), dp(12), dp(10))
                row.background = rounded(KEY, 12)
                val e = label(Fmt.short(h.expr, 40), 13f, MUTED)
                e.layoutDirection = View.LAYOUT_DIRECTION_LTR
                e.textDirection = View.TEXT_DIRECTION_LTR
                e.gravity = Gravity.RIGHT
                val r = label(Fmt.short(Fmt.grouped(h.result), 42), 15f, TEXT, true)
                r.layoutDirection = View.LAYOUT_DIRECTION_LTR
                r.textDirection = View.TEXT_DIRECTION_LTR
                r.gravity = Gravity.RIGHT
                row.addView(e)
                row.addView(r)
                row.contentDescription = "k:histitem$idx"
                row.isClickable = true
                row.setOnClickListener { reuse(h, idx) }
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.setMargins(0, dp(4), 0, dp(4))
                inner.addView(row, lp)
            }
        }
        sv.addView(inner)
        container.addView(sv)
        val dlg = AlertDialog.Builder(this)
            .setTitle("آخر ${list.size} عملية")
            .setView(container)
            .setNegativeButton("قفل", null)
            .create()
        dialogRef = dlg
        dlg.show()
        dlg.window?.setBackgroundDrawable(rounded(CARD, 20))
        Log.i(TAG, "HISTOPEN n=${list.size}")
    }

    private fun reuse(h: HistEntry, idx: Int) {
        val val1 = h.result
        expr = if (Fmt.digitCount(val1) > 1000) "Ans" else val1
        justEvaluated = false
        refreshExpr()
        Log.i(TAG, "HISTREUSE i=$idx value_sha=${sha(val1)} len=${val1.length}")
        try {
            dialogRef?.dismiss()
        } catch (e: Exception) {
            // dialog already gone
        }
    }

    private var dialogRef: AlertDialog? = null

    // ---------------- helpers ----------------

    private fun safe(s: String): String = s.replace(" ", "_").replace("\n", " ")

    private fun sha(s: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val d = md.digest(s.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (b in d) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    companion object {
        const val TAG = "Hasba"
    }
}
