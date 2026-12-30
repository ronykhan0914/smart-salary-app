package com.ronykhan.smart.salary.taqwa

import android.app.Activity
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ronykhan.smart.salary.MainActivity
import com.ronykhan.smart.salary.R

/** পূর্ণপর্দার নামাজের অ্যালার্ম; লক স্ক্রিনের উপর দেখায় এবং এক ট্যাপে তাকওয়া খোলে। */
class PrayerAlarmActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        val prayer = intent.getStringExtra("prayerName") ?: "নামাজ"
        val kind = intent.getStringExtra("kind") ?: "waqt"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF071D13.toInt(), 0xFF124B31.toInt(), 0xFF06140D.toInt()))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(logo, LinearLayout.LayoutParams(150, 150).apply {
            bottomMargin = 28
        })
        root.addView(TextView(this).apply {
            text = "تَقْوَى · তাকওয়া"
            textSize = 22f
            setTextColor(0xFFFFE7A0.toInt())
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = if (kind == "jamaat") "$prayer জামাতের সময় হয়েছে"
                else "$prayer নামাজের ওয়াক্ত হয়েছে"
            textSize = 25f
            setTextColor(AndroidColor.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 26, 0, 12)
        })
        root.addView(TextView(this).apply {
            text = "নামাজের জন্য প্রস্তুত হোন। মসজিদে জামাতে অংশ নিন।"
            textSize = 16f
            setTextColor(0xFFD9F3E2.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 28)
        })
        root.addView(Button(this).apply {
            text = "তাকওয়া খুলুন"
            setOnClickListener {
                startActivity(Intent(this@PrayerAlarmActivity, MainActivity::class.java)
                    .putExtra("openRoute", "taqwa")
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                finish()
            }
        }, LinearLayout.LayoutParams(-1, -2))
        root.addView(Button(this).apply {
            text = "বন্ধ করুন"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}
