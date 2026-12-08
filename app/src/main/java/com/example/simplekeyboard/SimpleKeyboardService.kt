package com.example.simplekeyboard

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast

class SimpleKeyboardService : InputMethodService(), View.OnClickListener {

    // حالة الكيبورد: AR (عربي)، EN (إنجليزي)، SYMBOLS (رموز)، TASHKEEL (تشكيل)
    private var currentLayout = "AR"
    private var isShift = false
    private var isCtrl = false
    private var isFloating = false 
    private var keyboardHeightScale = 1.0f 

    private val colorBg = Color.parseColor("#181818")
    private val colorKey = Color.parseColor("#262626")
    private val colorText = Color.parseColor("#E6B85C")
    private val colorActive = Color.parseColor("#E6B85C")
    private val colorShortcut = Color.parseColor("#34c759") 

    // إضافة خاصية longPress للاحتفاظ بالحروف البديلة
    private data class K(val display: String, val qwerty: String = "", val longPress: List<String> = emptyList())

    private val ctrlShortcutKeys = setOf("a", "c", "v", "x", "z", "y", "f", "s")
    private val arabicShortcutKeys = setOf("ن", "ل", "ق", "ح", "ت", "ر", "ه", "ع", "ش")
    private val specialKeys = setOf("SWITCH", "◀", "▶", "▲", "▼", "➕", "➖", "⌫", "BACK", "SPACE", "ENTER", "SHIFT", "CTRL", "AR/EN", "?123", "تشكيل", "عربي")

    private var popupWindow: PopupWindow? = null
    private val handler = Handler(Looper.getMainLooper())
    private var deleteRunnable: Runnable? = null

    private val topRow = listOf(K("SWITCH"), K("◀"), K("▲"), K("▼"), K("▶"), K("➕"), K("➖"))

    // المصفوفات مع إضافة الحروف البديلة للضغط المطول
    private val arabicRows: List<List<K>> = listOf(
        topRow,
        listOf(K("1"), K("2"), K("3"), K("4"), K("5"), K("6"), K("7"), K("8"), K("9"), K("0")),
        listOf(K("ض","q"), K("ص","w"), K("ث","e"), K("ق","r"), K("ف","t"), K("غ","y"), K("ع","u"), K("ه","i", listOf("ة")), K("خ","o"), K("ح","p"), K("ج","[")),
        listOf(K("ش","a"), K("س","s"), K("ي","d", listOf("ئ")), K("ب","f"), K("ل","g", listOf("لا")), K("ا","h", listOf("أ", "إ", "آ")), K("ت","j"), K("ن","k"), K("م","l"), K("ك",";"), K("ط","'")),
        listOf(K("ذ","z"), K("ء","x"), K("ؤ","c"), K("ر","v"), K("ى","b"), K("ة","n"), K("و","m", listOf("ؤ")), K("ز",","), K("ظ","."), K("د","/"), K("⌫")),
        listOf(K("SHIFT"), K("CTRL"), K("?123"), K("SPACE"), K("."), K("ENTER"))
    )

    private val englishRows: List<List<K>> = listOf(
        topRow,
        listOf(K("1"), K("2"), K("3"), K("4"), K("5"), K("6"), K("7"), K("8"), K("9"), K("0")),
        listOf(K("q","q"), K("w","w"), K("e","e"), K("r","r"), K("t","t"), K("y","y"), K("u","u"), K("i","i"), K("o","o"), K("p","p")),
        listOf(K("a","a"), K("s","s"), K("d","d"), K("f","f"), K("g","g"), K("h","h"), K("j","j"), K("k","k"), K("l","l")),
        listOf(K("SHIFT"), K("z","z"), K("x","x"), K("c","c"), K("v","v"), K("b","b"), K("n","n"), K("m","m"), K("⌫")),
        listOf(K("CTRL"), K("AR/EN"), K("?123"), K("SPACE"), K("."), K("ENTER"))
    )

    // صفحة الرموز
    private val symbolRows: List<List<K>> = listOf(
        topRow,
        listOf(K("1"), K("2"), K("3"), K("4"), K("5"), K("6"), K("7"), K("8"), K("9"), K("0")),
        listOf(K("!"), K("@"), K("#"), K("$"), K("%"), K("^"), K("&"), K("*"), K("("), K(")")),
        listOf(K("-"), K("_"), K("="), K("+"), K("["), K("]"), K("{"), K("}"), K("<"), K(">")),
        listOf(K("\\"), K("|"), K(";"), K(":"), K("'"), K("\""), K(","), K("."), K("/"), K("?")),
        listOf(K("تشكيل"), K("عربي"), K("SPACE"), K("⌫"), K("ENTER"))
    )

