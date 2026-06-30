package com.example.ainotetakerwithtranslation.ui.splash

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.example.ainotetakerwithtranslation.data.local.LaunchPreferences
import com.example.ainotetakerwithtranslation.databinding.ActivitySplashBinding
import com.example.ainotetakerwithtranslation.ui.onboarding.OnboardingActivity
import com.example.ainotetakerwithtranslation.MainActivity

class SplashActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())

    private val navigateRunnable = Runnable {
        val nextActivity = if (LaunchPreferences.isOnboardingCompleted(this)) {
            MainActivity::class.java
        } else {
            OnboardingActivity::class.java
        }
        startActivity(Intent(this, nextActivity))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        handler.postDelayed(navigateRunnable, SPLASH_DURATION_MS)
    }

    override fun onDestroy() {
        handler.removeCallbacks(navigateRunnable)
        super.onDestroy()
    }

    companion object {
        private const val SPLASH_DURATION_MS = 3_000L
    }
}
