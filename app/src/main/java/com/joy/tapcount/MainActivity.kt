package com.joy.tapcount

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val counters = ArrayList<CounterItem>()
    private lateinit var settings: AppSettings
    private var vibrator: Vibrator? = null
    private var toneGen: ToneGenerator? = null

    private lateinit var btnSwitchCounter: Button
    private lateinit var tvStats: TextView
    private lateinit var tapCard: LinearLayout
    private lateinit var tvCounterName: TextView
    private lateinit var tvBigCount: TextView
    private lateinit var tvTargetInfo: TextView
    private lateinit var progressGoal: ProgressBar

    private lateinit var btnStep: Button
    private lateinit var btnGoal: Button
    private lateinit var btnVibrate: Button
    private lateinit var btnSound: Button
    private lateinit var btnVolumeKey: Button
    private lateinit var btnScreenOn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        try {
            toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 45)
        } catch (_: Exception) {
        }

        counters.addAll(CounterStore.loadCounters(this))
        settings = CounterStore.loadSettings(this)

        buildUi()
        applyScreenOnFlag()
        syncUi()
    }

    override fun onDestroy() {
        try {
            toneGen?.release()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun activeCounter(): CounterItem {
        val found = counters.firstOrNull { it.id == settings.activeId }
        if (found != null) return found
        settings.activeId = counters[0].id
        return counters[0]
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (settings.volumeKeys) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                incrementCount()
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                decrementCount()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun incrementCount() {
        val c = activeCounter()
        val prev = c.count
        c.count += c.step

        val today = CounterStore.todayKey()
        if (settings.todayDate != today) {
            settings.todayDate = today
            settings.todayTotal = 0
        }
        settings.todayTotal += c.step
        settings.allTimeTotal += c.step

        CounterStore.saveCounters(this, counters)
        CounterStore.saveSettings(this, settings)

        val reachedGoal = c.target > 0 && prev < c.target && c.count >= c.target
        feedback(goalReached = reachedGoal)
        if (reachedGoal) {
            Toast.makeText(this, "লক্ষ্য পূর্ণ হয়েছে! (${c.target})", Toast.LENGTH_SHORT).show()
        }
        syncUi()
    }

    private fun decrementCount() {
        val c = activeCounter()
        if (c.count <= 0) return
        val delta = c.step.coerceAtMost(c.count)
        c.count -= delta
        if (settings.todayTotal >= delta) settings.todayTotal -= delta
        if (settings.allTimeTotal >= delta) settings.allTimeTotal -= delta

        CounterStore.saveCounters(this, counters)
        CounterStore.saveSettings(this, settings)
        feedback(goalReached = false)
        syncUi()
    }

    private fun feedback(goalReached: Boolean) {
        if (settings.vibrate) {
            try {
                if (goalReached) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 80, 60, 140), -1))
                } else {
                    vibrator?.vibrate(VibrationEffect.createOneShot(22, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } catch (_: Exception) {
            }
        }
        if (settings.sound) {
            try {
                val tone = if (goalReached) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP
                toneGen?.startTone(tone, if (goalReached) 160 else 45)
            } catch (_: Exception) {
            }
        }
    }

    private fun confirmReset() {
        val c = activeCounter()
        if (c.count == 0) return
        AlertDialog.Builder(this)
            .setTitle("রিসেট করবেন?")
            .setMessage("'${c.name}'-এর বর্তমান সংখ্যা (${c.count}) শূন্য হয়ে যাবে।")
            .setPositiveButton("হ্যাঁ, রিসেট") { _, _ ->
                c.count = 0
                CounterStore.saveCounters(this, counters)
                syncUi()
            }
            .setNegativeButton("না", null)
            .show()
    }

    private fun showCounterManager() {
        val names = counters.map { "${it.name} (${it.count})" }.toMutableList()
        names.add("+ নতুন কাউন্টার যোগ করুন")
        names.add("বর্তমান কাউন্টার রিনেম / ডিলিট")

        AlertDialog.Builder(this)
            .setTitle("কাউন্টার বাছুন")
            .setItems(names.toTypedArray()) { _, which ->
                when {
                    which < counters.size -> {
                        settings.activeId = counters[which].id
                        CounterStore.saveSettings(this, settings)
                        syncUi()
                    }
                    which == counters.size -> showAddCounterDialog()
                    else -> showRenameOrDeleteDialog()
                }
            }
            .show()
    }

    private fun showAddCounterDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
        }
        val etName = EditText(this).apply { hint = "নাম (যেমন: তসবিহ বা ব্যায়াম)" }
        val etGoal = EditText(this).apply {
            hint = "টার্গেট (যেমন: 33 বা 100, না চাইলে 0)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("100")
        }
        box.addView(etName)
        box.addView(etGoal)

        AlertDialog.Builder(this)
            .setTitle("নতুন কাউন্টার")
            .setView(box)
            .setPositiveButton("তৈরি করুন") { _, _ ->
                val name = etName.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val goal = etGoal.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 100
                val item = CounterItem(System.currentTimeMillis(), name, 0, 1, goal)
                counters.add(item)
                settings.activeId = item.id
                CounterStore.saveCounters(this, counters)
                CounterStore.saveSettings(this, settings)
                syncUi()
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showRenameOrDeleteDialog() {
        val c = activeCounter()
        val et = EditText(this).apply { setText(c.name) }
        val b = AlertDialog.Builder(this)
            .setTitle("রিনেম বা ডিলিট")
            .setView(et)
            .setPositiveButton("নাম সেভ") { _, _ ->
                val n = et.text.toString().trim()
                if (n.isNotEmpty()) {
                    c.name = n
                    CounterStore.saveCounters(this, counters)
                    syncUi()
                }
            }
            .setNegativeButton("বাতিল", null)

        if (counters.size > 1) {
            b.setNeutralButton("ডিলিট") { _, _ ->
                counters.removeAll { it.id == c.id }
                settings.activeId = counters[0].id
                CounterStore.saveCounters(this, counters)
                CounterStore.saveSettings(this, settings)
                syncUi()
            }
        }
        b.show()
    }

    private fun showGoalDialog() {
        val c = activeCounter()
        val presets = arrayOf("টার্গেট বন্ধ (0)", "৩৩", "১০০", "৩০০", "১০০০", "কাস্টম সংখ্যা...")
        AlertDialog.Builder(this)
            .setTitle("টার্গেট সেট করুন")
            .setItems(presets) { _, which ->
                when (which) {
                    0 -> c.target = 0
                    1 -> c.target = 33
                    2 -> c.target = 100
                    3 -> c.target = 300
                    4 -> c.target = 1000
                    5 -> {
                        val et = EditText(this).apply {
                            inputType = InputType.TYPE_CLASS_NUMBER
                            hint = "সংখ্যা লিখুন"
                        }
                        AlertDialog.Builder(this)
                            .setTitle("কাস্টম টার্গেট")
                            .setView(et)
                            .setPositiveButton("সেভ") { _, _ ->
                                val g = et.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: return@setPositiveButton
                                c.target = g
                                CounterStore.saveCounters(this, counters)
                                syncUi()
                            }
                            .setNegativeButton("বাতিল", null)
                            .show()
                        return@setItems
                    }
                }
                CounterStore.saveCounters(this, counters)
                syncUi()
            }
            .show()
    }

    private fun applyScreenOnFlag() {
        if (settings.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun syncUi() {
        val c = activeCounter()
        btnSwitchCounter.text = "▾ ${c.name}"
        tvCounterName.text = c.name
        tvBigCount.text = "${c.count}"
        tvStats.text = "আজ: ${settings.todayTotal}  •  মোট: ${settings.allTimeTotal}"

        if (c.target > 0) {
            val done = c.count >= c.target
            tvTargetInfo.text = if (done) "টার্গেট পূর্ণ হয়েছে! (${c.count}/${c.target})" else "টার্গেট: ${c.count} / ${c.target}"
            tvTargetInfo.setTextColor(Color.parseColor(if (done) "#34D399" else "#94A3B8"))
            progressGoal.max = c.target
            progressGoal.progress = c.count.coerceAtMost(c.target)
            tapCard.background = roundBg(if (done) "#0D2B22" else "#131B2E", 26, if (done) "#10B981" else "#24304A")
        } else {
            tvTargetInfo.text = "ট্যাপ করলেই +${c.step} বাড়বে"
            tvTargetInfo.setTextColor(Color.parseColor("#94A3B8"))
            progressGoal.max = 100
            progressGoal.progress = 0
            tapCard.background = roundBg("#131B2E", 26, "#24304A")
        }

        btnStep.text = "ধাপ: +${c.step}"
        btnGoal.text = if (c.target > 0) "টার্গেট: ${c.target}" else "টার্গেট: অফ"

        styleToggleChip(btnVibrate, "ভাইব্রেশন", settings.vibrate)
        styleToggleChip(btnSound, "সাউন্ড", settings.sound)
        styleToggleChip(btnVolumeKey, "ভলিউম কী", settings.volumeKeys)
        styleToggleChip(btnScreenOn, "স্ক্রিন অন", settings.keepScreenOn)
    }

    private fun styleToggleChip(btn: Button, label: String, on: Boolean) {
        btn.text = if (on) "✓ $label" else label
        btn.background = roundBg(if (on) "#064E3B" else "#161B22", 14, if (on) "#10B981" else "#26303D")
        btn.setTextColor(Color.parseColor(if (on) "#6EE7B7" else "#94A3B8"))
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1020"))
            setPadding(dp(16), dp(28), dp(16), dp(16))
        }

        // Top Bar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(makeText("TapCount", 22f, "#F8FAFC", bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        btnSwitchCounter = makeChip("▾ সাধারণ কাউন্ট", "#161B22", "#34D399") { showCounterManager() }
        top.addView(btnSwitchCounter)
        root.addView(top)

        tvStats = makeText("আজ: 0  •  মোট: 0", 12.5f, "#94A3B8").apply {
            setPadding(0, dp(4), 0, dp(14))
        }
        root.addView(tvStats)

        // Giant Tap Zone
        tapCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundBg("#131B2E", 26, "#24304A")
            setPadding(dp(20), dp(24), dp(20), dp(24))
            isClickable = true
            isFocusable = true
            setOnClickListener { incrementCount() }
        }

        tvCounterName = makeText("সাধারণ কাউন্ট", 15f, "#94A3B8", bold = true)
        tvBigCount = makeText("0", 74f, "#F8FAFC", bold = true).apply {
            setPadding(0, dp(10), 0, dp(10))
        }
        tvTargetInfo = makeText("টার্গেট: 0 / 100", 13.5f, "#94A3B8")
        progressGoal = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }

        tapCard.addView(tvCounterName)
        tapCard.addView(tvBigCount)
        tapCard.addView(tvTargetInfo)
        tapCard.addView(progressGoal, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        tapCard.addView(makeText("গুনতে এখানে ট্যাপ করুন", 12f, "#64748B").apply { setPadding(0, dp(14), 0, 0) })

        root.addView(tapCard, LinearLayout.LayoutParams(-1, 0, 1f))

        // Action Row (-1, Step, Goal, Reset)
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(14), 0, dp(8))
        }
        val btnMinus = makeChip("-১ কমান", "#1F2937", "#F8FAFC") { decrementCount() }
        btnStep = makeChip("ধাপ: +1", "#1F2937", "#FBBF24") {
            val c = activeCounter()
            c.step = when (c.step) {
                1 -> 2
                2 -> 5
                5 -> 10
                else -> 1
            }
            CounterStore.saveCounters(this, counters)
            syncUi()
        }
        btnGoal = makeChip("টার্গেট: 100", "#1F2937", "#60A5FA") { showGoalDialog() }
        val btnReset = makeChip("রিসেট", "#2A1519", "#F87171") { confirmReset() }

        actionRow.addView(btnMinus, weightLp(1f, right = 6))
        actionRow.addView(btnStep, weightLp(1f, right = 6))
        actionRow.addView(btnGoal, weightLp(1.1f, right = 6))
        actionRow.addView(btnReset, weightLp(0.9f))
        root.addView(actionRow)

        // Toggles Row
        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        btnVibrate = makeChip("ভাইব্রেশন", "#161B22", "#94A3B8") {
            settings.vibrate = !settings.vibrate
            CounterStore.saveSettings(this, settings)
            syncUi()
        }
        btnSound = makeChip("সাউন্ড", "#161B22", "#94A3B8") {
            settings.sound = !settings.sound
            CounterStore.saveSettings(this, settings)
            syncUi()
        }
        btnVolumeKey = makeChip("ভলিউম কী", "#161B22", "#94A3B8") {
            settings.volumeKeys = !settings.volumeKeys
            CounterStore.saveSettings(this, settings)
            syncUi()
        }
        btnScreenOn = makeChip("স্ক্রিন অন", "#161B22", "#94A3B8") {
            settings.keepScreenOn = !settings.keepScreenOn
            CounterStore.saveSettings(this, settings)
            applyScreenOnFlag()
            syncUi()
        }

        toggleRow.addView(btnVibrate, weightLp(1f, right = 5))
        toggleRow.addView(btnSound, weightLp(0.85f, right = 5))
        toggleRow.addView(btnVolumeKey, weightLp(1f, right = 5))
        toggleRow.addView(btnScreenOn, weightLp(0.95f))
        root.addView(toggleRow)

        setContentView(root)
    }

    private fun weightLp(w: Float, right: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w).apply {
            rightMargin = dp(right)
        }

    private fun makeChip(label: String, bg: String, fg: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11.5f
            isAllCaps = false
            setTextColor(Color.parseColor(fg))
            background = roundBg(bg, 14)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(8), dp(10), dp(8), dp(10))
            setOnClickListener { onClick() }
        }
    }

    private fun makeText(txt: String, size: Float, colorHex: String, bold: Boolean = false): TextView {
        return TextView(this).apply {
            text = txt
            textSize = size
            setTextColor(Color.parseColor(colorHex))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
    }

    private fun roundBg(colorHex: String, radiusDp: Int, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
}
