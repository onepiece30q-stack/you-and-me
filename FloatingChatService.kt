package com.youandme.app.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.youandme.app.data.CoupleHubRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Baaki apps ke upar dikhne wala draggable chat bubble + mini chat box. */
class FloatingChatService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private var root: FrameLayout? = null
    private lateinit var bubble: TextView
    private lateinit var panel: LinearLayout
    private lateinit var messagesView: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val repo by lazy { CoupleHubRepository() }
    private var pairId = ""
    private var myName = "Me"
    private var lastSeenId: String? = null
    private var expanded = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        val prefs = getSharedPreferences("ui_prefs", Context.MODE_PRIVATE)
        pairId = prefs.getString("pairId", "") ?: ""
        myName = prefs.getString("name", "Me") ?: "Me"
        if (root == null) buildOverlay()
        startListening()
        return START_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel("floating_chat", "Floating chat", NotificationManager.IMPORTANCE_MIN))
        }
        val n = Notification.Builder(this, "floating_chat")
            .setContentTitle("you&me floating chat on")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(7, n)
    }

    private fun buildOverlay() {
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(8); y = dp(240); softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE }

        bubble = TextView(this).apply {
            text = "💬"; textSize = 22f; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(dp(54), dp(54))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#CCFF6B9D")); setStroke(dp(1), Color.parseColor("#80FFFFFF")) }
        }
        val header = TextView(this).apply {
            text = "you&me 💗   (drag)"; setTextColor(Color.WHITE); textSize = 13f; setPadding(dp(6), dp(4), dp(6), dp(6))
        }
        val close = TextView(this).apply {
            text = "✕"; setTextColor(Color.WHITE); textSize = 16f; setPadding(dp(10), dp(2), dp(4), dp(6))
            setOnClickListener { setExpanded(false) }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(header, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(close)
        }
        messagesView = TextView(this).apply { setTextColor(Color.WHITE); textSize = 13f; setPadding(dp(6), dp(4), dp(6), dp(4)) }
        scroll = ScrollView(this).apply { addView(messagesView) }
        input = EditText(this).apply {
            hint = "Message..."; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); textSize = 13f; maxLines = 3
        }
        val send = Button(this).apply { text = "Send"; setOnClickListener { sendMessage() } }
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(send)
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.parseColor("#E61A1F36")); setStroke(dp(1), Color.parseColor("#55FFFFFF")) }
            addView(top)
            addView(scroll, LinearLayout.LayoutParams(dp(250), dp(170)))
            addView(inputRow)
        }
        root = FrameLayout(this).apply { addView(bubble); addView(panel) }
        makeDraggable(bubble) { setExpanded(true) }
        makeDraggable(header) {}
        wm.addView(root, lp)
    }

    private fun makeDraggable(v: View, onTap: () -> Unit) {
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - sx).toInt(); val dy = (e.rawY - sy).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    if (moved) { lp.x = ox + dx; lp.y = oy + dy; wm.updateViewLayout(root, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moved) onTap(); true }
                else -> false
            }
        }
    }

    private fun setExpanded(on: Boolean) {
        expanded = on
        bubble.visibility = if (on) View.GONE else View.VISIBLE
        panel.visibility = if (on) View.VISIBLE else View.GONE
        bubble.text = "💬"
        lp.flags = if (on) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        wm.updateViewLayout(root, lp)
    }

    private fun sendMessage() {
        val t = input.text.toString().trim()
        if (t.isEmpty() || pairId.isBlank()) return
        input.setText("")
        scope.launch { runCatching { repo.sendDirectMessage(pairId = pairId, senderName = myName, text = t) } }
    }

    private fun startListening() {
        job?.cancel()
        if (pairId.isBlank()) { messagesView.text = "Pehle app me partner link karo."; return }
        job = scope.launch {
            repo.observeDirectMessages(pairId).collect { all ->
                val list = all.filter { !it.isReaction && !it.isSticker && it.text.isNotBlank() }.takeLast(30)
                messagesView.text = list.joinToString("\n") { (if (it.senderName == myName) "Me" else it.senderName) + ": " + it.text }
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                val last = list.lastOrNull()
                if (lastSeenId != null && last != null && last.id != lastSeenId && last.senderName != myName && !expanded) bubble.text = "💬●"
                lastSeenId = last?.id ?: lastSeenId ?: ""
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { root?.let { wm.removeView(it) } }
        root = null
        super.onDestroy()
    }
}
