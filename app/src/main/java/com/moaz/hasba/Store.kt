package com.moaz.hasba

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

data class HistEntry(val expr: String, val result: String)

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("hasba", Context.MODE_PRIVATE)

    var expression: String
        get() = sp.getString("expr", "") ?: ""
        set(v) = sp.edit().putString("expr", v).apply()

    var ans: String
        get() = sp.getString("ans", "0") ?: "0"
        set(v) = sp.edit().putString("ans", v).apply()

    var memory: String
        get() = sp.getString("mem", "0") ?: "0"
        set(v) = sp.edit().putString("mem", v).apply()

    var deg: Boolean
        get() = sp.getBoolean("deg", true)
        set(v) = sp.edit().putBoolean("deg", v).apply()

    fun history(): MutableList<HistEntry> {
        val out = ArrayList<HistEntry>()
        val raw = sp.getString("hist", "[]") ?: "[]"
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(HistEntry(o.optString("e"), o.optString("r")))
            }
        } catch (e: Exception) {
            // corrupt history is dropped, not fatal
        }
        return out
    }

    fun pushHistory(expr: String, result: String) {
        val list = history()
        list.removeAll { it.expr == expr && it.result == result }
        list.add(0, HistEntry(expr, result))
        while (list.size > 50) list.removeAt(list.size - 1)
        val arr = JSONArray()
        for (h in list) {
            arr.put(JSONObject().put("e", h.expr).put("r", h.result))
        }
        sp.edit().putString("hist", arr.toString()).apply()
    }

    fun clearHistory() = sp.edit().putString("hist", "[]").apply()

    fun ansValue(): BigDecimal = try { BigDecimal(ans) } catch (e: Exception) { BigDecimal.ZERO }
    fun memValue(): BigDecimal = try { BigDecimal(memory) } catch (e: Exception) { BigDecimal.ZERO }
}
