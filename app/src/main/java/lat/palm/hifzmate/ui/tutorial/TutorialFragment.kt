package lat.palm.hifzmate.ui.tutorial

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import android.widget.Chronometer
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentTutorialBinding
import lat.palm.hifzmate.ui.common.HistoryReportItem
import lat.palm.hifzmate.ui.history.HistoryAdapter
import lat.palm.hifzmate.ui.home.HomeFragment

/**
 * Tutorial berupa tur panjang di atas layar-layar ASLI aplikasi. Setiap langkah memuat layout
 * sungguhan yang diisi data contoh statis, tidak bisa disentuh, lalu menyorot bagian penting dengan
 * bingkai emas dan menjelaskannya satu per satu. Tidak membaca atau menulis database, alarm, atau
 * pengaturan apa pun selain penanda "tutorial selesai".
 */
class TutorialFragment : Fragment() {
    private var _binding: FragmentTutorialBinding? = null
    private val binding get() = _binding!!

    /** Butir penjelasan: teks "Judul::Isi" dan pencari view yang disorot pada layar contoh. */
    private class Hl(val text: Int, val find: (View) -> List<View>)

    private class Step(
        val title: Int,
        val intro: Int,
        val layout: Int,
        val points: List<Hl>,
        val populate: (View) -> Unit = {}
    )

    private var step = 0
    private var leaving = false

    /** View hasil pencarian per butir untuk langkah yang sedang tampil (diisi setelah layout). */
    private var resolved: List<List<View>> = emptyList()
    private var stageRoot: View? = null

    private val steps: List<Step> by lazy { buildSteps() }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTutorialBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        step = (savedInstanceState?.getInt(STATE_STEP, 0) ?: 0).coerceIn(0, steps.size - 1)

