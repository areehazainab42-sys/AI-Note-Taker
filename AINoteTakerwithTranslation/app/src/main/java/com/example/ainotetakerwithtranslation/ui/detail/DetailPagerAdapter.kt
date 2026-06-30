package com.example.ainotetakerwithtranslation.ui.detail

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.ainotetakerwithtranslation.R

class DetailPagerAdapter : RecyclerView.Adapter<DetailPagerAdapter.PageViewHolder>() {

    companion object {
        const val TAB_TRANSCRIPT = 0
        const val TAB_SUMMARY = 1
        const val TAB_CHAT = 2
        const val PAGE_COUNT = 3
    }

    private val layouts = intArrayOf(
        R.layout.page_transcript,
        R.layout.page_summary,
        R.layout.page_chat
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(layouts[viewType], parent, false)
        return PageViewHolder(view)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        // Binding handled by DetailFragment via view references
    }

    override fun getItemCount(): Int = PAGE_COUNT

    override fun getItemViewType(position: Int): Int = position

    class PageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
