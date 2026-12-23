package lat.palm.hifzmate.ui.plan

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.ItemPlanSessionBinding
import lat.palm.hifzmate.ui.common.PlanSessionItem

class PlanSessionAdapter : RecyclerView.Adapter<PlanSessionAdapter.VH>() {
    private val items = mutableListOf<PlanSessionItem>()

    fun submitList(newItems: List<PlanSessionItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPlanSessionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    class VH(private val binding: ItemPlanSessionBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: PlanSessionItem) {
            binding.tvSlotName.text = "${item.slotName} • ${item.dateLabel}"
            binding.tvSurahRange.text = item.surahRange
            val formattedWeight = if (item.wordWeight % 1.0 == 0.0) {
                item.wordWeight.toInt().toString()
            } else {
                String.format(java.util.Locale.US, "%.1f", item.wordWeight)
            }
            binding.tvWeightDate.text = binding.root.context.getString(
                R.string.plan_weight_format,
                formattedWeight
            )
            binding.tvSessionStatus.text = item.status
            binding.tvSessionStatus.setBackgroundResource(
                when (item.status) {
                    "SELESAI" -> R.drawable.bg_badge_green
                    "HARI_INI" -> R.drawable.bg_badge_green
                    "TERLEWAT" -> R.drawable.bg_badge_red
                    else -> R.drawable.bg_badge_amber
                }
            )
        }
    }
}