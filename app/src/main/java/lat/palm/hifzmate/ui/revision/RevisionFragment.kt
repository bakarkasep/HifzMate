package lat.palm.hifzmate.ui.revision

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.ui.common.SoundEffects
import lat.palm.hifzmate.databinding.DialogRevisionReadBinding
import lat.palm.hifzmate.databinding.FragmentRevisionBinding
import lat.palm.hifzmate.databinding.ItemRevisionBinding
import lat.palm.hifzmate.domain.model.RevisionInterval
import lat.palm.hifzmate.ui.common.AppViewModelFactory
import lat.palm.hifzmate.ui.common.ErrorStringMapper
import lat.palm.hifzmate.ui.common.SurahNames

/** Layar Murajaah: buat jadwal manual (ayat bebas + jeda yang dicentang) dan tandai selesai. */
class RevisionFragment : Fragment() {
    private var _binding: FragmentRevisionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RevisionViewModel by viewModels {
        AppViewModelFactory((requireActivity().application as HifzMateApp).container)
    }

    private val surahLabels = (1..114).map { "$it. ${SurahNames.get(it)}" }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRevisionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, surahLabels)
        binding.etRevStartSurah.setAdapter(adapter)
        binding.etRevEndSurah.setAdapter(adapter)
        binding.etRevStartSurah.setText(surahLabels[0], false)
        binding.etRevEndSurah.setText(surahLabels[0], false)

        // Surah akhir mengikuti surah awal kecuali pengguna memilih lain, supaya cukup isi nomor ayat.
        binding.etRevStartSurah.setOnItemClickListener { _, _, position, _ ->
            binding.etRevEndSurah.setText(surahLabels[position], false)
        }

        binding.btnCreateRevision.setOnClickListener { submit() }

        viewModel.list.observe(viewLifecycleOwner) { render(it) }

        viewModel.event.observe(viewLifecycleOwner) { ev ->
            when (ev) {
                null -> return@observe
                is RevisionEvent.Created ->
                    toast(getString(R.string.revision_created, ev.count))
                is RevisionEvent.Completed -> toast(getString(R.string.revision_completed))
                is RevisionEvent.Rejected ->
                    toast(getString(ErrorStringMapper.getRevisionErrorMessage(ev.error)))
                is RevisionEvent.AyahMissing ->
                    toast(getString(R.string.revision_err_ayah_missing, ev.surahId, ev.ayahNumber))
                is RevisionEvent.Failed -> toast(ev.message)
            }
            viewModel.clearEvent()
        }
    }

    private fun submit() {
        val startSurah = surahLabels.indexOf(binding.etRevStartSurah.text?.toString()) + 1
        val endSurah = surahLabels.indexOf(binding.etRevEndSurah.text?.toString()) + 1
        if (startSurah == 0 || endSurah == 0) {
            toast(getString(R.string.revision_err_surah_pick))
            return
        }
        val startAyah = binding.etRevStartAyah.text?.toString()?.trim()?.toIntOrNull()
        val endAyah = binding.etRevEndAyah.text?.toString()?.trim()?.toIntOrNull()
        if (startAyah == null || endAyah == null) {
            toast(getString(R.string.revision_err_ayah_input))
            return
        }
        val chips = mapOf(
            binding.chipD1 to RevisionInterval.D1,
            binding.chipD3 to RevisionInterval.D3,
            binding.chipD7 to RevisionInterval.D7,
            binding.chipD14 to RevisionInterval.D14,
            binding.chipD30 to RevisionInterval.D30,
            binding.chipD60 to RevisionInterval.D60,
            binding.chipD90 to RevisionInterval.D90
        )
        val intervals = chips.filterKeys { it.isChecked }.values.toSet()
        viewModel.create(startSurah, startAyah, endSurah, endAyah, intervals)
    }

    private fun render(data: RevisionListUi) {
        binding.llPending.removeAllViews()
        binding.llDone.removeAllViews()
        data.pending.forEach { binding.llPending.addView(rowView(it, binding.llPending)) }
        data.done.forEach { binding.llDone.addView(rowView(it, binding.llDone)) }
        binding.tvPendingEmpty.visibility = if (data.pending.isEmpty()) View.VISIBLE else View.GONE
        binding.tvDoneEmpty.visibility = if (data.done.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun rowView(row: RevisionRowUi, parent: LinearLayout): View {
        val item = ItemRevisionBinding.inflate(LayoutInflater.from(requireContext()), parent, false)
        item.tvRevisionRange.text = ErrorStringMapper.formatRange(requireContext(), row.ranges)
        val done = row.kind == RevisionRowKind.DONE
        item.tvRevisionMeta.text = getString(
            if (done) R.string.revision_meta_done else R.string.revision_meta_pending,
            row.scheduledDate.toString(),
            row.stage
        )
        item.tvRevisionBadge.setText(
            when (row.kind) {
                RevisionRowKind.OVERDUE -> R.string.revision_badge_overdue
                RevisionRowKind.TODAY -> R.string.revision_badge_today
                RevisionRowKind.UPCOMING -> R.string.revision_badge_upcoming
                RevisionRowKind.DONE -> R.string.revision_badge_done
            }
        )
        item.tvRevisionBadge.setBackgroundResource(
            when (row.kind) {
                RevisionRowKind.OVERDUE -> R.drawable.bg_badge_red
                RevisionRowKind.DONE -> R.drawable.bg_badge_green
                else -> R.drawable.bg_badge_amber
            }
        )
        item.tvRevisionBadge.setTextColor(
            androidx.core.content.ContextCompat.getColor(
                requireContext(),
                when (row.kind) {
                    RevisionRowKind.OVERDUE -> R.color.status_missed
                    RevisionRowKind.DONE -> R.color.status_success
                    else -> R.color.status_partial
                }
            )
        )
        item.btnRevisionDone.setText(if (done) R.string.rev_btn_read else R.string.rev_btn_start)
        item.btnRevisionDone.setOnClickListener { showReadDialog(row) }
        item.root.setOnClickListener { showReadDialog(row) }
        return item.root
    }

    /** Tampilkan ayat yang akan/sedang diulang; murajaah baru ditandai selesai dari sini. */
    private fun showReadDialog(row: RevisionRowUi) {
        val ctx = requireContext()
        val view = DialogRevisionReadBinding.inflate(LayoutInflater.from(ctx))
        view.tvReadRange.text = ErrorStringMapper.formatRange(ctx, row.ranges)
        view.tvReadMeta.text = getString(R.string.revision_meta_pending, row.scheduledDate.toString(), row.stage)
        view.tvReadQuran.setText(R.string.rev_read_loading)
        val pending = row.kind != RevisionRowKind.DONE
        val builder = MaterialAlertDialogBuilder(ctx)
            .setView(view.root)
            .setNegativeButton(R.string.rev_read_close, null)
        if (pending) {
            builder.setPositiveButton(R.string.rev_read_finish) { _, _ ->
                SoundEffects.play(ctx, SoundEffects.Sfx.TAP)
                viewModel.complete(row.id)
            }
        }
        builder.show()
        viewLifecycleOwner.lifecycleScope.launch {
            val text = viewModel.textFor(row.startAyahId, row.endAyahId)
            view.tvReadQuran.text = text.ifEmpty { getString(R.string.rev_read_failed) }
        }
    }

    private fun toast(text: String) =
        Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
