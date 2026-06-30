package com.example.ainotetakerwithtranslation.ui.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import com.example.ainotetakerwithtranslation.AINoteTakerApp
import com.example.ainotetakerwithtranslation.R
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import com.example.ainotetakerwithtranslation.databinding.FragmentDetailBinding
import com.google.android.material.tabs.TabLayoutMediator
import io.noties.markwon.Markwon
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DetailFragment : Fragment() {
    private var _binding: FragmentDetailBinding? = null
    private val binding get() = _binding!!

    private val tabTitles = arrayOf("Transcript", "Summary", "Chat")
    private var recordingId: Long = -1L

    private lateinit var viewModel: DetailViewModel
    private lateinit var app: AINoteTakerApp
    private lateinit var markwon: Markwon
    private var isTranscriptOriginalExpanded = false
    private var isSummaryOriginalExpanded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recordingId = arguments?.getLong("recordingId", -1L) ?: -1L
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        app = requireActivity().application as AINoteTakerApp
        markwon = Markwon.create(requireContext())
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return DetailViewModel(app.repository, app.geminiService) as T
            }
        })[DetailViewModel::class.java]

        setupViewPager()
        setupToolbar()

        if (recordingId != -1L) {
            viewModel.loadRecording(recordingId)
        }

        // Wait for pages to lay out, then setup interactions and observers
        binding.viewPager.post {
            setupPageInteractions()
            observeViewModel()

            // Auto-transcribe uploaded files that have no transcript
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.recording.collect { recording ->
                    if (recording != null && recording.transcript.isNullOrEmpty()) {
                        viewModel.transcribeIfNeeded(app.transcriptionService)
                        return@collect
                    }
                }
            }
        }
    }

    private fun setupViewPager() {
        val adapter = DetailPagerAdapter()
        binding.viewPager.adapter = adapter
        binding.viewPager.offscreenPageLimit = 3

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = tabTitles[position]
        }.attach()
    }

    private fun setupToolbar() {
        binding.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.btnShare.setOnClickListener {
            val recording = viewModel.recording.value ?: return@setOnClickListener
            val shareText = buildString {
                appendLine(recording.title)
                recording.transcript?.let { appendLine("\n--- Transcript ---\n$it") }
                viewModel.transcriptTranslation.value?.takeIf { it.isNotBlank() }?.let {
                    val target = viewModel.transcriptTranslationLanguage.value
                    val header = if (target.isNullOrBlank()) {
                        "--- Translated Transcript ---"
                    } else {
                        "--- Translated Transcript ($target) ---"
                    }
                    appendLine("\n$header\n$it")
                }
                recording.summary?.let { appendLine("\n--- Summary ---\n$it") }
                viewModel.summaryTranslation.value?.takeIf { it.isNotBlank() }?.let {
                    val target = viewModel.summaryTranslationLanguage.value
                    val header = if (target.isNullOrBlank()) {
                        "--- Translated Summary ---"
                    } else {
                        "--- Translated Summary ($target) ---"
                    }
                    appendLine("\n$header\n$it")
                }
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            startActivity(Intent.createChooser(intent, getString(R.string.share_note)))
        }
    }

    private fun getPageView(position: Int): View? {
        val rv = binding.viewPager.getChildAt(0) as? RecyclerView ?: return null
        return rv.findViewHolderForAdapterPosition(position)?.itemView
    }

    private fun setupPageInteractions() {
        // --- Transcript tab ---
        val transcriptPage = getPageView(DetailPagerAdapter.TAB_TRANSCRIPT)
        val transcriptSpinner = transcriptPage?.findViewById<AutoCompleteTextView>(R.id.spinnerTranscriptLanguage)
        setupLanguagePicker(transcriptSpinner)
        transcriptPage?.findViewById<View>(R.id.btnTranslateTranscript)?.setOnClickListener {
            val selectedLang = transcriptSpinner?.text?.toString().orEmpty().ifBlank { "English" }
            viewModel.translateTranscript(selectedLang)
        }
        transcriptPage?.findViewById<View>(R.id.btnCopyTranscriptTranslation)?.setOnClickListener {
            copyToClipboard(viewModel.transcriptTranslation.value ?: "")
        }
        transcriptPage?.findViewById<View>(R.id.btnSeeMoreTranscript)?.setOnClickListener {
            isTranscriptOriginalExpanded = !isTranscriptOriginalExpanded
            viewModel.recording.value?.let { updateTranscriptTab(it) }
        }

        // --- Summary tab ---
        val summaryPage = getPageView(DetailPagerAdapter.TAB_SUMMARY)
        val summarySpinner = summaryPage?.findViewById<AutoCompleteTextView>(R.id.spinnerSummaryLanguage)
        setupLanguagePicker(summarySpinner)
        summaryPage?.findViewById<View>(R.id.btnGenerateSummary)?.setOnClickListener {
            viewModel.generateSummary()
        }
        summaryPage?.findViewById<View>(R.id.btnCopySummary)?.setOnClickListener {
            copyToClipboard(viewModel.recording.value?.summary ?: "")
        }
        summaryPage?.findViewById<View>(R.id.btnTranslateSummary)?.setOnClickListener {
            val selectedLang = summarySpinner?.text?.toString().orEmpty().ifBlank { "English" }
            viewModel.translateSummary(selectedLang)
        }
        summaryPage?.findViewById<View>(R.id.btnCopySummaryTranslation)?.setOnClickListener {
            copyToClipboard(viewModel.summaryTranslation.value ?: "")
        }
        summaryPage?.findViewById<View>(R.id.btnSeeMoreSummary)?.setOnClickListener {
            isSummaryOriginalExpanded = !isSummaryOriginalExpanded
            viewModel.recording.value?.let { updateSummaryTab(it) }
        }

        // --- Chat tab ---
        val chatPage = getPageView(DetailPagerAdapter.TAB_CHAT)
        if (chatPage != null) {
            val etInput = chatPage.findViewById<EditText>(R.id.etChatInput)
            val btnSend = chatPage.findViewById<View>(R.id.btnSendChat)
            val chipExam = chatPage.findViewById<View>(R.id.chipPromptExam)
            val chipSimple = chatPage.findViewById<View>(R.id.chipPromptSimple)
            val chipActions = chatPage.findViewById<View>(R.id.chipPromptActions)

            val sendMessage = {
                val question = etInput?.text?.toString()?.trim() ?: ""
                if (question.isNotEmpty()) {
                    viewModel.askQuestion(question)
                    etInput?.text?.clear()
                }
            }

            btnSend?.setOnClickListener { sendMessage() }
            chipExam?.setOnClickListener {
                etInput?.setText(getString(R.string.chat_prompt_exam))
                sendMessage()
            }
            chipSimple?.setOnClickListener {
                etInput?.setText(getString(R.string.chat_prompt_simple))
                sendMessage()
            }
            chipActions?.setOnClickListener {
                etInput?.setText(getString(R.string.chat_prompt_actions))
                sendMessage()
            }
            etInput?.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendMessage()
                    true
                } else false
            }

            // Push input bar above keyboard (enableEdgeToEdge blocks adjustResize)
            val scrollView = chatPage.findViewById<ScrollView>(R.id.scrollMessages)
            chatPage.viewTreeObserver.addOnGlobalLayoutListener {
                val rect = android.graphics.Rect()
                chatPage.getWindowVisibleDisplayFrame(rect)
                val screenHeight = chatPage.rootView.height
                val keypadHeight = screenHeight - rect.bottom
                val navBarHeight = androidx.core.view.ViewCompat.getRootWindowInsets(chatPage)
                    ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
                val offset = maxOf(keypadHeight - navBarHeight, 0)
                chatPage.setPadding(0, 0, 0, offset)
                if (offset > 0) scrollView?.post { scrollView.fullScroll(View.FOCUS_DOWN) }
            }
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Observe recording data
                launch {
                    viewModel.recording.collect { recording ->
                        if (recording == null) return@collect
                        updateUI(recording)
                    }
                }

                // Observe summary loading
                launch {
                    viewModel.isSummaryLoading.collect { isLoading ->
                        binding.viewPager.post {
                            val page = getPageView(DetailPagerAdapter.TAB_SUMMARY)
                            page?.findViewById<View>(R.id.summaryLoading)?.isVisible = isLoading
                            if (isLoading) {
                                page?.findViewById<View>(R.id.btnGenerateSummary)?.isVisible = false
                            }
                        }
                    }
                }

                // Observe transcript translate loading
                launch {
                    viewModel.isTranscriptTranslateLoading.collect { isLoading ->
                        binding.viewPager.post {
                            val page = getPageView(DetailPagerAdapter.TAB_TRANSCRIPT)
                            page?.findViewById<View>(R.id.transcriptTranslateLoading)?.isVisible = isLoading
                        }
                    }
                }

                // Observe summary translate loading
                launch {
                    viewModel.isSummaryTranslateLoading.collect { isLoading ->
                        binding.viewPager.post {
                            val page = getPageView(DetailPagerAdapter.TAB_SUMMARY)
                            page?.findViewById<View>(R.id.summaryTranslateLoading)?.isVisible = isLoading
                        }
                    }
                }

                // Observe transcription loading
                launch {
                    viewModel.isTranscribing.collect { isTranscribing ->
                        binding.viewPager.post {
                            val page = getPageView(DetailPagerAdapter.TAB_TRANSCRIPT)
                            if (page != null) {
                                val emptyView = page.findViewById<LinearLayout>(R.id.emptyTranscript)
                                if (isTranscribing && emptyView != null) {
                                    emptyView.isVisible = true
                                }
                            }
                        }
                    }
                }

                // Show chunk-level progress during long (1h+) transcriptions
                launch {
                    viewModel.transcribeProgress.collect { progress ->
                        if (!viewModel.isTranscribing.value) return@collect
                        binding.viewPager.post {
                            val page = getPageView(DetailPagerAdapter.TAB_TRANSCRIPT) ?: return@post
                            val emptyView = page.findViewById<LinearLayout>(R.id.emptyTranscript) ?: return@post
                            val textViews = (0 until emptyView.childCount)
                                .map { emptyView.getChildAt(it) }
                                .filterIsInstance<TextView>()
                            if (textViews.size >= 2) {
                                val pct = (progress * 100).toInt()
                                textViews[0].text = "Transcribing... $pct%"
                                textViews[1].text = "Uploading and transcribing audio"
                            }
                        }
                    }
                }

                // Observe chat messages
                launch {
                    viewModel.chatHistory.collect { messages ->
                        binding.viewPager.post { updateChatUI(messages) }
                    }
                }
            }
        }
    }

    private fun updateUI(recording: RecordingEntity) {
        val displayLanguage = recording.languageCode
            .takeIf { it.isNotBlank() && it.lowercase() != "und" }
            ?.uppercase()
            ?: "UNKNOWN"

        // Header
        binding.tvNoteTitle.text = recording.title
        val dateFormat = SimpleDateFormat("MMM dd, yyyy \u2022 HH:mm", Locale.getDefault())
        binding.tvNoteDate.text = dateFormat.format(Date(recording.timestamp))

        binding.viewPager.post {
            updateTranscriptTab(recording, displayLanguage)
            updateSummaryTab(recording)
        }
    }

    private fun updateTranscriptTab(recording: RecordingEntity, displayLanguage: String? = null) {
        val transcriptPage = getPageView(DetailPagerAdapter.TAB_TRANSCRIPT) ?: return
        val transcriptContent = transcriptPage.findViewById<View>(R.id.transcriptContent)
        val tvTranscript = transcriptPage.findViewById<TextView>(R.id.tvTranscript)
        val btnSeeMore = transcriptPage.findViewById<TextView>(R.id.btnSeeMoreTranscript)
        val emptyView = transcriptPage.findViewById<View>(R.id.emptyTranscript)
        val tvBadge = transcriptPage.findViewById<TextView>(R.id.tvLanguageBadge)
        val spinner = transcriptPage.findViewById<AutoCompleteTextView>(R.id.spinnerTranscriptLanguage)
        val resultCard = transcriptPage.findViewById<View>(R.id.transcriptTranslationResult)
        val tvTranslation = transcriptPage.findViewById<TextView>(R.id.tvTranscriptTranslation)
        val tvTranslationHeader = transcriptPage.findViewById<TextView>(R.id.tvTranscriptTranslationHeader)

        val badgeLanguage = displayLanguage ?: recording.languageCode
            .takeIf { it.isNotBlank() && it.lowercase() != "und" }
            ?.uppercase()
            ?: "UNKNOWN"
        val confidence = recording.languageConfidence
        tvBadge?.text = if (confidence != null) {
            getString(
                R.string.transcript_badge_confidence_template,
                badgeLanguage,
                (confidence * 100).toInt()
            )
        } else {
            getString(R.string.transcript_badge_template, badgeLanguage)
        }

        if (recording.transcript.isNullOrEmpty()) {
            transcriptContent?.isVisible = false
            emptyView?.isVisible = true
            return
        }

        transcriptContent?.isVisible = true
        emptyView?.isVisible = false
        tvTranscript?.text = recording.transcript
        applyOriginalPreview(tvTranscript, btnSeeMore, isTranscriptOriginalExpanded)

        val targetLanguage = viewModel.transcriptTranslationLanguage.value
        if (!targetLanguage.isNullOrBlank()) {
            spinner?.setText(targetLanguage, false)
        }

        val translationText = viewModel.transcriptTranslation.value
        if (translationText.isNullOrBlank()) {
            resultCard?.isVisible = false
        } else {
            resultCard?.isVisible = true
            tvTranslation?.let { markwon.setMarkdown(it, translationText) }
            tvTranslationHeader?.text = if (targetLanguage.isNullOrBlank()) {
                getString(R.string.translated_transcript_header)
            } else {
                getString(R.string.translated_header_with_language, getString(R.string.translated_transcript_header), targetLanguage)
            }
        }
    }

    private fun updateSummaryTab(recording: RecordingEntity) {
        val summaryPage = getPageView(DetailPagerAdapter.TAB_SUMMARY) ?: return
        val btnGenerate = summaryPage.findViewById<View>(R.id.btnGenerateSummary)
        val summaryContent = summaryPage.findViewById<View>(R.id.summaryContent)
        val summaryTranslationSection = summaryPage.findViewById<View>(R.id.summaryTranslationSection)
        val tvSummary = summaryPage.findViewById<TextView>(R.id.tvSummary)
        val btnSeeMore = summaryPage.findViewById<TextView>(R.id.btnSeeMoreSummary)
        val spinner = summaryPage.findViewById<AutoCompleteTextView>(R.id.spinnerSummaryLanguage)
        val translationResult = summaryPage.findViewById<View>(R.id.summaryTranslationResult)
        val tvSummaryTranslation = summaryPage.findViewById<TextView>(R.id.tvSummaryTranslation)
        val tvSummaryTranslationHeader = summaryPage.findViewById<TextView>(R.id.tvSummaryTranslationHeader)

        if (recording.summary.isNullOrEmpty()) {
            btnGenerate?.isVisible = !viewModel.isSummaryLoading.value
            summaryContent?.isVisible = false
            summaryTranslationSection?.isVisible = false
            translationResult?.isVisible = false
            return
        }

        btnGenerate?.isVisible = false
        summaryContent?.isVisible = true
        summaryTranslationSection?.isVisible = true
        tvSummary?.let { markwon.setMarkdown(it, recording.summary ?: "") }
        applyOriginalPreview(tvSummary, btnSeeMore, isSummaryOriginalExpanded)

        val targetLanguage = viewModel.summaryTranslationLanguage.value
        if (!targetLanguage.isNullOrBlank()) {
            spinner?.setText(targetLanguage, false)
        }

        val translationText = viewModel.summaryTranslation.value
        if (translationText.isNullOrBlank()) {
            translationResult?.isVisible = false
        } else {
            translationResult?.isVisible = true
            tvSummaryTranslation?.let { markwon.setMarkdown(it, translationText) }
            tvSummaryTranslationHeader?.text = if (targetLanguage.isNullOrBlank()) {
                getString(R.string.translated_summary_header)
            } else {
                getString(R.string.translated_header_with_language, getString(R.string.translated_summary_header), targetLanguage)
            }
        }
    }

    private fun setupLanguagePicker(spinner: AutoCompleteTextView?) {
        if (spinner == null) return
        val languages = resources.getStringArray(R.array.languages_display)
        val langAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            languages
        )
        spinner.setAdapter(langAdapter)
        spinner.setOnClickListener { spinner.showDropDown() }
        if (spinner.text.isNullOrBlank()) {
            spinner.setText("English", false)
        }
    }

    private fun applyOriginalPreview(content: TextView?, seeMore: TextView?, isExpanded: Boolean) {
        if (content == null || seeMore == null) return
        content.maxLines = if (isExpanded) Int.MAX_VALUE else 2
        content.ellipsize = if (isExpanded) null else android.text.TextUtils.TruncateAt.END
        seeMore.text = getString(if (isExpanded) R.string.see_less else R.string.see_more)
        seeMore.isVisible = content.text?.length ?: 0 > 120
    }

    private fun updateChatUI(messages: List<Pair<String, String>>) {
        val chatPage = getPageView(DetailPagerAdapter.TAB_CHAT) ?: return
        val container = chatPage.findViewById<LinearLayout>(R.id.messagesContainer) ?: return
        val scrollView = chatPage.findViewById<ScrollView>(R.id.scrollMessages) ?: return
        val emptyState = chatPage.findViewById<View>(R.id.chatEmptyState)

        if (messages.isEmpty()) {
            emptyState?.isVisible = true
            scrollView.isVisible = false
            return
        }

        emptyState?.isVisible = false
        scrollView.isVisible = true
        container.removeAllViews()

        for ((role, message) in messages) {
            val tv = TextView(requireContext()).apply {
                textSize = 14f
                setPadding(32, 20, 32, 20)

                if (role == "User") {
                    text = message
                    setBackgroundResource(R.drawable.bg_button_gradient)
                    setTextColor(resources.getColor(R.color.white, null))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        gravity = Gravity.END
                        topMargin = 8
                        bottomMargin = 8
                        marginStart = 80
                    }
                } else {
                    setBackgroundResource(R.drawable.bg_note_card)
                    setTextColor(resources.getColor(R.color.text_primary, null))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        gravity = Gravity.START
                        topMargin = 8
                        bottomMargin = 8
                        marginEnd = 80
                    }
                }
            }
            if (role != "User") markwon.setMarkdown(tv, message)
            container.addView(tv)
        }

        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun copyToClipboard(text: String) {
        if (text.isEmpty()) return
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.note_content_clipboard_label), text))
        Toast.makeText(requireContext(), getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
