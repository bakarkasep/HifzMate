package lat.palm.hifzmate.ui.history

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.ItemHistoryReportBinding
import lat.palm.hifzmate.ui.common.HistoryReportItem

class HistoryAdapter : RecyclerView.Adapter<HistoryAdapter.VH>() {
    private val items = mutableListOf<HistoryReportItem>()

    fun submitList(list: List<HistoryReportItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemHistoryReportBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    class VH(private val binding: ItemHistoryReportBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: HistoryReportItem) {
            binding.tvHistoryRange.text = item.rangeText
            binding.tvHistoryStatus.text = item.statusLabel
            binding.tvHistoryDetail.text = "${item.slotDate} • ${item.detailNote}"
            binding.tvHistoryStatus.setBackgroundResource(
                when (item.statusLabel) {
                    "BERHASIL", "MASTERED" -> R.drawable.bg_badge_green
                    "SEBAGIAN" -> R.drawable.bg_badge_amber
                    "REVOKED", "BELUM" -> R.drawable.bg_badge_red
                    else -> R.drawable.bg_badge_amber
                }
            )
            binding.btnKoreksi.setOnClickListener {
                Toast.makeText(binding.root.context, "Koreksi laporan dibuka", Toast.LENGTH_SHORT).show()
            }
            binding.btnBatalkan.setOnClickListener {
                Toast.makeText(binding.root.context, "Laporan dibatalkan (REVOKED)", Toast.LENGTH_SHORT).show()
            }
        }
    }
}