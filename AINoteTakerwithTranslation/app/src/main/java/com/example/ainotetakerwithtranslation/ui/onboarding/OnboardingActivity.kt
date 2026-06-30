package com.example.ainotetakerwithtranslation.ui.onboarding

import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.viewpager2.widget.ViewPager2
import com.example.ainotetakerwithtranslation.MainActivity
import com.example.ainotetakerwithtranslation.R
import com.example.ainotetakerwithtranslation.data.local.LaunchPreferences
import com.example.ainotetakerwithtranslation.databinding.ActivityOnboardingBinding
import kotlin.math.abs

class OnboardingActivity : AppCompatActivity() {
    private lateinit var binding: ActivityOnboardingBinding
    private lateinit var pageChangeCallback: ViewPager2.OnPageChangeCallback

    private val pages by lazy {
        listOf(
            OnboardingPage(
                iconRes = R.drawable.illus_onboarding_record,
                title = getString(R.string.onboarding_title_record),
                description = getString(R.string.onboarding_desc_record)
            ),
            OnboardingPage(
                iconRes = R.drawable.illus_onboarding_summary,
                title = getString(R.string.onboarding_title_summary),
                description = getString(R.string.onboarding_desc_summary)
            ),
            OnboardingPage(
                iconRes = R.drawable.illus_onboarding_translate,
                title = getString(R.string.onboarding_title_translate_chat),
                description = getString(R.string.onboarding_desc_translate_chat)
            )
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupPager()
        setupButtons()
        updateUiForPage(0)
    }

    private fun setupPager() {
        binding.onboardingPager.adapter = OnboardingPagerAdapter(pages)
        binding.onboardingPager.offscreenPageLimit = 1
        binding.onboardingPager.setPageTransformer { page, position ->
            val absPos = abs(position)
            page.alpha = 1f - 0.4f * absPos.coerceAtMost(1f)
            page.scaleX = 1f - 0.06f * absPos.coerceAtMost(1f)
            page.scaleY = 1f - 0.06f * absPos.coerceAtMost(1f)
        }
        createDots(pages.size)

        pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateUiForPage(position)
            }
        }
        binding.onboardingPager.registerOnPageChangeCallback(pageChangeCallback)
    }

    private fun setupButtons() {
        binding.btnSkip.setOnClickListener {
            completeOnboardingAndContinue()
        }

        binding.btnNext.setOnClickListener {
            val current = binding.onboardingPager.currentItem
            if (current < pages.lastIndex) {
                binding.onboardingPager.currentItem = current + 1
            } else {
                completeOnboardingAndContinue()
            }
        }
    }

    private fun createDots(count: Int) {
        binding.dotsContainer.removeAllViews()
        val gap = 4.dp
        val height = 8.dp
        repeat(count) {
            val dotView = View(this).apply {
                background = ContextCompat.getDrawable(
                    this@OnboardingActivity,
                    R.drawable.bg_onboarding_dot_inactive
                )
            }
            val params = LinearLayout.LayoutParams(DOT_INACTIVE_DP.dp, height).apply {
                marginStart = gap
                marginEnd = gap
            }
            binding.dotsContainer.addView(dotView, params)
        }
    }

    private val Int.dp: Int
        get() = (this * Resources.getSystem().displayMetrics.density).toInt()

    private fun updateUiForPage(position: Int) {
        for (index in 0 until binding.dotsContainer.childCount) {
            val dot = binding.dotsContainer.getChildAt(index)
            val isActive = index == position
            dot.background = ContextCompat.getDrawable(
                this,
                if (isActive) R.drawable.bg_onboarding_dot_active
                else R.drawable.bg_onboarding_dot_inactive
            )
            val targetWidth = if (isActive) DOT_ACTIVE_DP.dp else DOT_INACTIVE_DP.dp
            val params = dot.layoutParams as LinearLayout.LayoutParams
            if (params.width != targetWidth) {
                params.width = targetWidth
                dot.layoutParams = params
            }
        }

        val isLastPage = position == pages.lastIndex
        binding.tvNextButton.text = if (isLastPage) {
            getString(R.string.onboarding_get_started)
        } else {
            getString(R.string.onboarding_next)
        }
    }

    companion object {
        private const val DOT_ACTIVE_DP = 22
        private const val DOT_INACTIVE_DP = 8
    }

    private fun completeOnboardingAndContinue() {
        LaunchPreferences.setOnboardingCompleted(this, true)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onDestroy() {
        binding.onboardingPager.unregisterOnPageChangeCallback(pageChangeCallback)
        super.onDestroy()
    }
}
