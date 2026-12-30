package lat.palm.hifzmate.ui.history

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.ItemHistoryReportBinding
import lat.palm.hifzmate.ui.common.HistoryReportItem

class HistoryAdapter(
    private val onCorrect: (sessionId: Long) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.VH>() {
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
        return VH(binding, onCorrect)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    class VH(
        private val binding: ItemHistoryReportBinding,
        private val onCorrect: (Long) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: HistoryReportItem) {
            binding.tvHistoryRange.text = item.rangeText
            binding.tvHistoryStatus.text = item.statusLabel
            binding.tvHistoryDetail.text = "${item.slotDate} • ${item.detailNote}"
            val (badge, textColor) = when (item.statusLabel) {
                "SELESAI", "BERHASIL", "MASTERED", "MURAJAAH" -> R.drawable.bg_badge_green to R.color.status_success
                "TERLEWAT", "REVOKED", "BELUM" -> R.drawable.bg_badge_red to R.color.status_missed
                else -> R.drawable.bg_badge_amber to R.color.status_partial
            }
            binding.tvHistoryStatus.setBackgroundResource(badge)
            binding.tvHistoryStatus.setTextColor(
                androidx.core.content.ContextCompat.getColor(binding.root.context, textColor)
            )
            val sessionId = item.sessionId
            binding.btnKoreksi.visibility = if (item.canCorrect && sessionId != null) View.VISIBLE else View.GONE
            binding.btnKoreksi.setOnClickListener { sessionId?.let(onCorrect) }
        }
    }
}
