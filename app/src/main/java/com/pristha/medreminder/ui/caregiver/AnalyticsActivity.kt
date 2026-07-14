package com.pristha.medreminder.ui.caregiver

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.GridLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.pristha.medreminder.R
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.data.entity.DoseEvent
import com.pristha.medreminder.data.entity.DoseStatus
import com.pristha.medreminder.data.entity.Medicine
import com.pristha.medreminder.databinding.ActivityAnalyticsBinding
import com.pristha.medreminder.databinding.ItemHistoryBinding
import com.pristha.medreminder.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Caregiver analytics (plan §6.6). Everything is computed in Kotlin from the
 * DoseEvent table — no SQL aggregation, no external analytics service.
 */
class AnalyticsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAnalyticsBinding
    private val month: Calendar = Calendar.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAnalyticsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.monthPrev.setOnClickListener {
            month.add(Calendar.MONTH, -1)
            load()
        }
        binding.monthNext.setOnClickListener {
            month.add(Calendar.MONTH, 1)
            load()
        }
        load()
    }

    private fun load() {
        binding.monthLabel.text = TimeUtils.formatMonth(month)
        lifecycleScope.launch {
            val db = AppDatabase.get(this@AnalyticsActivity)
            val medicines = withContext(Dispatchers.IO) { db.medicineDao().activeOnce() }

            val monthStart = monthStartMillis()
            val monthEnd = monthEndMillis()
            val monthEvents = withContext(Dispatchers.IO) {
                db.doseEventDao().between(monthStart, monthEnd)
            }
            val todayEvents = withContext(Dispatchers.IO) {
                db.doseEventDao().between(TimeUtils.startOfDay(), TimeUtils.endOfDay())
            }

            renderTodaySummary(medicines, todayEvents)
            renderHeatmap(monthEvents)
            renderDelays(medicines, monthEvents)
            renderHistory(medicines, monthEvents)
        }
    }

    // ------------------------------------------------------- today's summary

    private fun renderTodaySummary(medicines: List<Medicine>, todayEvents: List<DoseEvent>) {
        binding.todaySummaryContainer.removeAllViews()
        if (medicines.isEmpty()) {
            binding.todaySummaryContainer.addView(mutedRow(getString(R.string.no_data_yet)))
            return
        }
        for (medicine in medicines) {
            val events = todayEvents.filter { it.medicineId == medicine.id }
            val total = medicine.timeList().size
            val taken = events.count { it.status == DoseStatus.TAKEN }
            val missed = events.count { it.status == DoseStatus.MISSED }

            // Plan §6.6: Complete / Near complete (day not over) / Incomplete.
            val statusRes: Int
            val colorRes: Int
            when {
                total > 0 && taken >= total -> {
                    statusRes = R.string.complete; colorRes = R.color.green_taken
                }
                missed > 0 -> {
                    statusRes = R.string.incomplete; colorRes = R.color.red_missed
                }
                else -> {
                    statusRes = R.string.near_complete; colorRes = R.color.amber_pending
                }
            }
            val row = TextView(this).apply {
                text = getString(
                    R.string.today_summary_row,
                    medicine.name, taken, total, getString(statusRes)
                )
                textSize = 16f
                setTextColor(ContextCompat.getColor(this@AnalyticsActivity, colorRes))
                setPadding(0, dp(4), 0, dp(4))
            }
            binding.todaySummaryContainer.addView(row)
        }
    }

    // --------------------------------------------------------------- heatmap

    /**
     * Month grid, one cell per day (plan §6.6):
     * green = all taken · yellow = partial/snoozed · red = missed present ·
     * gray = future / no data. Red wins over yellow; shape can't vary here,
     * so the history list below carries the non-color channel.
     */
    private fun renderHeatmap(monthEvents: List<DoseEvent>) {
        val grid = binding.heatmapGrid
        grid.removeAllViews()
        grid.columnCount = 7

        // Weekday header row.
        val symbols = DateFormatSymbols(Locale.getDefault()).shortWeekdays
        for (dayOfWeek in Calendar.SUNDAY..Calendar.SATURDAY) {
            grid.addView(headerCell(symbols[dayOfWeek].take(2)))
        }

        val eventsByDay = monthEvents.groupBy { dayOfMonth(it.scheduledAt) }
        val firstOfMonth = (month.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val leadingBlanks = firstOfMonth.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val daysInMonth = month.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = Calendar.getInstance()
        val isCurrentMonth = today.get(Calendar.YEAR) == month.get(Calendar.YEAR) &&
            today.get(Calendar.MONTH) == month.get(Calendar.MONTH)
        val isFutureMonth = month.timeInMillis > today.timeInMillis && !isCurrentMonth

        repeat(leadingBlanks) { grid.addView(dayCell("", R.color.transparent)) }

        for (day in 1..daysInMonth) {
            val isFutureDay = isFutureMonth ||
                (isCurrentMonth && day > today.get(Calendar.DAY_OF_MONTH))
            val events = eventsByDay[day].orEmpty()
            val colorRes = when {
                isFutureDay || events.isEmpty() -> R.color.heat_gray
                events.any { it.status == DoseStatus.MISSED } -> R.color.heat_red
                events.all { it.status == DoseStatus.TAKEN } -> R.color.heat_green
                else -> R.color.heat_yellow
            }
            grid.addView(dayCell(day.toString(), colorRes))
        }
    }

    private fun headerCell(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        layoutParams = gridParams()
    }

    private fun dayCell(label: String, colorRes: Int): TextView = TextView(this).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        minHeight = dp(40)
        setTextColor(ContextCompat.getColor(this@AnalyticsActivity, R.color.text_primary))
        setBackgroundColor(ContextCompat.getColor(this@AnalyticsActivity, colorRes))
        layoutParams = gridParams()
    }

    private fun gridParams(): GridLayout.LayoutParams =
        GridLayout.LayoutParams(
            GridLayout.spec(GridLayout.UNDEFINED, 1f),
            GridLayout.spec(GridLayout.UNDEFINED, 1f)
        ).apply {
            width = 0
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }

    // -------------------------------------------------------- timing insight

    /** "Napa: avg 12 min late" — mean of (respondedAt − scheduledAt) over TAKEN doses. */
    private fun renderDelays(medicines: List<Medicine>, monthEvents: List<DoseEvent>) {
        binding.delaysContainer.removeAllViews()
        var any = false
        for (medicine in medicines) {
            val delays = monthEvents
                .filter {
                    it.medicineId == medicine.id &&
                        it.status == DoseStatus.TAKEN &&
                        it.respondedAt != null
                }
                .map { (it.respondedAt ?: 0L) - it.scheduledAt }
            if (delays.isEmpty()) continue
            any = true
            val avgMinutes = (delays.average() / 60_000.0).roundToLong()
            val text = when {
                avgMinutes > 0 ->
                    getString(R.string.avg_late, medicine.name, avgMinutes)
                avgMinutes < 0 ->
                    getString(R.string.avg_early, medicine.name, abs(avgMinutes))
                else -> getString(R.string.on_time, medicine.name)
            }
            binding.delaysContainer.addView(TextView(this).apply {
                this.text = text
                textSize = 16f
                setPadding(0, dp(4), 0, dp(4))
            })
        }
        if (!any) {
            binding.delaysContainer.addView(mutedRow(getString(R.string.no_data_yet)))
        }
    }

    // ---------------------------------------------------------------- history

    private fun renderHistory(medicines: List<Medicine>, monthEvents: List<DoseEvent>) {
        binding.historyContainer.removeAllViews()
        if (monthEvents.isEmpty()) {
            binding.historyContainer.addView(mutedRow(getString(R.string.no_data_yet)))
            return
        }
        val names = medicines.associate { it.id to it.name }
        val dateFormat = SimpleDateFormat("d MMM", Locale.getDefault())
        val inflater = LayoutInflater.from(this)

        for (event in monthEvents.take(HISTORY_LIMIT)) {
            val row = ItemHistoryBinding.inflate(inflater, binding.historyContainer, false)
            row.medName.text = names[event.medicineId] ?: getString(R.string.unknown_medicine)
            row.schedText.text = getString(
                R.string.scheduled_at_format,
                dateFormat.format(Date(event.scheduledAt)),
                TimeUtils.formatTime(event.scheduledAt)
            )
            val statusRes: Int
            val colorRes: Int
            when (event.status) {
                DoseStatus.TAKEN -> { statusRes = R.string.status_taken; colorRes = R.color.green_taken }
                DoseStatus.MISSED -> { statusRes = R.string.status_missed; colorRes = R.color.red_missed }
                DoseStatus.SNOOZED -> { statusRes = R.string.status_snoozed; colorRes = R.color.amber_pending }
                DoseStatus.PENDING -> { statusRes = R.string.status_pending; colorRes = R.color.amber_pending }
            }
            row.statusText.setText(statusRes)
            row.statusText.setTextColor(ContextCompat.getColor(this, colorRes))
            row.takenText.text = event.respondedAt
                ?.takeIf { event.status == DoseStatus.TAKEN }
                ?.let { getString(R.string.taken_at, TimeUtils.formatTime(it)) }
                ?: ""
            binding.historyContainer.addView(row.root)
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun monthStartMillis(): Long =
        (month.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun monthEndMillis(): Long =
        (month.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, 1)
        }.timeInMillis - 1

    private fun dayOfMonth(millis: Long): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.DAY_OF_MONTH)

    private fun mutedRow(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(ContextCompat.getColor(this@AnalyticsActivity, R.color.text_muted))
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val HISTORY_LIMIT = 100
    }
}
