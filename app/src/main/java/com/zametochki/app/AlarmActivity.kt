package com.zametochki.app

import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmActivity : Activity() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var clock: Runnable? = null
    private var id = -1
    private var title = "Напоминание"
    private var emoji = "🔔"
    private var time = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "Напоминание"
        emoji = intent.getStringExtra(AlarmScheduler.EXTRA_EMOJI) ?: "🔔"
        time = intent.getStringExtra(AlarmScheduler.EXTRA_TIME) ?: ""

        setContentView(buildUi())
        startSoundAndVibration()
    }

    private fun buildUi(): LinearLayout {
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        val ink = Store.alarmInk(this)
        val inkSoft = (ink and 0x00FFFFFF) or 0xB3000000.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(px(28), px(28), px(28), px(28))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, Store.alarmColors(this@AlarmActivity)
            )
        }

        val cap = TextView(this).apply {
            text = "СЕЙЧАС"; setTextColor(inkSoft); textSize = 13f; gravity = Gravity.CENTER
        }
        val nowTv = TextView(this).apply {
            setTextColor(ink); textSize = 64f; gravity = Gravity.CENTER
            text = nowHM()
        }
        val titleTv = TextView(this).apply {
            text = "$emoji $title"; setTextColor(ink); textSize = 22f; gravity = Gravity.CENTER
            setPadding(0, px(6), 0, px(2))
        }
        val sub = TextView(this).apply {
            text = "будильник на $time"; setTextColor(inkSoft); textSize = 14f; gravity = Gravity.CENTER
            setPadding(0, 0, 0, px(24))
        }

        val done = Button(this).apply {
            text = "Я сделал(а)  ✓"; setTextColor(0xFF1F9E72.toInt()); textSize = 17f
            background = pill(Color.WHITE); setOnClickListener { onDone() }
        }
        val snooze = Button(this).apply {
            text = "Ещё 5 минут…"; setTextColor(ink); textSize = 16f
            background = pill(0x55FFFFFF); setOnClickListener { onSnooze() }
        }

        val lp = LinearLayout.LayoutParams(px(260), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = px(10)
        }
        root.addView(cap)
        root.addView(nowTv)
        root.addView(titleTv)
        root.addView(sub)
        root.addView(done, lp)
        root.addView(snooze, lp)

        clock = object : Runnable {
            override fun run() { nowTv.text = nowHM(); handler.postDelayed(this, 1000) }
        }
        handler.post(clock!!)
        return root
    }

    private fun pill(color: Int): GradientDrawable {
        val dp = resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(color); cornerRadius = 24f * dp
            setPadding(0, (14 * dp).toInt(), 0, (14 * dp).toInt())
        }
    }

    private fun onDone() {
        if (id >= 0) Store.appendDone(this, id, Store.todayKey())
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(id)
        stop(); finish()
    }

    private fun onSnooze() {
        AlarmScheduler.snooze(this, id, title, emoji, time)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(id)
        stop(); finish()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true); setTurnScreenOn(true)
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                .requestDismissKeyguard(this, null)
        }
    }

    private fun startSoundAndVibration() {
        if (Store.playSound(this)) {
            val custom = if (Store.useCustom(this)) Store.soundUri(this) else null
            val uri = if (!custom.isNullOrBlank()) Uri.parse(custom)
            else (RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
            val vol = Store.volume(this) / 100f
            runCatching {
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    )
                    isLooping = true
                    setDataSource(this@AlarmActivity, uri)
                    setVolume(vol, vol)
                    prepare(); start()
                }
            }
        }
        if (Store.playVibe(this)) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 250, 400, 250, 400), 0))
        }
    }

    private fun stop() {
        runCatching { player?.run { if (isPlaying) stop(); release() } }
        player = null
        vibrator?.cancel()
        clock?.let { handler.removeCallbacks(it) }
    }

    private fun nowHM(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    override fun onDestroy() { super.onDestroy(); stop() }
}
