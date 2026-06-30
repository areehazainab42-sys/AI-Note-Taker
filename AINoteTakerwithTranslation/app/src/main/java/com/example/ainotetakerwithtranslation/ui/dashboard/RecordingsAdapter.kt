package com.example.ainotetakerwithtranslation.ui.dashboard

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import com.example.ainotetakerwithtranslation.databinding.ItemRecordingBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordingsAdapter(
    private val onItemClick: (RecordingEntity) -> Unit
) : ListAdapter<RecordingEntity, RecordingsAdapter.ViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRecordingBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemRecordingBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(recording: RecordingEntity) {
            binding.tvTitle.text = recording.title

            val seconds = recording.durationMs / 1000
            val minutes = seconds / 60
            val secs = seconds % 60
            binding.tvDuration.text = String.format("%02d:%02d", minutes, secs)

            val dateFormat = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault())
            binding.tvDate.text = dateFormat.format(Date(recording.timestamp))

            binding.tvSummaryPreview.text = recording.summary
                ?: recording.transcript?.take(100)
                ?: "Tap to view details"

            val iconRes = when (recording.sourceType) {
                "audio_upload" -> android.R.drawable.stat_sys_upload
                "video_upload" -> android.R.drawable.ic_media_play
                else -> android.R.drawable.ic_btn_speak_now
            }
            binding.ivSourceType.setImageResource(iconRes)

            binding.root.setOnClickListener { onItemClick(recording) }
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<RecordingEntity>() {
        override fun areItemsTheSame(oldItem: RecordingEntity, newItem: RecordingEntity) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: RecordingEntity, newItem: RecordingEntity) = oldItem == newItem
    }
}
