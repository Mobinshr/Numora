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
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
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
    private var receiverRegistered = false
    private var updateDialogShowing = false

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

    // Reuse the formatter instead of allocating it on every keypad tap.
    private val numberFormatter by lazy(LazyThreadSafetyMode.NONE) {
        DecimalFormat("#,##0.##########", DecimalFormatSymbols(Locale.US)).apply {
            isGroupingUsed = true
        }
    }

    private val backgroundColor = Color.rgb(9, 14, 28)
    private val surfaceColor = Color.rgb(20, 28, 47)
    private val raisedColor = Color.rgb(31, 45, 70)
    private val operatorColor = Color.rgb(38, 58, 84)
    private val utilityColor = Color.rgb(67, 39, 55)
    private val accentColor = Color.rgb(120, 235, 216)
    private val primaryText = Color.rgb(246, 248, 255)
    private val secondaryText = Color.rgb(143, 159, 184)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = getSharedPreferences("numora_data", Context.MODE_PRIVATE)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        window.decorView.systemUiVisibility = 0
        setContentView(createScreen())
        renderDisplay()
        registerDownloadReceiver()
        checkForUpdates(silent = true)
    }

    private fun createScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(backgroundColor, Color.rgb(14, 26, 47))
            )
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            clipChildren = false
            clipToPadding = false
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val brandMark = TextView(this).apply {
            text = "N"
            textSize = 21f
            setTextColor(Color.rgb(8, 24, 35))
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(accentColor, Color.rgb(91, 158, 247))
            ).apply { cornerRadius = dp(16).toFloat() }
            elevation = dp(3).toFloat()
        }
        header.addView(brandMark, LinearLayout.LayoutParams(dp(46), dp(46)).apply {
            marginEnd = dp(11)
        })

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        brand.addView(TextView(this).apply {
            text = "Numora"
            textSize = 24f
            setTextColor(primaryText)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.015f
        })
        brand.addView(TextView(this).apply {
            text = "SIMPLE  •  CLEAR  •  PRECISE"
            textSize = 9f
            setTextColor(secondaryText)
            letterSpacing = 0.11f
        })
        header.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val historyButton = smallAction("↶", "تاریخچه") { showHistory() }
        header.addView(historyButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginStart = dp(7)
        })
        val updateButton = smallAction("↻", "بررسی به‌روزرسانی") {
            checkForUpdates(silent = false)
        }
        header.addView(updateButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginStart = dp(7)
        })
        root.addView(header, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(58)
        ))

        val displayCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(17))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(24, 37, 61), Color.rgb(17, 26, 44))
            ).apply {
                cornerRadius = dp(27).toFloat()
                setStroke(dp(1), Color.argb(90, 105, 198, 202))
            }
            elevation = dp(3).toFloat()
        }

        val displayTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        displayTop.addView(TextView(this).apply {
            text = "محاسبه شما"
            textSize = 13f
            setTextColor(secondaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val eraseButton = smallAction("⌫", "حذف آخرین رقم") { deleteLast() }
        displayTop.addView(eraseButton, LinearLayout.LayoutParams(dp(42), dp(38)))
        val copyButton = smallAction("کپی", "کپی نتیجه") { copyResult() }
        displayTop.addView(copyButton, LinearLayout.LayoutParams(dp(58), dp(38)).apply {
            marginStart = dp(8)
        })
        displayCard.addView(displayTop)

        expressionView = TextView(this).apply {
            text = "0"
            textSize = 26f
            setTextColor(primaryText)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            textDirection = View.TEXT_DIRECTION_LTR
            maxLines = 2
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(20), 0, dp(5))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        displayCard.addView(expressionView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        resultView = TextView(this).apply {
            text = "= 0"
            textSize = 37f
            setTextColor(accentColor)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            textDirection = View.TEXT_DIRECTION_LTR
            maxLines = 1
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = -0.015f
        }
        displayCard.addView(resultView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(60)
        ))
        root.addView(displayCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply {
            topMargin = dp(16)
            bottomMargin = dp(16)
        })

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(3), 0, dp(3), dp(9))
        }
        modeRow.addView(TextView(this).apply {
            text = "استاندارد"
            textSize = 12f
            setTextColor(primaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        modeRow.addView(TextView(this).apply {
            text = "●  پیش‌نمایش زنده"
            textSize = 10f
            setTextColor(accentColor)
            letterSpacing = 0.015f
        })
        root.addView(modeRow)

        val rows = listOf(
            listOf("AC", "()", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("±", "0", ".", "=")
        )

        val keypad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        rows.forEach { row ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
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
            text = "NUMORA  •  YOUR EVERYDAY CALCULATOR"
            textSize = 8f
            letterSpacing = 0.13f
            setTextColor(Color.rgb(99, 117, 145))
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(1))
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(18)
        ))

        return root
    }

    private fun calculatorButton(label: String): TextView {
        val isEquals = label == "="
        val isOperator = label in listOf("÷", "×", "−", "+", "%", "()", "±")
        val isUtility = label == "AC"
        val fill = when {
            isEquals -> accentColor
            isUtility -> utilityColor
            isOperator -> operatorColor
            else -> surfaceColor
        }
        val text = when {
            isEquals -> Color.rgb(8, 29, 34)
            isUtility -> Color.rgb(255, 157, 177)
            isOperator -> accentColor
            else -> primaryText
        }

        return TextView(this).apply {
            this.text = label
            textSize = when (label) {
                "AC" -> 15f
                "()" -> 21f
                else -> 24f
            }
            setTextColor(text)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = rippleRounded(
                fill,
                dp(21),
                if (isEquals) Color.argb(80, 255, 255, 255) else Color.argb(38, 180, 205, 230)
            )
            elevation = dp(if (isEquals) 4 else 1).toFloat()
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
            background = rippleRounded(raisedColor, dp(15), Color.argb(44, 170, 197, 226))
            elevation = dp(1).toFloat()
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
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
            ColorStateList.valueOf(Color.argb(42, 255, 255, 255)),
            content,
            mask
        )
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
                        showUpdateDialog(remoteVersion, releaseBody, downloadUrl)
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

    private fun showUpdateDialog(version: String, releaseBody: String, downloadUrl: String) {
        if (updateDialogShowing) return
        updateDialogShowing = true
        val notes = releaseBody.lineSequence()
            .filterNot {
                it.trim().startsWith("App version:", true) ||
                    it.trim().startsWith("Version code:", true) ||
                    it.trim().startsWith("Package:", true) ||
                    it.trim().startsWith("Minimum Android:", true) ||
                    it.trim().startsWith("Commit:", true)
            }
            .joinToString("\n").trim().ifBlank { "بهبود عملکرد و رفع اشکالات" }

        AlertDialog.Builder(this)
            .setTitle("نسخه جدید Numora")
            .setMessage("نسخه $version منتشر شده است.\n\n$notes\n\nمایلی آن را دریافت و نصب کنی؟")
            .setPositiveButton("دانلود و نصب") { _, _ -> requestInstallPermissionAndDownload(downloadUrl) }
            .setNegativeButton("بعداً", null)
            .setOnDismissListener { updateDialogShowing = false }
            .show()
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