        binding.btnTutBack.setOnClickListener { if (step > 0) go(step - 1) }
        binding.btnTutNext.setOnClickListener { if (step < steps.size - 1) go(step + 1) else leave() }
        binding.btnTutSkip.setOnClickListener { leave() }
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = leave()
            }
        )
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, step)
    }

    // ---------------------------------------------------------------- render

    private fun go(n: Int) {
        step = n.coerceIn(0, steps.size - 1)
        render()
    }

    private fun render() {
        val b = binding
        val s = steps[step]
        val last = step == steps.size - 1

        b.tvTutStep.text = getString(R.string.tut_step_format, step + 1, steps.size)
        b.tvTutTitle.setText(s.title)
        b.tvTutBody.setText(s.intro)
        b.btnTutBack.visibility = if (step == 0) View.INVISIBLE else View.VISIBLE
        b.btnTutNext.setText(if (last) R.string.tour_finish else R.string.tour_next)
        b.btnTutSkip.visibility = if (last) View.INVISIBLE else View.VISIBLE
        b.tvTutHint.visibility = if (s.points.any { it.find !== NO_TARGET }) View.VISIBLE else View.GONE
        b.tourPanelScroll.scrollTo(0, 0)

        // Layar contoh.
        resolved = emptyList()
        b.tourStage.removeAllViews()
        val mock = layoutInflater.inflate(s.layout, b.tourStage, false)
        b.tourStage.addView(mock)
        stageRoot = mock
        // Gagal mengisi data contoh tidak boleh menjatuhkan aplikasi; layar tetap tampil apa adanya.
        runCatching { s.populate(mock) }
        freeze(mock)

        // Butir penjelasan.
        b.tutPoints.removeAllViews()
        s.points.forEachIndexed { i, p -> b.tutPoints.addView(pointView(p, i)) }

        mock.doOnLayout {
            if (_binding == null) return@doOnLayout
            freeze(mock) // item RecyclerView baru ada setelah layout
            resolved = s.points.map { p -> runCatching { p.find(mock) }.getOrDefault(emptyList()) }
            resolved.forEach { views -> views.forEach { addHighlight(it) } }
            resolved.firstOrNull { it.isNotEmpty() }?.let { scrollToView(mock, it.first()) }
        }
    }

    private fun pointView(p: Hl, index: Int): TextView {
        val ctx = requireContext()
        val density = ctx.resources.displayMetrics.density
        val raw = getString(p.text)
        val title = raw.substringBefore(DELIM)
        val body = raw.substringAfter(DELIM, "")
        val sb = SpannableStringBuilder()
        sb.append("• ", ForegroundColorSpan(ContextCompat.getColor(ctx, R.color.gold_accent)), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val start = sb.length
        sb.append(title)
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(
            ForegroundColorSpan(ContextCompat.getColor(ctx, R.color.text_primary)),
            start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        if (body.isNotEmpty()) sb.append("\n").append(body)

        val tv = TextView(ctx)
        tv.text = sb
        tv.textSize = 14f
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
        tv.setLineSpacing(0f, 1.1f)
        val pad = (8 * density).toInt()
        tv.setPadding(pad, pad, pad, pad)
        tv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (4 * density).toInt() }
        if (p.find !== NO_TARGET) {
            val out = TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
            tv.setBackgroundResource(out.resourceId)
            tv.setOnClickListener {
                val root = stageRoot ?: return@setOnClickListener
                resolved.getOrNull(index)?.firstOrNull()?.let { scrollToView(root, it) }
            }
        }
        return tv
    }

    private fun addHighlight(v: View) {
        if (v.visibility != View.VISIBLE || v.width == 0 || v.height == 0) return
        val d = ContextCompat.getDrawable(requireContext(), R.drawable.bg_tour_highlight)?.mutate() ?: return
        d.setBounds(0, 0, v.width, v.height)
        v.overlay.add(d)
    }

    /** Menggulir ScrollView terdekat di dalam layar contoh agar [target] terlihat. */
    private fun scrollToView(root: View, target: View) {
        var p = target.parent
        var sv: ViewGroup? = null
        while (p is View) {
            if (p is ScrollView || p is NestedScrollView) {
                sv = p
                break
            }
            if (p === root) break
            p = p.parent
        }
        val scroller = sv ?: return
        val content = scroller.getChildAt(0) ?: return
        var y = 0
        var v: View = target
        while (v !== content) {
            y += v.top
            v = (v.parent as? View) ?: return
        }
        val margin = (16 * resources.displayMetrics.density).toInt()
        val to = (y - margin).coerceAtLeast(0)
        if (scroller is ScrollView) scroller.smoothScrollTo(0, to) else (scroller as NestedScrollView).smoothScrollTo(0, to)
    }

    /** Membuat layar contoh tidak bisa disentuh (kecuali digulir). */
    private fun freeze(v: View) {
        v.setOnClickListener(null)
        v.setOnLongClickListener(null)
        v.isClickable = false
        v.isLongClickable = false
        v.isFocusable = false
        v.isFocusableInTouchMode = false
        if (v is ViewGroup) {
            v.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            for (i in 0 until v.childCount) freeze(v.getChildAt(i))
        }
    }

    // ---------------------------------------------------------------- keluar

    /**
     * Keluar dari tutorial. Dari onboarding: tandai onboarding selesai lalu langsung ke Beranda
     * (tidak kembali ke layar sambutan/tutorial awal). Dari Profil (ulangi): cukup kembali.
     */
    private fun leave() {
        if (leaving) return
        leaving = true
        val prefs = requireContext().getSharedPreferences(HIFZ_PREFS, Context.MODE_PRIVATE)
        val fromOnboarding = !prefs.getBoolean(HomeFragment.KEY_DONE, false)
        prefs.edit().apply {
            putBoolean(KEY_TUTORIAL_DONE, true)
            if (fromOnboarding) putBoolean(HomeFragment.KEY_DONE, true)
        }.apply()
        val nav = findNavController()
        if (fromOnboarding) {
            nav.navigate(
                R.id.dashboardFragment,
                null,
                NavOptions.Builder().setPopUpTo(R.id.homeFragment, true).build()
            )
        } else {
            nav.popBackStack()
        }
    }

    // ---------------------------------------------------------------- pencari view

    private fun ids(vararg ids: Int): (View) -> List<View> = { root ->
        ids.toList().mapNotNull { root.findViewById<View>(it) }
    }

    /** View ber-[id] lalu naik [up] tingkat ke induknya. */
    private fun idUp(id: Int, up: Int): (View) -> List<View> = { root ->
        listOfNotNull(
            root.findViewById<View>(id)?.let { v ->
                var x = v
                repeat(up) { (x.parent as? View)?.let { x = it } }
                x
            }
        )
    }

    /** Kartu (MaterialCardView) terdekat yang membungkus view ber-[id]; bila tak ada, view itu sendiri. */
    private fun card(id: Int): (View) -> List<View> = { root ->
        listOfNotNull(
            root.findViewById<View>(id)?.let { v ->
                var p: View? = v
                while (p != null && p !== root && p !is MaterialCardView) p = p.parent as? View
                if (p is MaterialCardView) p else v
            }
        )
    }

    // ---------------------------------------------------------------- langkah

    private fun buildSteps(): List<Step> = listOf(
        Step(
            R.string.tour_1_title, R.string.tour_1_intro, R.layout.fragment_dashboard,
            listOf(
                Hl(R.string.tour_1_b1, ids(R.id.cardHero)),
                Hl(R.string.tour_1_b2, ids(R.id.progressGoal, R.id.tvGoalPercent)),
                Hl(R.string.tour_1_b3, ids(R.id.btnGoalOpenSession)),
                Hl(R.string.tour_1_b4, ids(R.id.btnGoalManage)),
                Hl(R.string.tour_1_b5, ids(R.id.cardRevisionEntry)),
                Hl(R.string.tour_1_b6, ids(R.id.btnAddGoal))
            ),
            ::populateDashboard
        ),
        Step(
            R.string.tour_2_title, R.string.tour_2_intro, R.layout.tour_nav_demo,
            listOf(
                Hl(R.string.tour_2_b1, ids(R.id.tourNavDashboard)),
                Hl(R.string.tour_2_b2, ids(R.id.tourNavTarget)),
                Hl(R.string.tour_2_b3, ids(R.id.tourNavHistory)),
                Hl(R.string.tour_2_b4, ids(R.id.tourNavStats)),
                Hl(R.string.tour_2_b5, ids(R.id.tourProfileIcon))
            )
        ),
        Step(
            R.string.tour_3_title, R.string.tour_3_intro, R.layout.fragment_target,
            listOf(
                Hl(R.string.tour_3_b0, ids(R.id.toggleMode)),
                Hl(R.string.tour_3_b1, card(R.id.etStartSurah)),
                Hl(R.string.tour_3_b2, ids(R.id.btnToSurahEnd)),
                Hl(R.string.tour_3_b3, card(R.id.btnPickDate)),
                Hl(R.string.tour_3_b4, ids(R.id.cardTime)),
                Hl(R.string.tour_3_b5, card(R.id.tvPreviewMain)),
                Hl(R.string.tour_3_b6, ids(R.id.btnSimpanTarget))
            ),
            ::populateTarget
        ),
        Step(
            R.string.tour_4_title, R.string.tour_4_intro, R.layout.fragment_goal_detail,
            listOf(
                Hl(R.string.tour_4_b1, idUp(R.id.progressDetail, 1)),
                Hl(R.string.tour_4_b2, ids(R.id.scheduleContainer)),
                Hl(R.string.tour_4_b3, ids(R.id.btnAddSchedule)),
                Hl(R.string.tour_4_b4, ids(R.id.sessionContainer)),
                Hl(R.string.tour_4_b5, ids(R.id.btnRecalculate)),
                Hl(R.string.tour_4_b6, ids(R.id.btnDeleteGoal))
            ),
            ::populateGoalDetail
        ),
        Step(
            R.string.tour_5_title, R.string.tour_5_intro, R.layout.fragment_session,
            listOf(
                Hl(R.string.tour_5_b1, ids(R.id.chronoSession)),
                Hl(R.string.tour_5_b2, ids(R.id.btnTimerToggle)),
                Hl(R.string.tour_5_b3, ids(R.id.btnFontSmaller, R.id.btnFontLarger)),
                Hl(R.string.tour_5_b4, ids(R.id.tvQuranText)),
                Hl(R.string.tour_5_b5, ids(R.id.btnLapor))
            ),
            ::populateSession
        ),
        Step(
            R.string.tour_6_title, R.string.tour_6_intro, R.layout.fragment_report,
            listOf(
                Hl(R.string.tour_6_b1, ids(R.id.cardStatusSuccess)),
                Hl(R.string.tour_6_b2, ids(R.id.cardStatusPartial)),
                Hl(R.string.tour_6_b3, ids(R.id.btnFromMinus, R.id.btnFromPlus, R.id.btnToMinus, R.id.btnToPlus)),
                Hl(R.string.tour_6_b4, ids(R.id.cardStatusMissed)),
                Hl(R.string.tour_6_b5, ids(R.id.btnSubmitReport))
            ),
            ::populateReport
        ),
        Step(
            R.string.tour_7_title, R.string.tour_7_intro, R.layout.fragment_celebration,
            listOf(
                Hl(R.string.tour_7_b1, ids(R.id.tvCelebrateChip)),
                Hl(R.string.tour_7_b2, ids(R.id.tvCelebrateAyah)),
                Hl(R.string.tour_7_b3, ids(R.id.btnCelebrateContinue))
            ),
            ::populateCelebration
        ),
        Step(
            R.string.tour_8_title, R.string.tour_8_intro, R.layout.fragment_history,
            listOf(
                Hl(R.string.tour_8_b1) { r -> historyItem(r)?.let { listOf(it) } ?: emptyList() },
                Hl(R.string.tour_8_b2) { r -> historyItem(r)?.findViewById<View>(R.id.tvHistoryStatus)?.let { listOf(it) } ?: emptyList() },
                Hl(R.string.tour_8_b3) { r -> historyItem(r)?.findViewById<View>(R.id.btnKoreksi)?.let { listOf(it) } ?: emptyList() }
            ),
            ::populateHistory
        ),
        Step(
            R.string.tour_9_title, R.string.tour_9_intro, R.layout.fragment_stats,
            listOf(
                Hl(R.string.tour_9_b1, idUp(R.id.tvMasteredCount, 1)),
                Hl(R.string.tour_9_b2, idUp(R.id.tvStreakDays, 1)),
                Hl(R.string.tour_9_b3, idUp(R.id.tvCompletion, 1)),
                Hl(R.string.tour_9_b4, ids(R.id.btnCatatMurajaah)),
                Hl(R.string.tour_9_b5, idUp(R.id.weekChartContainer, 1)),
                Hl(R.string.tour_9_b6, idUp(R.id.goalStatsContainer, 1))
            ),
            ::populateStats
        ),
        Step(
            R.string.tour_10_title, R.string.tour_10_intro, R.layout.fragment_revision,
            listOf(
                Hl(R.string.tour_10_b1, card(R.id.etRevStartSurah)),
                Hl(R.string.tour_10_b2, ids(R.id.chipGroupIntervals)),
                Hl(R.string.tour_10_b3, ids(R.id.btnCreateRevision)),
                Hl(R.string.tour_10_b4, ids(R.id.llPending))
            ),
            ::populateRevision
        ),
        Step(
            R.string.tour_11_title, R.string.tour_11_intro, R.layout.fragment_profile,
            listOf(
                Hl(R.string.tour_11_b1, idUp(R.id.etDisplayName, 2)),
                Hl(R.string.tour_11_b2, idUp(R.id.etCityName, 2)),
                Hl(R.string.tour_11_b3, ids(R.id.toggleTheme)),
                Hl(R.string.tour_11_b3s, ids(R.id.switchSfx)),
                Hl(R.string.tour_11_b4, ids(R.id.btnReplayTutorial)),
                Hl(R.string.tour_11_b5, card(R.id.tvPrayerPreview))
            ),
            ::populateProfile
        ),
        Step(
            R.string.tour_12_title, R.string.tour_12_intro, R.layout.tour_done_demo,
            listOf(
                Hl(R.string.tour_12_b1, NO_TARGET),
                Hl(R.string.tour_12_b2, NO_TARGET)
            )
        )
    )

    // ---------------------------------------------------------------- data contoh

    private fun text(root: View, id: Int, value: CharSequence) {
        val v = root.findViewById<TextView>(id) ?: return
        if (v is AutoCompleteTextView) v.setText(value, false) else v.text = value
    }

    private fun show(root: View, id: Int, visible: Boolean) {
        root.findViewById<View>(id)?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun populateDashboard(root: View) {
        text(root, R.id.tvDashboardDate, getString(R.string.tour_sample_date))
        text(root, R.id.tvDashboardHeader, getString(R.string.st_greeting_named, getString(R.string.tour_sample_name)))
        show(root, R.id.cardHero, true)
        text(root, R.id.tvHeroTitle, getString(R.string.st_hero_title, 1, 2))
        text(root, R.id.tvHeroSub, getString(R.string.tour_sample_slot))
        show(root, R.id.rowSectionGoals, true)
        text(root, R.id.tvGoalCountInfo, getString(R.string.st_goal_count, 1, 5))
        show(root, R.id.tvDashboardEmpty, false)
        show(root, R.id.cardLocationWarning, false)
        show(root, R.id.cardPermissionWarning, false)
        text(root, R.id.tvRevisionEntrySub, getString(R.string.st_revision_sub, 2))

        val container = root.findViewById<ViewGroup>(R.id.goalCardContainer) ?: return
        container.removeAllViews()
        val item = layoutInflater.inflate(R.layout.item_dashboard_goal, container, false)
        text(item, R.id.tvGoalTitle, getString(R.string.tour_sample_title))
        text(item, R.id.tvGoalProgress, getString(R.string.dashboard_progress_format, 4, 11, 7))
        item.findViewById<ProgressBar>(R.id.progressGoal)?.progress = 36
        text(item, R.id.tvGoalPercent, getString(R.string.st_percent_format, 36))
        show(item, R.id.tvGoalWarning, false)
        text(item, R.id.tvGoalRange, getString(R.string.tour_sample_range))
        text(item, R.id.tvGoalSlot, getString(R.string.dashboard_slot_format, getString(R.string.tour_sample_slot), 4))
        container.addView(item)
    }

    private fun populateTarget(root: View) {
        root.findViewById<com.google.android.material.button.MaterialButtonToggleGroup>(R.id.toggleMode)?.check(R.id.btnModeSurah)
        text(root, R.id.etStartSurah, "Ad-Duha")
        text(root, R.id.etStartAyah, "1")
        text(root, R.id.etEndAyah, "11")
        text(root, R.id.btnPickDate, getString(R.string.tour_3_date))
        text(root, R.id.tvDaysLeft, getString(R.string.tour_3_days))
        root.findViewById<com.google.android.material.chip.Chip>(R.id.chipSubuh)?.isChecked = true
        text(root, R.id.tvPreviewMain, getString(R.string.tour_3_prev_main))
        text(root, R.id.tvPreviewDetail, getString(R.string.tour_3_prev_detail))
        show(root, R.id.tvPreviewWarning, false)
        show(root, R.id.btnSetLocation, false)
    }

    private fun populateGoalDetail(root: View) {
        text(root, R.id.tvDetailTitle, getString(R.string.tour_sample_title))
        text(root, R.id.tvDetailDeadline, getString(R.string.tour_4_deadline))
        text(root, R.id.tvDetailProgress, getString(R.string.tour_4_progress))
        root.findViewById<ProgressBar>(R.id.progressDetail)?.progress = 36
        text(root, R.id.tvDetailPercent, getString(R.string.st_percent_format, 36))
        show(root, R.id.tvDetailLocationNote, false)
        show(root, R.id.tvNoSchedules, false)
        show(root, R.id.tvNoSessions, false)

        val sched = root.findViewById<ViewGroup>(R.id.scheduleContainer)
        sched?.removeAllViews()
        listOf(R.string.tour_4_sched1 to true, R.string.tour_4_sched2 to false).forEach { (label, on) ->
            val row = layoutInflater.inflate(R.layout.item_schedule_row, sched, false)
            text(row, R.id.tvScheduleLabel, getString(label))
            row.findViewById<android.widget.CompoundButton>(R.id.switchSchedule)?.isChecked = on
            sched?.addView(row)
        }

        val sess = root.findViewById<ViewGroup>(R.id.sessionContainer)
        sess?.removeAllViews()
        val density = resources.displayMetrics.density
        listOf(R.string.tour_4_sess1, R.string.tour_4_sess2, R.string.tour_4_sess3).forEach { res ->
            sess?.addView(TextView(requireContext()).apply {
                setText(res)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                textSize = 14f
                val pad = (10 * density).toInt()
                setPadding(0, pad, 0, pad)
            })
        }
    }

    private fun populateSession(root: View) {
        text(root, R.id.tvSessionHeader, getString(R.string.session_header_format, getString(R.string.tour_sample_slot)))
        text(root, R.id.tvSessionMateri, getString(R.string.tour_sample_range))
        text(root, R.id.tvSessionAyahCount, getString(R.string.tour_5_ayah))
        text(root, R.id.tvSessionDeadline, getString(R.string.tour_5_date))
        show(root, R.id.tvSessionHint, false)
        text(root, R.id.btnTimerToggle, getString(R.string.st_session_timer_pause))
        text(root, R.id.tvQuranText, getString(R.string.tour_sample_arabic))
        // Penghitung waktu hanya ditampilkan (tidak berjalan) agar layar contoh statis.
        root.findViewById<Chronometer>(R.id.chronoSession)?.base = SystemClock.elapsedRealtime() - 125_000L
    }

    private fun populateReport(root: View) {
        text(root, R.id.tvReportTargetRange, getString(R.string.tour_sample_range))
        root.findViewById<android.widget.CompoundButton>(R.id.rbStatusPartial)?.isChecked = true
        root.findViewById<MaterialCardView>(R.id.cardStatusPartial)?.let { c ->
            c.strokeColor = ContextCompat.getColor(c.context, R.color.green_text)
            c.strokeWidth = (2 * c.resources.displayMetrics.density).toInt()
            c.setCardBackgroundColor(ContextCompat.getColor(c.context, R.color.surface_variant))
        }
        show(root, R.id.cardPartialInput, true)
        text(root, R.id.etPartialFromAyah, "5")
        text(root, R.id.etPartialToAyah, "6")
    }

    private fun populateCelebration(root: View) {
        text(root, R.id.tvCelebrateChip, getString(R.string.st_celebrate_chip_session))
        text(root, R.id.tvCelebrateTitle, getString(R.string.st_celebrate_title_named, getString(R.string.tour_sample_name)))
        text(root, R.id.tvCelebrateMessage, getString(R.string.st_celebrate_msg))
        text(root, R.id.tvCelebrateAyah, getString(R.string.st_session_ayah_count, 4))
    }

    private fun populateHistory(root: View) {
        show(root, R.id.tvHistoryEmpty, false)
        val rv = root.findViewById<RecyclerView>(R.id.rvHistoryList) ?: return
        rv.visibility = View.VISIBLE
        rv.layoutManager = LinearLayoutManager(requireContext())
        val adapter = HistoryAdapter { }
        adapter.submitList(
            listOf(
                HistoryReportItem(1, getString(R.string.tour_sample_range), getString(R.string.tour_8_d1), "SELESAI", getString(R.string.tour_8_n1), sessionId = 1L, canCorrect = true),
                HistoryReportItem(2, getString(R.string.tour_8_r2), getString(R.string.tour_8_d2), "SEBAGIAN", getString(R.string.tour_8_n2), sessionId = 2L, canCorrect = true),
                HistoryReportItem(3, getString(R.string.tour_8_r3), getString(R.string.tour_8_d3), "TERLEWAT", getString(R.string.tour_8_n3))
            )
        )
        rv.adapter = adapter
    }

    /** Kartu riwayat pertama; ada setelah RecyclerView selesai layout. */
    private fun historyItem(root: View): View? = root.findViewById<RecyclerView>(R.id.rvHistoryList)?.getChildAt(0)

    private fun populateStats(root: View) {
        text(root, R.id.tvMasteredCount, "4")
        text(root, R.id.tvMasteredSub, getString(R.string.st_stats_mastered_sub, 1))
        text(root, R.id.tvRemainingCount, "7")
        text(root, R.id.tvRemainingSub, getString(R.string.st_stats_remaining_sub))
        text(root, R.id.tvStreakDays, getString(R.string.st_stats_days_format, 5))
        text(root, R.id.tvStreakSub, getString(R.string.st_stats_best_format, 9))
        text(root, R.id.tvCompletion, getString(R.string.st_percent_format, 83))
        text(root, R.id.tvCompletionSub, getString(R.string.st_stats_completion_sub))
        text(root, R.id.tvMurajaahSummary, getString(R.string.stats_murajaah_summary, 0, 2, 3, 6))

        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val week = intArrayOf(3, 4, 0, 4, 2, 0, 0)
        text(root, R.id.tvWeekTotal, getString(R.string.st_stats_week_total, week.sum()))
        val labels = resources.getStringArray(R.array.st_week_days)
        val chart = root.findViewById<LinearLayout>(R.id.weekChartContainer)
        chart?.removeAllViews()
        val maxBarPx = (96 * density).toInt()
        val minBarPx = (4 * density).toInt()
        for (i in 0 until 7) {
            val value = week[i]
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
            col.addView(TextView(ctx).apply {
                text = if (value > 0) value.toString() else ""
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                gravity = Gravity.CENTER
            })
            col.addView(View(ctx).apply {
                val h = if (value == 0) minBarPx else (maxBarPx * value / 4).coerceAtLeast(minBarPx)
                layoutParams = LinearLayout.LayoutParams((24 * density).toInt(), h).apply {
                    topMargin = (4 * density).toInt()
                    bottomMargin = (4 * density).toInt()
                }
                setBackgroundResource(R.drawable.bg_bar)
                alpha = if (value > 0) 0.9f else 0.35f
            })
            col.addView(TextView(ctx).apply {
                text = labels.getOrElse(i) { "" }
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                gravity = Gravity.CENTER
            })
            chart?.addView(col)
        }

        show(root, R.id.tvGoalStatsEmpty, false)
        val goals = root.findViewById<LinearLayout>(R.id.goalStatsContainer)
        goals?.removeAllViews()
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(TextView(ctx).apply {
            text = getString(R.string.tour_9_goal_title)
            textSize = 14f
            setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(TextView(ctx).apply {
            text = getString(R.string.st_stats_goal_progress, 4, 11, 36)
            textSize = 12f
            setTextColor(ContextCompat.getColor(ctx, R.color.green_text))
        })
        goals?.addView(head)
        goals?.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 36
            progressTintList = ContextCompat.getColorStateList(ctx, R.color.green_button)
            progressBackgroundTintList = ContextCompat.getColorStateList(ctx, R.color.surface_variant)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (8 * density).toInt()
            ).apply { topMargin = (6 * density).toInt() }
        })
    }

    private fun populateRevision(root: View) {
        text(root, R.id.etRevStartSurah, "Al-Fatihah")
        text(root, R.id.etRevStartAyah, "1")
        text(root, R.id.etRevEndSurah, "Al-Fatihah")
        text(root, R.id.etRevEndAyah, "7")
        root.findViewById<com.google.android.material.chip.Chip>(R.id.chipD3)?.isChecked = true
        show(root, R.id.tvPendingEmpty, false)

        val pending = root.findViewById<ViewGroup>(R.id.llPending)
        pending?.removeAllViews()
        val ctx = requireContext()
        listOf(
            Triple(R.string.tour_10_range1, R.string.tour_10_meta1, true),
            Triple(R.string.tour_10_range2, R.string.tour_10_meta2, false)
        ).forEach { (range, meta, today) ->
            val item = layoutInflater.inflate(R.layout.item_revision, pending, false)
            text(item, R.id.tvRevisionRange, getString(range))
            text(item, R.id.tvRevisionMeta, getString(meta))
            val badge = item.findViewById<TextView>(R.id.tvRevisionBadge)
            badge?.setText(if (today) R.string.revision_badge_today else R.string.revision_badge_upcoming)
            badge?.setBackgroundResource(R.drawable.bg_badge_amber)
            badge?.setTextColor(ContextCompat.getColor(ctx, R.color.status_partial))
            pending?.addView(item)
        }
    }

    private fun populateProfile(root: View) {
        text(root, R.id.etDisplayName, getString(R.string.tour_sample_name))
        text(root, R.id.etCityName, getString(R.string.tour_11_city))
        text(root, R.id.etLatitude, "-6.9175")
        text(root, R.id.etLongitude, "107.6191")
        text(root, R.id.etPrayerMethod, getString(R.string.tour_11_method))
        root.findViewById<MaterialButtonToggleGroup>(R.id.toggleTheme)?.check(R.id.btnThemeSystem)
        root.findViewById<android.widget.CompoundButton>(R.id.switchSfx)?.isChecked = true
        text(root, R.id.tvPrayerPreview, getString(R.string.tour_11_preview))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        stageRoot = null
        resolved = emptyList()
        _binding = null
    }

    companion object {
        const val HIFZ_PREFS = "hifzmate_prefs"
        const val KEY_TUTORIAL_DONE = "tutorial_done"
        private const val DELIM = "::"
        private const val STATE_STEP = "tut_step"
        private val NO_TARGET: (View) -> List<View> = { emptyList() }
    }
}
