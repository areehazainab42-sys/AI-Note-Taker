package com.example.ainotetakerwithtranslation.ui.common

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.ainotetakerwithtranslation.R
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

class LanguagePickerBottomSheet : BottomSheetDialogFragment() {

    data class Language(
        val code: String,
        val name: String,
        val native: String,
        val emoji: String,
        val usesGemini: Boolean = false
    )

    var onLanguageSelected: ((String) -> Unit)? = null

    private var selectedCode = "en"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_language_picker, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Apply dark background + rounded top corners to the sheet container
        (dialog as? BottomSheetDialog)?.let { sheet ->
            val container = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            container?.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_dark))
        }

        val rvLanguages = view.findViewById<RecyclerView>(R.id.rvLanguages)
        val btnContinue = view.findViewById<View>(R.id.btnContinue)

        val adapter = LanguageAdapter(LANGUAGES, selectedCode) { code ->
            selectedCode = code
        }

        rvLanguages.layoutManager = GridLayoutManager(requireContext(), 3)
        rvLanguages.adapter = adapter
        rvLanguages.itemAnimator = null

        btnContinue.setOnClickListener {
            onLanguageSelected?.invoke(selectedCode)
            dismiss()
        }
    }

    // ── Adapter ──────────────────────────────────────────────────

    private inner class LanguageAdapter(
        private val items: List<Language>,
        initialSelected: String,
        private val onSelect: (String) -> Unit
    ) : RecyclerView.Adapter<LanguageAdapter.VH>() {

        private var selectedCode = initialSelected

        inner class VH(val root: View) : RecyclerView.ViewHolder(root) {
            val tvEmoji: TextView = root.findViewById(R.id.tvEmoji)
            val tvName: TextView = root.findViewById(R.id.tvLangName)
            val tvNative: TextView = root.findViewById(R.id.tvNativeScript)
            val tvAiBadge: TextView = root.findViewById(R.id.tvAiBadge)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_language_card, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val lang = items[position]
            holder.tvEmoji.text = lang.emoji
            holder.tvName.text = lang.name
            holder.tvNative.text = lang.native
            holder.tvAiBadge.isVisible = lang.usesGemini

            holder.root.setBackgroundResource(
                if (lang.code == selectedCode) R.drawable.bg_language_card_selected
                else R.drawable.bg_language_card_normal
            )

            holder.root.setOnClickListener {
                val prev = selectedCode
                selectedCode = lang.code
                onSelect(lang.code)
                val prevIdx = items.indexOfFirst { it.code == prev }
                if (prevIdx >= 0) notifyItemChanged(prevIdx)
                notifyItemChanged(position)
            }
        }

        override fun getItemCount() = items.size
    }

    companion object {
        const val TAG = "LanguagePickerBottomSheet"

        val LANGUAGES = listOf(
            Language("en", "English",  "English",   "🇬🇧"),
            Language("ur", "Urdu",     "اردو",      "🇵🇰", usesGemini = true),
            Language("ar", "Arabic",   "العربية",   "🇸🇦"),
            Language("hi", "Hindi",    "हिंदी",     "🇮🇳"),
            Language("fr", "French",   "Français",  "🇫🇷"),
            Language("es", "Spanish",  "Español",   "🇪🇸"),
            Language("de", "German",   "Deutsch",   "🇩🇪"),
            Language("tr", "Turkish",  "Türkçe",    "🇹🇷"),
            Language("zh", "Chinese",  "中文",       "🇨🇳")
        )

        fun newInstance(onSelected: (String) -> Unit): LanguagePickerBottomSheet {
            return LanguagePickerBottomSheet().also {
                it.onLanguageSelected = onSelected
            }
        }
    }
}