    // صفحة التشكيل
    private val tashkeelRows: List<List<K>> = listOf(
        topRow,
        listOf(K("َ"), K("ً"), K("ُ"), K("ٌ"), K("ِ"), K("ٍ"), K("ْ"), K("ّ")),
        listOf(K("،"), K("؛"), K("؟")),
        listOf(K("?123"), K("عربي"), K("SPACE"), K("⌫"), K("ENTER"))
    )

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        adjustKeyboardHeight()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colorBg)
            setPadding(6, 6, 6, 6)
        }

        if (isFloating) {
            val topBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(Color.parseColor("#333333"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 80)
                gravity = Gravity.CENTER_VERTICAL
            }

            val dragHandle = TextView(this).apply {
                text = "  ≡ اسحب من هنا  "
                setTextColor(colorText)
                textSize = 14f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }

            dragHandle.setOnTouchListener { _, event ->
                if (window != null) {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            val params = window!!.window!!.attributes
                            initialX = params.x; initialY = params.y
                            initialTouchX = event.rawX; initialTouchY = event.rawY
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val params = window!!.window!!.attributes
                            params.x = initialX + (event.rawX - initialTouchX).toInt()
                            params.y = initialY + (event.rawY - initialTouchY).toInt()
                            window!!.window!!.attributes = params
                            true
                        }
                        else -> false
                    }
                } else false
            }

            val floatBtn = TextView(this).apply {
                text = " ⬇ تثبيت "
                setTextColor(colorText)
                textSize = 14f
                setPadding(20, 0, 20, 0)
                gravity = Gravity.CENTER
                setOnClickListener { toggleFloatingMode() }
            }

            topBar.addView(dragHandle)
            topBar.addView(floatBtn)
            root.addView(topBar)
        }

        val rows = when (currentLayout) {
            "AR" -> arabicRows
            "EN" -> englishRows
            "SYMBOLS" -> symbolRows
            "TASHKEEL" -> tashkeelRows
            else -> arabicRows
        }

        for ((index, row) in rows.withIndex()) {
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                val weight = if (index == 0) 0.8f else if (index == 1) 0.8f else 1f
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight)
            }
            for (key in row) rowView.addView(createButton(key))
            root.addView(rowView)
        }

        if (!isFloating) {
            val floatToggle = TextView(this).apply {
                text = "↗️ تحويل إلى نافذة عائمة"
                setTextColor(colorText)
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, 10, 0, 10)
                setOnClickListener { toggleFloatingMode() }
            }
            root.addView(floatToggle)
        }

        return root
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createButton(key: K): Button {
        val isGreenShortcut = (isCtrl && currentLayout == "AR" && key.display in arabicShortcutKeys) ||
                              (isCtrl && currentLayout == "EN" && key.qwerty in ctrlShortcutKeys)

        val bgDrawable = GradientDrawable().apply {
            setColor(if (isKeyActive(key)) colorActive else if (isGreenShortcut) colorShortcut else colorKey)
            cornerRadius = 15f
        }

        return Button(this).apply {
            text = labelFor(key)
            textSize = 18f
            minWidth = 0
            minimumWidth = 0
            isAllCaps = false
            setPadding(0, 0, 0, 0)
            background = bgDrawable
            setTextColor(if (isKeyActive(key)) colorBg else if (isGreenShortcut) Color.WHITE else colorText)
            typeface = Typeface.DEFAULT
            tag = key
            setOnClickListener(this@SimpleKeyboardService)
            
            val isBackspace = key.display == "⌫" || key.display == "BACK"

            // إضافة ميزة الضغط المطول
            setOnLongClickListener { v ->
                if (key.longPress.isNotEmpty()) {
                    dismissPopup()
                    showLongPressMenu(v, key.longPress)
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    true
                } else {
                    false
                }
            }

            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        if (isBackspace) {
                            startDeleting()
                            true 
                        } else {
                            if (key.display !in specialKeys) {
                                showPopup(v, (v as Button).text.toString())
                            }
                            false 
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isBackspace) {
                            stopDeleting()
                            true
                        } else {
                            dismissPopup()
                            false
                        }
                    }
                    else -> false
                }
            }

            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weightFor(key)).apply {
                setMargins(4, 4, 4, 4)
            }
        }
    }

    // --- قائمة الضغط المطول ---
    private fun showLongPressMenu(view: View, chars: List<String>) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(colorBg)
            setPadding(10, 10, 10, 10)
        }
        
        val popup = PopupWindow(layout, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = 10f
        }

        for (char in chars) {
            val btn = Button(this).apply {
                text = char
                textSize = 24f
                setTextColor(colorText)
                val bg = GradientDrawable().apply {
                    setColor(colorKey)
                    cornerRadius = 15f
                }
                background = bg
                setPadding(30, 10, 30, 10)
                setOnClickListener {
                    commit(char)
                    popup.dismiss()
                }
            }
            layout.addView(btn)
        }
        
        try {
            popup.showAsDropDown(view, 0, -view.height * 2)
        } catch (e: Exception) {}
    }

    private fun startDeleting() {
        handleSingleDelete()
        deleteRunnable = object : Runnable {
            override fun run() {
                handleSingleDelete()
                handler.postDelayed(this, 60)
            }
        }
        handler.postDelayed(deleteRunnable!!, 400)
    }

    private fun stopDeleting() {
        deleteRunnable?.let { handler.removeCallbacks(it) }
    }

    private fun handleSingleDelete() {
        if (isCtrl) {
            sendCtrlKey(KeyEvent.KEYCODE_DEL)
        } else {
            currentInputConnection?.deleteSurroundingText(1, 0)
        }
    }

    private fun adjustKeyboardHeight() {
        val params = window?.window?.attributes ?: return
        if (isFloating) return
        val height = (resources.displayMetrics.heightPixels * 0.35f * keyboardHeightScale).toInt()
        params.height = height
        window?.window?.attributes = params
    }

    private fun showPopup(view: View, text: String) {
        if (popupWindow == null) {
            val tv = TextView(this).apply {
                setTextColor(colorBg) 
                textSize = 36f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(30, 30, 30, 30)
                val bg = GradientDrawable()
                bg.setColor(colorText) 
                bg.cornerRadius = 25f
                background = bg
            }
            popupWindow = PopupWindow(tv, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false).apply {
                isOutsideTouchable = false
                isFocusable = false
            }
        }
        val tv = popupWindow?.contentView as? TextView ?: return
        tv.text = text

        val location = IntArray(2)
        view.getLocationInWindow(location)
        
        val x = location[0]
        val y = location[1] - view.height - 10
        
        try {
            popupWindow?.showAtLocation(view, Gravity.NO_GRAVITY, x, y)
        } catch (e: Exception) {}
    }

    private fun dismissPopup() {
        popupWindow?.dismiss()
    }

    private fun isKeyActive(key: K): Boolean {
        val d = key.display
        return (d == "CTRL" && isCtrl) || (d == "SHIFT" && isShift)
    }

    private fun labelFor(key: K): String = when (key.display) {
        "SWITCH", "AR/EN" -> if (currentLayout == "AR") "EN" else "ع"
        "SHIFT" -> "⇧"
        "CTRL" -> if (currentLayout == "AR") {
            if (isCtrl) "اختصار ✓" else "اختصار"
        } else {
            if (isCtrl) "Ctrl ✓" else "Ctrl"
        }
        "SPACE" -> ""
        "BACK", "⌫" -> "⌫"
        "ENTER" -> "↵"
        "◀" -> "◀"
        "▶" -> "▶"
        "▲" -> "▲"
        "▼" -> "▼"
        "➕" -> "➕"
        "➖" -> "➖"
        else -> if (currentLayout == "EN" && isShift && key.display.length == 1) key.display.uppercase() else key.display
    }

    private fun weightFor(key: K): Float = when (key.display) {
        "SPACE" -> 4f
        "SWITCH", "CTRL", "SHIFT", "ENTER", "⌫", "?123", "تشكيل", "عربي" -> 1.5f
        "◀", "▶", "▲", "▼" -> 1.2f
        "➕", "➖" -> 0.8f
        else -> 1f
    }

    override fun onClick(v: View) {
        v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        val key = v.tag as K

        // التبديل بين اللغات
        if (key.display == "SWITCH" || key.display == "AR/EN") {
            currentLayout = if (currentLayout == "AR") "EN" else "AR"
            isShift = false; isCtrl = false
            refresh()
            return
        }

        // التبديل لصفحة الرموز
        if (key.display == "?123") {
            currentLayout = "SYMBOLS"
            isCtrl = false
            refresh()
            return
        }

        // التبديل لصفحة التشكيل
        if (key.display == "تشكيل") {
            currentLayout = "TASHKEEL"
            refresh()
            return
        }

        // العودة للعربية من صفحات الرموز
        if (key.display == "عربي") {
            currentLayout = "AR"
            refresh()
            return
        }

        if (key.display == "◀" || key.display == "▶" || key.display == "▲" || key.display == "▼") {
            val ic = currentInputConnection
            val keyCode = when(key.display) {
                "◀" -> KeyEvent.KEYCODE_DPAD_LEFT
                "▶" -> KeyEvent.KEYCODE_DPAD_RIGHT
                "▲" -> KeyEvent.KEYCODE_DPAD_UP
                "▼" -> KeyEvent.KEYCODE_DPAD_DOWN
                else -> return
            }
            if (isCtrl) {
                val now = System.currentTimeMillis()
                val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
                ic?.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
                ic?.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
            } else {
                ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            }
            return
        }

        if (key.display == "➕") {
            keyboardHeightScale += 0.1f
            refresh()
            return
        }
        if (key.display == "➖") {
            keyboardHeightScale = (keyboardHeightScale - 0.1f).coerceAtLeast(0.5f)
            refresh()
            return
        }

        when (key.display) {
            "SHIFT" -> {
                if (isCtrl) isCtrl = false else isShift = !isShift
                refresh()
            }
            "CTRL" -> {
                isCtrl = !isCtrl
                if (isCtrl) isShift = false
                refresh()
            }
            "SPACE" -> { commit(" "); resetCtrl() }
            "ENTER" -> {
                if (isCtrl) { 
                    sendCtrlKey(KeyEvent.KEYCODE_ENTER); resetCtrl() 
                } else {
                    val ic = currentInputConnection
                    ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                    ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                }
            }
            else -> {
                if (isCtrl) {
                    if (currentLayout == "AR") {
                        handleArabicShortcut(key.display)
                    } else {
                        handleCtrlLetter(key.qwerty)
                    }
                    resetCtrl()
                } else {
                    val text = if (currentLayout == "EN" && isShift && key.display.length == 1) key.display.uppercase() else key.display
                    commit(text)
                    if (isShift && currentLayout == "EN") { isShift = false; refresh() }
                }
            }
        }
    }

    private fun handleArabicShortcut(char: String) {
        when (char) {
            "ن" -> sendCtrlKey(KeyEvent.KEYCODE_C)
            "ل" -> sendCtrlKey(KeyEvent.KEYCODE_V)
            "ق" -> sendCtrlKey(KeyEvent.KEYCODE_X)
            "ح" -> sendCtrlKey(KeyEvent.KEYCODE_S)
            "ت" -> sendCtrlKey(KeyEvent.KEYCODE_A)
            "ر" -> sendCtrlKey(KeyEvent.KEYCODE_Z)
            "ه" -> sendCtrlKey(KeyEvent.KEYCODE_Y)
            "ع" -> duplicateLine()
            "ش" -> Toast.makeText(this, "تم حفظ الاختصار الجديد بنجاح", Toast.LENGTH_SHORT).show()
        }
    }

    private fun duplicateLine() {
        val ic = currentInputConnection ?: return
        val text = ic.getTextBeforeCursor(1000, 0)?.toString() ?: ""
        val lines = text.split("\n")
        val currentLine = lines.lastOrNull() ?: ""
        ic.commitText("\n$currentLine", 1)
    }

    private fun handleCtrlLetter(qwerty: String) {
        val keyCode = when (qwerty.lowercase()) {
            "a" -> KeyEvent.KEYCODE_A
            "c" -> KeyEvent.KEYCODE_C
            "v" -> KeyEvent.KEYCODE_V
            "x" -> KeyEvent.KEYCODE_X
            "z" -> KeyEvent.KEYCODE_Z
            "y" -> KeyEvent.KEYCODE_Y
            "s" -> KeyEvent.KEYCODE_S
            "f" -> KeyEvent.KEYCODE_F
            else -> return
        }
        sendCtrlKey(keyCode)
    }

    private fun sendCtrlKey(keyCode: Int) {
        val ic = currentInputConnection ?: return
        val now = System.currentTimeMillis()
        val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    private fun commit(text: String) = currentInputConnection?.commitText(text, 1) ?: Unit
    private fun resetCtrl() { if (isCtrl) { isCtrl = false; refresh() } }
    
    private fun refresh() { 
        setInputView(onCreateInputView()) 
        adjustKeyboardHeight() 
    }

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    private fun toggleFloatingMode() {
        isFloating = !isFloating
        val params = window?.window?.attributes ?: return
        if (isFloating) {
            params.gravity = Gravity.TOP or Gravity.START
            params.width = (resources.displayMetrics.widthPixels * 0.90).toInt()
            params.height = (resources.displayMetrics.heightPixels * 0.50).toInt()
            params.x = 50; params.y = 400
        } else {
            params.gravity = Gravity.BOTTOM
            params.width = ViewGroup.LayoutParams.MATCH_PARENT
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT
        }
        window?.window?.attributes = params
        refresh()
    }
}