package lat.palm.hifzmate.ui.tutorial

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentTutorialBinding

/**
 * Tutorial mode latihan: alur target, sesi, dan lapor dengan data contoh yang hanya ada di layar
 * ini. Tidak membaca atau menulis database, alarm, atau pengaturan apa pun.
 */
class TutorialFragment : Fragment() {
    private var _binding: FragmentTutorialBinding? = null
    private val binding get() = _binding!!

    private enum class Result { FULL, PARTIAL, NONE }

    private var step = 0
    private var result: Result? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTutorialBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        step = savedInstanceState?.getInt(STATE_STEP, 0) ?: 0
        result = savedInstanceState?.getString(STATE_RESULT)?.let { runCatching { Result.valueOf(it) }.getOrNull() }
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, step)
        outState.putString(STATE_RESULT, result?.name)
    }

    private fun render() {
        val b = binding
        b.tvTutStep.text = getString(R.string.tut_step_format, step + 1, TOTAL_STEPS)
        b.btnTutB.visibility = View.GONE
        b.btnTutC.visibility = View.GONE
        b.progressMock.visibility = View.GONE
        b.tvMockProgress.visibility = View.GONE

        when (step) {
            0 -> {
                b.tvTutTitle.setText(R.string.tut_1_title)
                b.tvTutBody.setText(R.string.tut_1_body)
                b.tvMockTitle.setText(R.string.tut_mock_goal_title)
                b.tvMockDetail.setText(R.string.tut_mock_goal_detail)
                b.btnTutA.setText(R.string.tut_1_btn)
                b.btnTutA.setOnClickListener { go(1) }
            }
            1 -> {
                b.tvTutTitle.setText(R.string.tut_2_title)
                b.tvTutBody.setText(R.string.tut_2_body)
                b.tvMockTitle.setText(R.string.tut_mock_session_title)
                b.tvMockDetail.setText(R.string.tut_mock_session_detail)
                b.btnTutA.setText(R.string.tut_2_btn)
                b.btnTutA.setOnClickListener { go(2) }
            }
            2 -> {
                b.tvTutTitle.setText(R.string.tut_3_title)
                b.tvTutBody.setText(R.string.tut_3_body)
                b.tvMockTitle.setText(R.string.tut_mock_report_title)
                b.tvMockDetail.setText(R.string.tut_mock_report_detail)
                b.btnTutA.setText(R.string.tut_3_full)
                b.btnTutA.setOnClickListener { report(Result.FULL) }
                b.btnTutB.visibility = View.VISIBLE
                b.btnTutB.setText(R.string.tut_3_partial)
                b.btnTutB.setOnClickListener { report(Result.PARTIAL) }
                b.btnTutC.visibility = View.VISIBLE
                b.btnTutC.setText(R.string.tut_3_none)
                b.btnTutC.setOnClickListener { report(Result.NONE) }
            }
            else -> {
                b.tvTutTitle.setText(R.string.tut_4_title)
                val mastered = when (result) {
                    Result.FULL -> 4
                    Result.PARTIAL -> 2
                    else -> 0
                }
                b.tvTutBody.setText(
                    when (result) {
                        Result.FULL -> R.string.tut_4_body_full
                        Result.PARTIAL -> R.string.tut_4_body_partial
                        else -> R.string.tut_4_body_none
                    }
                )
                b.tvMockTitle.setText(R.string.tut_mock_progress_title)
                b.tvMockDetail.text = getString(R.string.tut_mock_progress_detail, mastered, TOTAL_AYAH)
                b.progressMock.visibility = View.VISIBLE
                b.progressMock.progress = mastered * 100 / TOTAL_AYAH
                b.tvMockProgress.visibility = View.VISIBLE
                b.tvMockProgress.setText(R.string.tut_mock_progress_note)
                b.btnTutA.setText(R.string.tut_4_btn)
                b.btnTutA.setOnClickListener { finish() }
                b.btnTutB.visibility = View.VISIBLE
                b.btnTutB.setText(R.string.tut_4_retry)
                b.btnTutB.setOnClickListener { result = null; go(2) }
            }
        }
    }

    private fun go(n: Int) {
        step = n
        render()
    }

    private fun report(r: Result) {
        result = r
        go(3)
    }

    private fun finish() {
        requireContext().getSharedPreferences(HIFZ_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TUTORIAL_DONE, true).apply()
        findNavController().popBackStack()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val HIFZ_PREFS = "hifzmate_prefs"
        const val KEY_TUTORIAL_DONE = "tutorial_done"
        private const val TOTAL_STEPS = 4
        private const val TOTAL_AYAH = 11
        private const val STATE_STEP = "tut_step"
        private const val STATE_RESULT = "tut_result"
    }
}
