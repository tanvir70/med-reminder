package com.pristha.medreminder.ui.home

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.pristha.medreminder.R
import com.pristha.medreminder.data.entity.DoseEvent
import com.pristha.medreminder.data.entity.DoseStatus
import com.pristha.medreminder.data.entity.Medicine
import com.pristha.medreminder.databinding.ItemTodayDoseBinding
import com.pristha.medreminder.util.TimeUtils

/** One card per (medicine, time-of-day) slot for today (plan §6.1). */
data class TodayDoseItem(
    val medicine: Medicine,
    val time: String,
    val event: DoseEvent?
)

class TodayAdapter(
    private val onTap: (TodayDoseItem) -> Unit
) : RecyclerView.Adapter<TodayAdapter.VH>() {

    private val items = mutableListOf<TodayDoseItem>()

    fun submit(list: List<TodayDoseItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    class VH(val binding: ItemTodayDoseBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemTodayDoseBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val binding = holder.binding
        val context = binding.root.context

        binding.nameText.text = item.medicine.name
        binding.doseText.text = item.medicine.doseText
        binding.timeText.text = TimeUtils.formatClock(item.time)

        val photo = item.medicine.photoUriList().firstOrNull()
        if (photo != null) {
            binding.photo.setImageURI(Uri.parse(photo))
        }
        if (photo == null || binding.photo.drawable == null) {
            binding.photo.setImageResource(R.drawable.ic_pill)
        }

        // Status is conveyed by icon shape AND color, never color alone.
        val iconRes: Int
        val descRes: Int
        when (item.event?.status) {
            DoseStatus.TAKEN -> { iconRes = R.drawable.ic_status_taken; descRes = R.string.status_taken }
            DoseStatus.MISSED -> { iconRes = R.drawable.ic_status_missed; descRes = R.string.status_missed }
            DoseStatus.PENDING, DoseStatus.SNOOZED -> {
                iconRes = R.drawable.ic_status_pending; descRes = R.string.status_pending
            }
            null -> { iconRes = R.drawable.ic_status_upcoming; descRes = R.string.status_upcoming }
        }
        binding.statusIcon.setImageResource(iconRes)
        binding.statusIcon.contentDescription = context.getString(descRes)

        // Nice-to-have from plan §6.1: tapping a card re-plays the TTS.
        binding.root.setOnClickListener { onTap(item) }
    }
}
