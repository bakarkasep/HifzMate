package lat.palm.hifzmate.ui.schedule

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
import lat.palm.hifzmate.HifzMateApp
import lat.palm.hifzmate.R
import lat.palm.hifzmate.databinding.FragmentScheduleBinding
import lat.palm.hifzmate.domain.logic.AstronomicalPrayerTimeCalculator
import lat.palm.hifzmate.domain.logic.PrayerMethods
import lat.palm.hifzmate.domain.logic.SolarMath
import lat.palm.hifzmate.domain.model.GeoLocation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.roundToLong
import kotlin.math.tan

class ScheduleFragment : Fragment() {
    private var _binding: FragmentScheduleBinding? = null
    private val binding get() = _binding!!

    private var customHour = 20
    private var customMinute = 30

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val prayerCalculator = AstronomicalPrayerTimeCalculator()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchAndSaveDeviceLocation()
        } else {
            Toast.makeText(
                requireContext(),
                "Izin lokasi ditolak. Menggunakan lokasi tersimpan.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScheduleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        updateCustomTimeLabel()
        loadSavedLocationAndTimes()

        binding.btnUseLocation.setOnClickListener {
            requestDeviceLocation()
        }
        binding.rowCustomTime.setOnClickListener {
            showCustomTimePicker()
        }
        binding.btnPickCustomTime.setOnClickListener {
            showCustomTimePicker()
        }

        binding.btnRestoreDefault.setOnClickListener {
            binding.switchSubuh.isChecked = true
            binding.switchDzuhur.isChecked = false
            binding.switchAshar.isChecked = false
            binding.switchMaghrib.isChecked = false
            binding.switchIsya.isChecked = true
            Toast.makeText(requireContext(), "Jadwal bawaan dipulihkan (Subuh & Isya)", Toast.LENGTH_SHORT).show()
        }

        binding.btnSimpanJadwal.setOnClickListener {
            val container = (requireActivity().application as HifzMateApp).container
            binding.btnSimpanJadwal.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                runCatching {
                    val goal = container.goalRepository.getActive()
                        ?: error("Belum ada target aktif. Buat target terlebih dahulu.")

                    val now = Instant.now()
                    val existing = container.reminderScheduleRepository.getAll(goal.id)
                    existing.forEach { old ->
                        container.reminderScheduleRepository.softDelete(old.id, now)
                    }

                    fun parseMinute(text: CharSequence?, fallback: Int): Int {
                        val parts = text?.toString()?.trim()?.split(":") ?: return fallback
                        if (parts.size != 2) return fallback
                        val h = parts[0].toIntOrNull() ?: return fallback
                        val m = parts[1].toIntOrNull() ?: return fallback
                        return (h * 60 + m).coerceIn(0, 1439)
                    }

                    val candidates = listOf(
                        Triple("Subuh", binding.switchSubuh.isChecked, parseMinute(binding.tvTimeSubuh.text, 4 * 60 + 35)),
                        Triple("Dzuhur", binding.switchDzuhur.isChecked, parseMinute(binding.tvTimeDzuhur.text, 11 * 60 + 55)),
                        Triple("Ashar", binding.switchAshar.isChecked, parseMinute(binding.tvTimeAshar.text, 15 * 60 + 15)),
                        Triple("Maghrib", binding.switchMaghrib.isChecked, parseMinute(binding.tvTimeMaghrib.text, 17 * 60 + 55)),
                        Triple("Isya", binding.switchIsya.isChecked, parseMinute(binding.tvTimeIsya.text, 19 * 60 + 5)),
                        Triple("Waktu Kustom", binding.switchCustom.isChecked, customHour * 60 + customMinute)
                    )

                    val savedSchedules = candidates.map { (label, enabled, minutes) ->
                        val kind = if (label == "Subuh" || label == "Isya") {
                            lat.palm.hifzmate.domain.model.ScheduleKind.PRAYER_BASED
                        } else {
                            lat.palm.hifzmate.domain.model.ScheduleKind.CUSTOM_TIME
                        }
                        val prayerKey = when (label) {
                            "Subuh" -> lat.palm.hifzmate.domain.model.PrayerKey.FAJR
                            "Isya" -> lat.palm.hifzmate.domain.model.PrayerKey.ISHA
                            else -> null
                        }
                        val endRule = when (label) {
                            "Subuh" -> lat.palm.hifzmate.domain.model.EndRule.UNTIL_DHUHR
                            "Isya" -> lat.palm.hifzmate.domain.model.EndRule.END_OF_DAY
                            else -> lat.palm.hifzmate.domain.model.EndRule.FIXED_MINUTES
                        }
                        val schedule = lat.palm.hifzmate.domain.model.ReminderSchedule(
                            id = 0,
                            goalId = goal.id,
                            label = label,
                            kind = kind,
                            prayerKey = prayerKey,
                            offsetMinutes = 0,
                            timeOfDayMinutes = minutes,
                            endRule = endRule,
                            endMinutes = if (endRule == lat.palm.hifzmate.domain.model.EndRule.FIXED_MINUTES) 120 else null,
                            isEnabled = enabled,
                            source = lat.palm.hifzmate.domain.model.ScheduleSource.USER,
                            deletedAt = null
                        )
                        val newId = container.reminderScheduleRepository.insert(schedule)
                        schedule.copy(id = newId)
                    }

                    container.reminderScheduleRepository.markConfigured(goal.id)
                    val activeNames = savedSchedules.filter { it.isEnabled }.joinToString(", ") { it.label }
                    val note = if (activeNames.isEmpty()) {
                        "Semua pengingat dimatikan"
                    } else {
                        "Jadwal diperbarui: $activeNames"
                    }

                    val count = lat.palm.hifzmate.ui.common.SessionGeneratorHelper.regenerateSessions(
                        container = container,
                        goal = goal,
                        schedules = savedSchedules,
                        eventType = lat.palm.hifzmate.domain.model.ProgressEventType.PLAN_RECALCULATED,
                        note = note
                    )
                    Pair(activeNames.isNotEmpty(), count)
                }.onSuccess { (anyActive, count) ->
                    if (_binding == null) return@onSuccess
                    binding.btnSimpanJadwal.isEnabled = true
                    val msg = if (!anyActive) {
                        "Semua pengingat mati. Tidak akan diaktifkan otomatis."
                    } else {
                        "Jadwal tersimpan & $count sesi rencana dibuat"
                    }
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                    findNavController().navigate(R.id.action_schedule_to_plan)
                }.onFailure { e ->
                    if (_binding == null) return@onFailure
                    binding.btnSimpanJadwal.isEnabled = true
                    Toast.makeText(requireContext(), e.message ?: "Gagal menyimpan jadwal", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun loadSavedLocationAndTimes() {
        val container = (requireActivity().application as HifzMateApp).container
        viewLifecycleOwner.lifecycleScope.launch {
            val saved = runCatching { container.userSettingsRepository.get().location }.getOrNull()
            if (saved != null) {
                renderPrayerTimes(saved)
            } else {
                binding.tvPrayerLocationStatus.text = "Lokasi belum diatur. Ketuk 'Gunakan Lokasi Saya'."
            }
        }
    }

    private fun requestDeviceLocation() {
        val ctx = requireContext()
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            fetchAndSaveDeviceLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchAndSaveDeviceLocation() {
        val ctx = requireContext()
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = runCatching {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull()

        if (loc == null) {
            Toast.makeText(ctx, "Tidak dapat mendapatkan lokasi saat ini.", Toast.LENGTH_SHORT).show()
            return
        }

        val geo = GeoLocation(
            latitude = loc.latitude,
            longitude = loc.longitude,
            zoneId = ZoneId.systemDefault(),
            cityName = "Lokasi Saya"
        )
        val container = (requireActivity().application as HifzMateApp).container
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { container.userSettingsRepository.saveLocation(geo) }
            renderPrayerTimes(geo)
            Toast.makeText(ctx, "Lokasi diperbarui & waktu salat dihitung ulang", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderPrayerTimes(location: GeoLocation) {
        val date = LocalDate.now(location.zoneId)
        val method = PrayerMethods.KEMENAG
        val times = prayerCalculator.calculate(date, location, method)

        val jd = SolarMath.julianDayNoon(date)
        val (decl, eqt) = SolarMath.solar(jd)
        val dhuhrUtc = 12.0 - location.longitude / 15.0 - eqt
        val correction = method.ihtiyathMinutes / 60.0

        val asrAltDeg = Math.toDegrees(atan(1.0 / (1.0 + tan(Math.toRadians(abs(location.latitude - decl))))))
        val asrOffset = SolarMath.hourAngle(-asrAltDeg, location.latitude, decl)
        val maghribOffset = SolarMath.hourAngle(0.833, location.latitude, decl)

        val asrInstant = toInstant(date, dhuhrUtc + asrOffset + correction)
        val maghribInstant = toInstant(date, dhuhrUtc + maghribOffset + correction)

        val zone = location.zoneId
        val subuh = timeFormatter.format(times.fajr.atZone(zone))
        val dzuhur = timeFormatter.format(times.dhuhr.atZone(zone))
        val ashar = if (asrOffset.isFinite()) timeFormatter.format(asrInstant.atZone(zone)) else "--:--"
        val maghrib = if (maghribOffset.isFinite()) timeFormatter.format(maghribInstant.atZone(zone)) else "--:--"
        val isya = timeFormatter.format(times.isha.atZone(zone))

        binding.tvTimeSubuh.text = subuh
        binding.tvTimeDzuhur.text = dzuhur
        binding.tvTimeAshar.text = ashar
        binding.tvTimeMaghrib.text = maghrib
        binding.tvTimeIsya.text = isya

        val latStr = String.format(Locale.getDefault(), "%.4f", location.latitude)
        val lonStr = String.format(Locale.getDefault(), "%.4f", location.longitude)
        val city = location.cityName ?: "Lokasi Tersimpan"
        binding.tvPrayerLocationStatus.text = "$city ($latStr, $lonStr) • ${zone.id}"
    }

    private fun toInstant(date: LocalDate, utcHours: Double): Instant {
        val seconds = (utcHours * 3600).roundToLong()
        return date.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds(seconds)
    }

    private fun showCustomTimePicker() {
        TimePickerDialog(
            requireContext(),
            { _, hourOfDay, minute ->
                customHour = hourOfDay
                customMinute = minute
                updateCustomTimeLabel()
                binding.switchCustom.isChecked = true
            },
            customHour,
            customMinute,
            true
        ).show()
    }

    private fun updateCustomTimeLabel() {
        binding.tvCustomTime.text = String.format(Locale.getDefault(), "%02d:%02d", customHour, customMinute)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
