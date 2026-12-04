package com.mobin.numora

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import java.io.File
import java.security.MessageDigest
import java.net.HttpURLConnection
import java.net.URL
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

class MainActivity : android.app.Activity() {

    private lateinit var resultView: TextView
    private lateinit var preferences: android.content.SharedPreferences
    private var receiverRegistered = false
    private var updateDialogShowing = false
    private var menuPopup: PopupWindow? = null

    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            val expectedId = preferences.getLong("update_download_id", -2L)
            if (completedId == expectedId) handleDownloadedApk(completedId)
        }
    }

    companion object {
        private const val REQUEST_UNKNOWN_SOURCES = 4102
        private const val UPDATE_CHECK_INTERVAL = 6 * 60 * 60 * 1000L
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/Mobinshr/Numora/releases/latest"
    }

    private var expression = ""
    private var lastEvaluated = false
    private var lastResult = "0"
    private var memoryValue = 0.0

    // Reuse the formatter instead of allocating it on every keypad tap.
    private val numberFormatter by lazy(LazyThreadSafetyMode.NONE) {
        DecimalFormat("#,##0.##########", DecimalFormatSymbols(Locale.US)).apply {
            isGroupingUsed = true
        }
    }

    private val backgroundColor = Color.rgb(0, 0, 0)
    private val panelColor = Color.rgb(32, 33, 36)
    private val keySurfaceColor = Color.rgb(42, 45, 50)
    private val memorySurfaceColor = Color.rgb(48, 50, 54)
    private val accentColor = Color.rgb(66, 133, 244)
    private val primaryText = Color.rgb(241, 243, 244)
    private val secondaryText = Color.rgb(189, 193, 198)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = getSharedPreferences("numora_data", Context.MODE_PRIVATE)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = panelColor
        window.decorView.systemUiVisibility = 0
        setContentView(createScreen())
        renderDisplay()
        registerDownloadReceiver()
        checkForUpdates(silent = true)
    }

    private fun createScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            clipChildren = false
            clipToPadding = false
        }

        // The four-dot launcher is the only control in the upper area.
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(8), dp(18), 0)
        }
        toolbar.addView(menuDotsButton(), LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(toolbar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(58)
        ))

        // Keep the display completely empty until the user presses "=".
        resultView = TextView(this).apply {
            text = ""
            textSize = 46f
            setTextColor(primaryText)
            gravity = Gravity.END or Gravity.BOTTOM
            textDirection = View.TEXT_DIRECTION_LTR
            maxLines = 1
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(dp(24), 0, dp(28), dp(24))
        }
        root.addView(resultView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val keypadPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(27), dp(20), dp(10))
            background = GradientDrawable().apply {
                setColor(panelColor)
                setCornerRadii(floatArrayOf(
                    dp(34).toFloat(), dp(34).toFloat(),
                    dp(34).toFloat(), dp(34).toFloat(),
                    0f, 0f, 0f, 0f
                ))
            }
            clipChildren = false
            clipToPadding = false
            elevation = dp(8).toFloat()
        }

        keypadPanel.addView(keyRow(listOf("MC", "M+", "M−", "MR")))
        keypadPanel.addView(keyRow(listOf("C", "÷", "×", "⌫")))
        keypadPanel.addView(keyRow(listOf("7", "8", "9", "−")))
        keypadPanel.addView(keyRow(listOf("4", "5", "6", "+")))
        keypadPanel.addView(bottomKeyArea())

        root.addView(keypadPanel, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return root
    }

    private fun menuDotsButton(): View {
        return object : View(this) {
            private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(205, 208, 212)
                style = Paint.Style.FILL
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val centerX = width / 2f
                val centerY = height / 2f
                val offset = dp(5).toFloat()
                val radius = dp(2).toFloat()
                canvas.drawCircle(centerX - offset, centerY - offset, radius, dotPaint)
                canvas.drawCircle(centerX + offset, centerY - offset, radius, dotPaint)
                canvas.drawCircle(centerX - offset, centerY + offset, radius, dotPaint)
                canvas.drawCircle(centerX + offset, centerY + offset, radius, dotPaint)
            }
        }.apply {
            contentDescription = "منوی برنامه"
            isClickable = true
            isFocusable = true
            background = rippleRounded(Color.TRANSPARENT, dp(23), Color.TRANSPARENT)
            setOnClickListener {
                if (menuPopup?.isShowing == true) {
                    menuPopup?.dismiss()
                } else {
                    showMainMenu(this)
                }
            }
        }
    }

    private fun showMainMenu(anchor: View) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), dp(12), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.rgb(27, 29, 34))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.argb(48, 255, 255, 255))
            }
            elevation = dp(18).toFloat()
            clipToPadding = false
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(4), dp(2), dp(4), dp(12))
        }
        val mark = TextView(this).apply {
            text = "N"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = rounded(accentColor, dp(14))
        }
        header.addView(mark, LinearLayout.LayoutParams(dp(42), dp(42)))

        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
        }
        heading.addView(TextView(this).apply {
            text = "Numora"
            textSize = 16f
            setTextColor(primaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        heading.addView(TextView(this).apply {
            text = "میانبرهای ماشین‌حساب"
            textSize = 11f
            setTextColor(secondaryText)
        })
        header.addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = "v${BuildConfig.VERSION_NAME}"
            textSize = 10f
            setTextColor(Color.rgb(166, 194, 245))
            gravity = Gravity.CENTER
            setPadding(dp(9), dp(6), dp(9), dp(6))
            background = rounded(Color.rgb(35, 48, 70), dp(12))
        })
        card.addView(header)

        card.addView(View(this).apply {
            setBackgroundColor(Color.argb(35, 255, 255, 255))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            bottomMargin = dp(8)
        })

        val popup = PopupWindow(card, dp(282), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            elevation = dp(18).toFloat()
        }
        menuPopup = popup
        popup.setOnDismissListener {
            if (menuPopup === popup) menuPopup = null
            anchor.animate()
                .rotation(0f)
                .setDuration(180)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        card.addView(menuOption("◷", "تاریخچه محاسبات", "۳۰ محاسبه اخیر", popup) {
            showHistory()
        })
        card.addView(menuOption("▣", "کپی نتیجه", "کپی عدد یا حاصل محاسبه", popup) {
            copyResult()
        })
        card.addView(menuOption("±", "تغییر علامت عدد", "مثبت یا منفی کردن عدد", popup) {
            toggleSign()
            renderDisplay()
        })
        card.addView(menuOption("↻", "بررسی به‌روزرسانی", "بررسی نسخه جدید برنامه", popup) {
            checkForUpdates(silent = false)
        })
        card.addView(menuOption("ⓘ", "درباره Numora", "اطلاعات و نسخه برنامه", popup) {
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Numora")
                .setMessage("ماشین‌حساب ساده و دقیق\nنسخه ${BuildConfig.VERSION_NAME}")
                .setPositiveButton("باشه", null)
                .show()
        })

        anchor.animate()
            .rotation(90f)
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator())
            .start()
        popup.showAsDropDown(anchor, 0, dp(8), Gravity.START)

        card.alpha = 0f
        card.translationY = -dp(9).toFloat()
        card.scaleX = 0.96f
        card.scaleY = 0.96f
        card.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun menuOption(
        icon: String,
        title: String,
        subtitle: String,
        popup: PopupWindow,
        action: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(7), dp(5), dp(7), dp(5))
            minimumHeight = dp(58)
            background = rippleRounded(Color.TRANSPARENT, dp(15), Color.TRANSPARENT)
            isClickable = true
            isFocusable = true
        }

        row.addView(TextView(this).apply {
            text = icon
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(151, 185, 245))
            background = rounded(Color.rgb(37, 48, 67), dp(13))
        }, LinearLayout.LayoutParams(dp(42), dp(42)))

        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
        }
        labels.addView(TextView(this).apply {
            text = title
            textSize = 13f
            setTextColor(primaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        labels.addView(TextView(this).apply {
            text = subtitle
            textSize = 10.5f
            setTextColor(secondaryText)
        })
        row.addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(this).apply {
            text = "‹"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(112, 119, 130))
        }, LinearLayout.LayoutParams(dp(22), dp(42)))

        row.setOnClickListener {
            popup.dismiss()
            action()
        }
        return row
    }

    private fun keyRow(labels: List<String>, bottomGap: Int = 9): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        labels.forEach { label ->
            row.addView(calculatorButton(label), LinearLayout.LayoutParams(
                0, dp(68), 1f
            ).apply {
                marginStart = dp(5)
                marginEnd = dp(5)
                bottomMargin = dp(bottomGap)
            })
        }
        return row
    }

    private fun bottomKeyArea(): LinearLayout {
        val area = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            clipChildren = false
            clipToPadding = false
        }

        val leftKeys = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        leftKeys.addView(keyRow(listOf("1", "2", "3")))
        leftKeys.addView(keyRow(listOf("%", "0", "."), bottomGap = 0))
        area.addView(leftKeys, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f))

        area.addView(calculatorButton("="), LinearLayout.LayoutParams(
            0, dp(145), 1f
        ).apply {
            marginStart = dp(5)
            marginEnd = dp(5)
            bottomMargin = 0
        })
        return area
    }

    private fun calculatorButton(label: String): TextView {
        val isEquals = label == "="
        val isMemory = label in listOf("MC", "M+", "M−", "MR")
        val isBlueAction = label in listOf("C", "÷", "×", "⌫", "−", "+")
        val fill = when {
            isEquals -> accentColor
            isMemory -> memorySurfaceColor
            else -> keySurfaceColor
        }
        val text = when {
            isEquals -> Color.WHITE
            isMemory -> secondaryText
            isBlueAction -> accentColor
            else -> primaryText
        }

        return TextView(this).apply {
            this.text = label
            textSize = when {
                isEquals -> 40f
                isMemory -> 17f
                label == "⌫" -> 28f
                isBlueAction -> 29f
                else -> 27f
            }
            setTextColor(text)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            val radius = if (isEquals) dp(27) else dp(60)
            background = rippleRounded(
                fill,
                radius,
                if (isEquals) Color.argb(75, 255, 255, 255) else Color.argb(24, 255, 255, 255)
            )
            elevation = dp(if (isEquals) 3 else 1).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = when (label) {
                "⌫" -> "حذف آخرین رقم"
                "M−" -> "کم کردن از حافظه"
                "M+" -> "اضافه کردن به حافظه"
                "MC" -> "پاک کردن حافظه"
                "MR" -> "فراخوانی حافظه"
                else -> label
            }
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> view.animate()
                        .scaleX(0.94f)
                        .scaleY(0.94f)
                        .setDuration(75)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(170)
                        .setInterpolator(OvershootInterpolator(1.12f))
                        .start()
                }
                false
            }
            setOnClickListener { onKey(label) }
        }
    }

    private fun rippleRounded(color: Int, radius: Int, strokeColor: Int): RippleDrawable {
        val content = GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            setStroke(dp(1), strokeColor)
        }
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = radius.toFloat()
        }
        return RippleDrawable(
            ColorStateList.valueOf(Color.argb(48, 255, 255, 255)),
            content,
            mask
        )
    }

    private fun onKey(key: String) {
        when (key) {
            "C", "AC" -> {
                expression = ""
                lastEvaluated = false
            }
            "=" -> calculateAndCommit()
            "⌫" -> deleteLast()
            "MC" -> {
                memoryValue = 0.0
                Toast.makeText(this, "حافظه پاک شد", Toast.LENGTH_SHORT).show()
            }
            "M+" -> changeMemory(1.0)
            "M−" -> changeMemory(-1.0)
            "MR" -> {
                expression = formatNumber(memoryValue).replace(",", "")
                lastEvaluated = false
            }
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

    private fun changeMemory(direction: Double) {
        val value = if (lastEvaluated) {
            lastResult.replace(",", "").toDoubleOrNull()
        } else if (expression.isNotBlank()) {
            runCatching { ExpressionParser(expression).parse() }.getOrNull()
        } else {
            null
        }
        if (value == null || !value.isFinite()) {
            Toast.makeText(this, "ابتدا یک عدد یا نتیجه وارد کن", Toast.LENGTH_SHORT).show()
            return
        }
        memoryValue += direction * value
        Toast.makeText(this, "حافظه به‌روز شد", Toast.LENGTH_SHORT).show()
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
        // Show the entered expression while typing, but never preview the answer.
        // The calculated result appears only after the user presses "=".
        resultView.text = if (lastEvaluated) lastResult else expression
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


    private fun registerDownloadReceiver() {
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(downloadCompleteReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(downloadCompleteReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun checkForUpdates(silent: Boolean) {
        val lastCheck = preferences.getLong("last_update_check", 0L)
        if (silent && System.currentTimeMillis() - lastCheck < UPDATE_CHECK_INTERVAL) return

        Thread {
            try {
                val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("User-Agent", "Numora-Android-Updater")
                    instanceFollowRedirects = true
                }
                val response = try {
                    if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                        throw IllegalStateException("HTTP " + connection.responseCode)
                    }
                    JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                } finally {
                    connection.disconnect()
                }

                val releaseName = response.optString("name")
                val releaseBody = response.optString("body")
                val remoteVersion = Regex("(?im)^App version:\\s*([0-9]+(?:\\.[0-9]+)*)")
                    .find(releaseBody)?.groupValues?.get(1)
                    ?: Regex("[0-9]+(?:\\.[0-9]+)+").find(releaseName)?.value
                    ?: throw IllegalStateException("نسخه انتشار پیدا نشد")
                val remotePackage = Regex("(?im)^Package:\\s*(\\S+)").find(releaseBody)
                    ?.groupValues?.get(1)
                    ?: throw IllegalStateException("شناسه برنامه در انتشار پیدا نشد")
                if (remotePackage != packageName) {
                    throw SecurityException("این به‌روزرسانی برای Numora نیست")
                }
                val remoteVersionCode = Regex("(?im)^Version code:\\s*(\\d+)")
                    .find(releaseBody)?.groupValues?.get(1)?.toLongOrNull()
                    ?: throw IllegalStateException("کد نسخه در انتشار پیدا نشد")

                val assets = response.optJSONArray("assets") ?: JSONArray()
                var apkUrl: String? = null
                var expectedSha256: String? = null
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    if (asset.optString("name") != "app-release.apk") continue
                    val candidate = asset.optString("browser_download_url")
                    if (!candidate.startsWith("https://github.com/Mobinshr/Numora/releases/download/")) {
                        throw SecurityException("نشانی دانلود معتبر نیست")
                    }
                    val digest = asset.optString("digest").removePrefix("sha256:").lowercase(Locale.US)
                    if (!digest.matches(Regex("[a-f0-9]{64}"))) {
                        throw IllegalStateException("SHA-256 فایل APK در انتشار موجود نیست")
                    }
                    apkUrl = candidate
                    expectedSha256 = digest
                    break
                }
                val downloadUrl = apkUrl ?: throw IllegalStateException("فایل APK در انتشار پیدا نشد")
                val sha256 = expectedSha256 ?: throw IllegalStateException("هش فایل APK موجود نیست")
                preferences.edit().putLong("last_update_check", System.currentTimeMillis()).apply()

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    @Suppress("DEPRECATION")
                    val installed = packageManager.getPackageInfo(packageName, 0)
                    val installedVersion = installed.versionName ?: "0.0.0"
                    @Suppress("DEPRECATION")
                    val installedCode = installed.versionCode.toLong()
                    if (remoteVersionCode > installedCode && isVersionNewer(remoteVersion, installedVersion)) {
                        preferences.edit()
                            .putString("pending_update_sha256", sha256)
                            .putString("pending_update_package", remotePackage)
                            .putLong("pending_update_version_code", remoteVersionCode)
                            .apply()
                        showUpdateDialog(releaseBody, downloadUrl)
                    } else if (!silent) {
                        Toast.makeText(this, "Numora به‌روز است", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: Exception) {
                if (!silent) {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            Toast.makeText(this, "بررسی به‌روزرسانی ناموفق بود؛ اینترنت را بررسی کن", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }.start()
    }

    private fun isVersionNewer(remote: String, current: String): Boolean {
        val remoteParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val currentParts = current.split(".").map { it.toIntOrNull() ?: 0 }
        for (index in 0 until maxOf(remoteParts.size, currentParts.size)) {
            val remotePart = remoteParts.getOrElse(index) { 0 }
            val currentPart = currentParts.getOrElse(index) { 0 }
            if (remotePart != currentPart) return remotePart > currentPart
        }
        return false
    }

    private fun showUpdateDialog(releaseBody: String, downloadUrl: String) {
        if (updateDialogShowing) return
        updateDialogShowing = true
        val notes = extractReleaseNotes(releaseBody)

        AlertDialog.Builder(this)
            .setTitle("تغییرات نسخهٔ جدید")
            .setMessage(notes)
            .setPositiveButton("دانلود و نصب") { _, _ -> requestInstallPermissionAndDownload(downloadUrl) }
            .setNegativeButton("بعداً", null)
            .setOnDismissListener { updateDialogShowing = false }
            .show()
    }

    private fun extractReleaseNotes(body: String): String {
        val lines = body.lineSequence().toList()
        val changesHeaderIndex = lines.indexOfFirst { line ->
            line.trim().matches(
                Regex("""#{1,6}\s*(?:تغییرات|changes|what's changed)\s*""", RegexOption.IGNORE_CASE)
            )
        }
        if (changesHeaderIndex >= 0) {
            val changes = lines.drop(changesHeaderIndex + 1)
                .takeWhile { !it.trim().startsWith("#") }
                .joinToString("\n")
                .trim()
            if (changes.isNotBlank()) return changes
        }
        return lines.map { it.trim() }
            .filter { line ->
                val normalized = line.removePrefix("- ").removePrefix("* ").replace("**", "").trim()
                line.isNotBlank() && !line.startsWith("#") && normalized.isNotBlank() &&
                    !normalized.startsWith("App version:", true) &&
                    !normalized.startsWith("Version code:", true) &&
                    !normalized.startsWith("Package:", true) &&
                    !normalized.startsWith("Minimum Android:", true) &&
                    !normalized.startsWith("Release tag:", true) &&
                    !normalized.startsWith("APK file:", true) &&
                    !normalized.startsWith("Commit:", true) &&
                    !normalized.startsWith("Numora Smart Calculator Android release", true)
            }
            .joinToString("\n")
            .ifBlank { "بهبود عملکرد و رفع اشکال‌های برنامه." }
    }

    private fun requestInstallPermissionAndDownload(downloadUrl: String) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            preferences.edit().putString("pending_update_url", downloadUrl).apply()
            val settingsIntent = Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(settingsIntent, REQUEST_UNKNOWN_SOURCES)
            Toast.makeText(this, "اجازه نصب برنامه از این منبع را فعال کن", Toast.LENGTH_LONG).show()
            return
        }
        startApkDownload(downloadUrl)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_UNKNOWN_SOURCES) {
            val pendingUrl = preferences.getString("pending_update_url", null)
            preferences.edit().remove("pending_update_url").apply()
            if (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()) {
                if (!pendingUrl.isNullOrBlank()) startApkDownload(pendingUrl)
            } else {
                Toast.makeText(this, "اجازه نصب فعال نشد", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startApkDownload(downloadUrl: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(downloadUrl))
                .setTitle("به‌روزرسانی Numora")
                .setDescription("در حال دریافت فایل نصب")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(
                    this,
                    Environment.DIRECTORY_DOWNLOADS,
                    "Numora-update.apk"
                )
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = manager.enqueue(request)
            preferences.edit().putLong("update_download_id", downloadId).apply()
            Toast.makeText(this, "دانلود به‌روزرسانی شروع شد", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "شروع دانلود ممکن نشد", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleDownloadedApk(downloadId: Long) {
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(downloadId)
        val successful = manager.query(query).use { cursor ->
            cursor.moveToFirst() &&
                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) ==
                DownloadManager.STATUS_SUCCESSFUL
        }
        if (!successful) {
            rejectDownloadedApk(manager, downloadId, "دانلود به‌روزرسانی ناموفق بود")
            return
        }

        val apkFile = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Numora-update.apk")
        try {
            if (!apkFile.isFile || apkFile.length() <= 0L) {
                throw IllegalStateException("فایل دانلودشده پیدا نشد")
            }
            val expectedSha = preferences.getString("pending_update_sha256", null)
                ?: throw SecurityException("هش معتبر برای فایل وجود ندارد")
            val digest = MessageDigest.getInstance("SHA-256")
            apkFile.inputStream().buffered().use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                throw SecurityException("اعتبارسنجی SHA-256 فایل ناموفق بود")
            }

            @Suppress("DEPRECATION")
            val archive = packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
                ?: throw IllegalStateException("فایل دانلودشده APK معتبر نیست")
            val expectedPackage = preferences.getString("pending_update_package", null)
            val expectedVersionCode = preferences.getLong("pending_update_version_code", -1L)
            @Suppress("DEPRECATION")
            val archiveVersionCode = archive.versionCode.toLong()
            if (archive.packageName != packageName || archive.packageName != expectedPackage ||
                archiveVersionCode != expectedVersionCode
            ) {
                throw SecurityException("مشخصات APK با نسخه رسمی Numora مطابقت ندارد")
            }

            val apkUri = manager.getUriForDownloadedFile(downloadId)
                ?: throw IllegalStateException("نشانی فایل دانلودشده پیدا نشد")
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(installIntent)
        } catch (error: Exception) {
            rejectDownloadedApk(manager, downloadId, error.message ?: "اعتبارسنجی فایل ناموفق بود")
        }
    }

    private fun rejectDownloadedApk(manager: DownloadManager, downloadId: Long, reason: String) {
        manager.remove(downloadId)
        File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Numora-update.apk").delete()
        preferences.edit()
            .remove("update_download_id")
            .remove("pending_update_sha256")
            .remove("pending_update_package")
            .remove("pending_update_version_code")
            .apply()
        Toast.makeText(this, reason, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        menuPopup?.dismiss()
        menuPopup = null
        if (receiverRegistered) {
            unregisterReceiver(downloadCompleteReceiver)
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}

internal class ExpressionParser(source: String) {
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
    private var lastValueWasPercent = false

    fun parse(): Double {
        val value = parseExpression()
        if (position != input.length) throw IllegalArgumentException("Unexpected token")
        if (!value.isFinite()) throw ArithmeticException("Invalid result")
        return value
    }

    private fun parseExpression(): Double {
        var value = parseTerm()
        while (position < input.length) {
            val operator = input[position]
            if (operator != '+' && operator != '-') return value
            position++
            val right = parseTerm()
            value = when (operator) {
                '+' -> value + if (lastValueWasPercent) value * right else right
                '-' -> value - if (lastValueWasPercent) value * right else right
                else -> value
            }
            lastValueWasPercent = false
        }
        return value
    }

    private fun parseTerm(): Double {
        var value = parseUnary()
        var isPercent = lastValueWasPercent
        while (position < input.length) {
            value = when (input[position]) {
                '*' -> {
                    position++
                    value * parseUnary().also { isPercent = false }
                }
                '/' -> {
                    position++
                    val divisor = parseUnary().also { isPercent = false }
                    if (divisor == 0.0) throw ArithmeticException("Division by zero")
                    value / divisor
                }
                else -> return value.also { lastValueWasPercent = isPercent }
            }
        }
        lastValueWasPercent = isPercent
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
        var isPercent = false
        while (position < input.length && input[position] == '%') {
            position++
            value /= 100.0
            isPercent = true
        }
        lastValueWasPercent = isPercent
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
