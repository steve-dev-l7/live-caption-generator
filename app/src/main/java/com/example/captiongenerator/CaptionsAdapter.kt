package com.example.captiongenerator



import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.captiongenerator.databinding.ItemCaptionBinding

class CaptionsAdapter : RecyclerView.Adapter<CaptionsAdapter.CaptionViewHolder>() {

    private val items = mutableListOf<CaptionEntry>()

    fun submitCaptions(finalCaptions: List<CaptionEntry>, partial: CaptionEntry?) {
        items.clear()
        items.addAll(finalCaptions)
        if (partial != null) items.add(partial)
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CaptionViewHolder {
        val binding = ItemCaptionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return CaptionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CaptionViewHolder, position: Int) {
        holder.bind(items[position])
    }

    class CaptionViewHolder(private val binding: ItemCaptionBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: CaptionEntry) {
            binding.tvOriginal.text = entry.original
            binding.tvTranslated.text = entry.translated
            binding.root.alpha = if (entry.isPartial) 0.6f else 1.0f
        }
    }
}