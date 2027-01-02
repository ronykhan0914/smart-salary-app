package com.ronykhan.smart.salary.util

import android.content.Context
import android.media.MediaPlayer
import com.ronykhan.smart.salary.R

/**
 * Splash পটভূমি অডিও (মূল অ্যাপের allahu-akbar.mp3, res/raw/allahu_akbar.mp3)।
 *
 * HomeScreens.SplashScreen থেকে wiring (ওই ফাইল অন্য worker-এর):
 * ```
 * val player = remember { SplashAudio.play(context) }
 * DisposableEffect(Unit) { onDispose { SplashAudio.stop(player) } }
 * ```
 * অডিও চালু না হলে (কোনো ত্রুটি) null ফেরত আসে — splash থামবে না।
 */
object SplashAudio {
    fun play(context: Context, onComplete: (() -> Unit)? = null): MediaPlayer? = try {
        MediaPlayer.create(context.applicationContext, R.raw.allahu_akbar)?.apply {
            setOnCompletionListener {
                it.release()
                onComplete?.invoke()
            }
            start()
        }
    } catch (e: Exception) {
        null
    }

    fun stop(player: MediaPlayer?) {
        try {
            if (player?.isPlaying == true) player.stop()
        } catch (e: Exception) {
            // ইতিমধ্যে release হয়ে গেলে উপেক্ষা
        } finally {
            try { player?.release() } catch (e: Exception) { }
        }
    }
}
