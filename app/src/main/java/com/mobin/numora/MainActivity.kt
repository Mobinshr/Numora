package com.mobin.numora

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

class MainActivity : android.app.Activity() {

    private lateinit var expressionView: TextView
    private lateinit var resultView: TextView
    private lateinit var preferences: android.content.SharedPreferences

    private var expression = ""
    private var lastEvaluated = false
    private var lastResult = "0"

    // Reuse the formatter instead of allocating it on every keypad tap.
    private val numberFormatter by lazy(LazyThreadSafetyMode.NONE) {
        DecimalFormat("#,##0.##########", DecimalFormatSymbols(Locale.US)).apply {
            isGroupingUsed = true
        }
    }

    private val backgroundColor = Color.rgb(11, 16, 32)
    private val surfaceColor = Color.rgb(20, 29, 48)
    private val raisedColor = Color.rgb(31, 43, 66)
    private val accentColor = Color.rgb(109, 224, 208)
    private val primaryText = Color.rgb(245, 247, 252)
    private val secondaryText = Color.rgb(144, 158, 181)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = getSharedPreferences("numora_data", Context.MODE_PRIVATE)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        window.decorView.systemUiVisibility = 0
        setContentView(createScreen())
        renderDisplay()
    }

    private fun createScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setBackgroundColor(backgroundColor)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        brand.addView(TextView(this).apply {
            text = "Numora"
            textSize = 25f
            setTextColor(primaryText)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.01f
        })
        brand.addView(TextView(this).apply {
            text = "ماشین‌حساب هوشمند"
            textSize = 12f
            setTextColor(secondaryText)
        })
        header.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val historyButton = smallAction("↶", "تاریخچه") { showHistory() }
        header.addView(historyButton, LinearLayout.LayoutParams(dp(48), dp(46)).apply {
            marginStart = dp(8)
        })
        root.addView(header, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(58)
        ))

        val displayCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = rounded(surfaceColor, dp(26))
        }
        val displayTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        displayTop.addView(TextView(this).apply {
            text = "محاسبه شما"
            textSize = 13f
            setTextColor(secondaryText)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val eraseButton = smallAction("⌫", "حذف آخرین رقم") { deleteLast() }
        displayTop.addView(eraseButton, LinearLayout.LayoutParams(dp(42), dp(38)))
        val copyButton = smallAction("کپی", "کپی نتیجه") { copyResult() }
        displayTop.addView(copyButton, LinearLayout.LayoutParams(dp(58), dp(38)).apply {
            marginStart = dp(7)
        })
        displayCard.addView(displayTop)

        expressionView = TextView(this).apply {
            text = "0"
            textSize = 22f
            setTextColor(primaryText)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            maxLines = 2
            setPadding(0, dp(24), 0, dp(8))
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        displayCard.addView(expressionView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        resultView = TextView(this).apply {
            text = "= 0"
            textSize = 36f
            setTextColor(accentColor)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            maxLines = 1
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        displayCard.addView(resultView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(58)
        ))
        root.addView(displayCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply {
            topMargin = dp(18)
            bottomMargin = dp(18)
        })

        val modeLabel = TextView(this).apply {
            text = "استاندارد"
            textSize = 13f
            setTextColor(secondaryText)
            setPadding(dp(4), 0, 0, dp(10))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        root.addView(modeLabel)

        val rows = listOf(
            listOf("AC", "()", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("±", "0", ".", "=")
        )

        val keypad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        rows.forEach { row ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            row.forEach { key ->
                val button = calculatorButton(key)
                rowLayout.addView(button, LinearLayout.LayoutParams(
                    0, dp(62), 1f
                ).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                    bottomMargin = dp(8)
                })
            }
            keypad.addView(rowLayout)
        }
        root.addView(keypad, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        root.addView(TextView(this).apply {
            text = "NUMORA  •  SIMPLE, CLEAR, PRECISE"
            textSize = 9f
            letterSpacing = 0.12f
            setTextColor(Color.rgb(89, 105, 132))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(2))
        })

        return root
    }

    private fun calculatorButton(label: String): TextView {
        val isEquals = label == "="
        val isOperator = label in listOf("÷", "×", "−", "+", "%", "()", "±")
        val isUtility = label == "AC"
        val fill = when {
            isEquals -> accentColor
            isUtility -> Color.rgb(55, 66, 88)
            isOperator -> raisedColor
            else -> surfaceColor
        }
        val text = if (isEquals) backgroundColor else primaryText

        return TextView(this).apply {
            this.text = label
            textSize = if (label == "AC") 17f else 23f
            setTextColor(text)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = rounded(fill, dp(20))
            isClickable = true
            isFocusable = true
            setOnClickListener { onKey(label) }
        }
    }

    private fun smallAction(label: String, description: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            contentDescription = description
            textSize = if (label == "کپی") 12f else 20f
            setTextColor(if (label == "کپی") accentColor else primaryText)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = rounded(raisedColor, dp(14))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
    }

    private fun onKey(key: String) {
        when (key) {
            "AC" -> {
                expression = ""
                lastEvaluated = false
            }
            "=" -> calculateAndCommit()
            "⌫" -> deleteLast()
            "()" -> {
                if (lastEvaluated) lastEvaluated = false
                val opens = expression.count { it == '(' }
                val closes = expression.count { it == ')' }
                expression += if (opens > closes) ")" else "("
            }
            "±" -> toggleSign()
            "%" -> {
                if (expression.lastOrNull()?.isDigit() == true || expression.endsWith(")")) {
                    if (lastEvaluated) lastEvaluated = false
                    expression += "%"
                }
            }
            "." -> appendDecimal()
            "+", "−", "×", "÷" -> appendOperator(key)
            else -> appendDigit(key)
        }
        renderDisplay()
    }

    private fun appendDigit(digit: String) {
        if (lastEvaluated) {
            expression = ""
            lastEvaluated = false
        }
        if (expression == "0") expression = ""
        expression += digit
    }

    private fun appendDecimal() {
        if (lastEvaluated) {
            expression = ""
            lastEvaluated = false
        }
        val currentNumber = expression.takeLastWhile { it.isDigit() || it == '.' }
        if (!currentNumber.contains('.')) {
            expression += if (currentNumber.isEmpty()) "0." else "."
        }
    }

    private fun appendOperator(operator: String) {
        if (expression.isEmpty()) {
            if (operator == "−") expression = "−"
            return
        }
        if (lastEvaluated) lastEvaluated = false
        val last = expression.last()
        if (last == '+' || last == '−' || last == '×' || last == '÷') {
            if (operator == "−" && last != '−') {
                expression += operator
            } else {
                expression = expression.dropLast(1) + operator
            }
        } else if (last.isDigit() || last == ')' || last == '%') {
            expression += operator
        } else if (operator == "−" && last == '(') {
            expression += operator
        }
    }

    private fun toggleSign() {
        if (lastEvaluated) lastEvaluated = false
        if (expression.isEmpty()) {
            expression = "−"
            return
        }
        val end = expression.length
        var start = end
        while (start > 0 && (expression[start - 1].isDigit() || expression[start - 1] == '.')) {
            start--
        }
        if (start < end) {
            val previousIsUnaryMinus = start > 0 && expression[start - 1] == '−' &&
                (start == 1 || expression[start - 2] == '+' || expression[start - 2] == '−' ||
                    expression[start - 2] == '×' || expression[start - 2] == '÷' || expression[start - 2] == '(')
            expression = if (previousIsUnaryMinus) {
                expression.removeRange(start - 1, start)
            } else {
                expression.substring(0, start) + "−" + expression.substring(start)
            }
        } else {
            expression += "×(−1)"
        }
    }

    private fun deleteLast() {
        if (lastEvaluated) {
            expression = ""
            lastEvaluated = false
        } else if (expression.isNotEmpty()) {
            expression = expression.dropLast(1)
        }
        renderDisplay()
    }

    private fun calculateAndCommit() {
        if (expression.isBlank()) return
        try {
            val value = ExpressionParser(expression).parse()
            val formatted = formatNumber(value)
            addHistory(expression, formatted)
            expression = formatted.replace(",", "")
            lastResult = formatted
            lastEvaluated = true
        } catch (_: Exception) {
            Toast.makeText(this, "عبارت ریاضی معتبر نیست", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderDisplay() {
        expressionView.text = if (expression.isEmpty()) "0" else expression

        // Avoid parsing incomplete input (for example, immediately after an operator).
        if (lastEvaluated) {
            resultView.text = "= $lastResult"
            return
        }
        if (expression.isBlank()) {
            resultView.text = "= 0"
            return
        }
        if (!isPreviewReady(expression)) {
            resultView.text = " "
            return
        }

        val preview = try {
            formatNumber(ExpressionParser(expression).parse())
        } catch (_: Exception) {
            ""
        }
        resultView.text = if (preview.isEmpty()) " " else "= $preview"
    }

    private fun isPreviewReady(value: String): Boolean {
        var depth = 0
        for (character in value) {
            when (character) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth < 0) return false
                }
            }
        }
        val last = value.lastOrNull() ?: return false
        return depth == 0 && (last.isDigit() || last == ')' || last == '%')
    }

    private fun formatNumber(number: Double): String {
        if (!number.isFinite()) throw ArithmeticException("Non-finite result")
        val safe = if (abs(number) < 0.0000000001) 0.0 else number
        return numberFormatter.format(safe)
    }

    private fun addHistory(input: String, output: String) {
        val history = try {
            JSONArray(preferences.getString("history", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        val updated = JSONArray()
        updated.put(JSONObject().put("input", input).put("output", output))
        for (i in 0 until minOf(history.length(), 29)) {
            updated.put(history.getJSONObject(i))
        }
        preferences.edit().putString("history", updated.toString()).apply()
    }

    private fun showHistory() {
        val history = try {
            JSONArray(preferences.getString("history", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        if (history.length() == 0) {
            Toast.makeText(this, "هنوز محاسبه‌ای ثبت نشده است", Toast.LENGTH_SHORT).show()
            return
        }

        val entries = Array(history.length()) { index ->
            val item = history.getJSONObject(index)
            "${item.optString("input")}\n= ${item.optString("output")}"
        }
        AlertDialog.Builder(this)
            .setTitle("تاریخچه محاسبات")
            .setItems(entries) { _, which ->
                val item = history.getJSONObject(which)
                expression = item.optString("input")
                lastEvaluated = false
                renderDisplay()
            }
            .setNeutralButton("پاک کردن تاریخچه") { _, _ ->
                preferences.edit().remove("history").apply()
                Toast.makeText(this, "تاریخچه پاک شد", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("بستن", null)
            .show()
    }

    private fun copyResult() {
        val value = if (lastEvaluated) lastResult else {
            try {
                formatNumber(ExpressionParser(expression).parse())
            } catch (_: Exception) {
                ""
            }
        }
        if (value.isBlank()) {
            Toast.makeText(this, "نتیجه‌ای برای کپی وجود ندارد", Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Numora result", value))
        Toast.makeText(this, "نتیجه کپی شد", Toast.LENGTH_SHORT).show()
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}

private class ExpressionParser(source: String) {
    private val input = buildString(source.length) {
        for (character in source) {
            when (character) {
                '×' -> append('*')
                '÷' -> append('/')
                '−' -> append('-')
                ' ' -> Unit
                else -> append(character)
            }
        }
    }
    private var position = 0

    fun parse(): Double {
        val value = parseExpression()
        if (position != input.length) throw IllegalArgumentException("Unexpected token")
        if (!value.isFinite()) throw ArithmeticException("Invalid result")
        return value
    }

    private fun parseExpression(): Double {
        var value = parseTerm()
        while (position < input.length) {
            value = when (input[position]) {
                '+' -> {
                    position++
                    value + parseTerm()
                }
                '-' -> {
                    position++
                    value - parseTerm()
                }
                else -> return value
            }
        }
        return value
    }

    private fun parseTerm(): Double {
        var value = parseUnary()
        while (position < input.length) {
            value = when (input[position]) {
                '*' -> {
                    position++
                    value * parseUnary()
                }
                '/' -> {
                    position++
                    val divisor = parseUnary()
                    if (divisor == 0.0) throw ArithmeticException("Division by zero")
                    value / divisor
                }
                else -> return value
            }
        }
        return value
    }

    private fun parseUnary(): Double {
        if (position < input.length && input[position] == '+') {
            position++
            return parseUnary()
        }
        if (position < input.length && input[position] == '-') {
            position++
            return -parseUnary()
        }
        var value = parsePrimary()
        while (position < input.length && input[position] == '%') {
            position++
            value /= 100.0
        }
        return value
    }

    private fun parsePrimary(): Double {
        if (position >= input.length) throw IllegalArgumentException("Missing value")
        if (input[position] == '(') {
            position++
            val value = parseExpression()
            if (position >= input.length || input[position] != ')') {
                throw IllegalArgumentException("Missing closing parenthesis")
            }
            position++
            return value
        }

        val start = position
        var dots = 0
        while (position < input.length &&
            (input[position].isDigit() || input[position] == '.')) {
            if (input[position] == '.') dots++
            if (dots > 1) throw IllegalArgumentException("Invalid decimal")
            position++
        }
        if (start == position) throw IllegalArgumentException("Number expected")
        val token = input.substring(start, position)
        if (token == ".") throw IllegalArgumentException("Invalid number")
        return token.toDouble()
    }
}
