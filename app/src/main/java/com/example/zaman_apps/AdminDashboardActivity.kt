package com.example.zaman_apps

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.AdapterView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.example.zaman_apps.databinding.ActivityAdminDashboardBinding
import com.example.zaman_apps.input_form.EditDataActivity
import com.example.zaman_apps.utils.ServerConfig
import com.example.zaman_apps.utils.SessionHelper
import com.example.zaman_apps.utils.VolleyHelper
import com.example.zaman_apps.utils.setupStandardAdapter
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
import kotlin.math.min

class AdminDashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAdminDashboardBinding
    private val urlSheet = ServerConfig.SCRIPT_URL

    private var detailDataGlobal: JSONArray? = null
    private var selectedBulan = 0
    private var selectedTahun = 0
    private val currentChartLabels = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (SessionHelper.getRole(this) != "admin") {
            finish()
            return
        }

        binding = ActivityAdminDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val cal = Calendar.getInstance()
        selectedBulan = cal.get(Calendar.MONTH) + 1
        selectedTahun = cal.get(Calendar.YEAR)

        setupUI()
        loadDashboardData()
    }

    private var isInitializingSpinners = true

    private fun setupUI() {
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.swipeRefresh.setColorSchemeResources(R.color.brand_primary)
        binding.swipeRefresh.setOnRefreshListener { loadDashboardData() }

        // Setup Spinner Month & Year di Header Dashboard
        val namaBulanList = listOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember"
        )
        binding.spinnerDashboardMonth.setupStandardAdapter(this, namaBulanList)
        binding.spinnerDashboardMonth.setSelection(selectedBulan - 1)

        val tahunSekarang = Calendar.getInstance().get(Calendar.YEAR)
        val daftarTahun = (2022..tahunSekarang).map { it.toString() }.reversed()
        binding.spinnerDashboardYear.setupStandardAdapter(this, daftarTahun)
        selectedTahun = tahunSekarang
        val posTahun = daftarTahun.indexOf(selectedTahun.toString())
        if (posTahun >= 0) binding.spinnerDashboardYear.setSelection(posTahun)

        isInitializingSpinners = true

        binding.spinnerDashboardMonth.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: View?, position: Int, p3: Long) {
                val newBulan = position + 1
                if (newBulan != selectedBulan) {
                    selectedBulan = newBulan
                    updateChartFilterOptions()
                    if (!isInitializingSpinners) loadDashboardData()
                }
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }

        binding.spinnerDashboardYear.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: View?, position: Int, p3: Long) {
                val newTahun = (binding.spinnerDashboardYear.selectedItem as? String)?.toIntOrNull() ?: selectedTahun
                if (newTahun != selectedTahun) {
                    selectedTahun = newTahun
                    updateChartFilterOptions()
                    if (!isInitializingSpinners) loadDashboardData()
                }
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }

        updateChartFilterOptions()

        binding.spinnerChartFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: View?, position: Int, p3: Long) {
                if (!isInitializingSpinners) {
                    val filterText = binding.spinnerChartFilter.selectedItem?.toString() ?: ""
                    if (filterText.startsWith("7 Hari", ignoreCase = true) || filterText.startsWith("Tren Per Bulan", ignoreCase = true)) {
                        loadActivityStats()
                    } else {
                        processChartData(detailDataGlobal)
                    }
                }
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }

        isInitializingSpinners = false

        binding.btnNavRekapan.setOnClickListener {
            startActivity(Intent(this, RekapanActivity::class.java))
        }

        binding.btnNavKelolaUser.setOnClickListener {
            startActivity(Intent(this, KelolaUserActivity::class.java))
        }

        binding.swipeRefresh.setOnRefreshListener {
            monthlyLogCache.clear()
            loadDashboardData()
        }

        binding.btnDailyPrev.setOnClickListener {
            if (dailyCurrentPage > 1) {
                dailyCurrentPage--
                renderDailyPage()
            }
        }

        binding.btnDailyNext.setOnClickListener {
            val totalPages = ceil(currentTodayLogs.size.toDouble() / dailyItemsPerPage).toInt().coerceAtLeast(1)
            if (dailyCurrentPage < totalPages) {
                dailyCurrentPage++
                renderDailyPage()
            }
        }

        setupBarChart()
        setupLineChart()
        setupEntranceAnimations()
    }

    private fun updateChartFilterOptions() {
        val currentCal = Calendar.getInstance()
        val curMonth = currentCal.get(Calendar.MONTH) + 1
        val curYear = currentCal.get(Calendar.YEAR)

        val isCurrentMonthAndYear = (selectedBulan == curMonth && selectedTahun == curYear)

        val filters = if (isCurrentMonthAndYear) {
            listOf("Hari Ini", "7 Hari Terakhir", "Mingguan Bulan Ini (M1 - M5)", "Harian Bulan Ini (Tgl 1 - 31)", "Tren Per Bulan (Jan - Des)")
        } else {
            listOf("Mingguan Bulan Ini (M1 - M5)", "Harian Bulan Ini (Tgl 1 - 31)", "Tren Per Bulan (Jan - Des)")
        }

        binding.spinnerChartFilter.setupStandardAdapter(this, filters)
        binding.spinnerChartFilter.setSelection(0)
    }

    private fun setupEntranceAnimations() {
        val views = listOf(
            binding.tvSummaryTitle,
            binding.cardTotalSite,
            binding.cardTotalInput,
            binding.cardTotalUpdate,
            binding.cardChart,
            binding.tvActionTitle,
            binding.btnNavRekapan,
            binding.btnNavKelolaUser
        )

        views.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 50f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(500)
                .setStartDelay(80L * index)
                .setInterpolator(OvershootInterpolator(1.0f))
                .start()
        }
    }

    private fun setupBarChart() {
        binding.barChartAktivitas.apply {
            description.isEnabled = false
            setDrawGridBackground(false)
            setDrawBarShadow(false)
            setDrawValueAboveBar(true)
            isDragEnabled = true
            setScaleEnabled(false)
            setPinchZoom(false)
            setDoubleTapToZoomEnabled(false)
            setNoDataText("Memuat data analitik...")

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                granularity = 1f
                setCenterAxisLabels(true)
                textColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_secondary)
            }

            axisLeft.apply {
                setDrawGridLines(true)
                gridColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.divider)
                axisMinimum = 0f
                textColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_secondary)
            }

            axisRight.isEnabled = false
            legend.isEnabled = true

            // Tampilkan Pop Up / Toast Angka saat Grafis di-klik
            setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                override fun onValueSelected(e: Entry?, h: Highlight?) {
                    if (e != null && h != null) {
                        val count = e.y.toInt()
                        val dataSetIndex = h.dataSetIndex
                        val dataSetName = if (dataSetIndex == 0) "Input" else "Update"
                        val xIdx = e.x.toInt()
                        val labelName = currentChartLabels.getOrNull(xIdx) ?: ""

                        val msg = "📊 $labelName — $dataSetName: $count Aktivitas"
                        Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT)
                            .setBackgroundTint(Color.parseColor("#1F2937"))
                            .setTextColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.white))
                            .show()
                    }
                }

                override fun onNothingSelected() {}
            })
        }
    }

    private fun setupLineChart() {
        binding.lineChartAktivitas.apply {
            description.isEnabled = false
            setDrawGridBackground(false)
            isDragEnabled = false
            setScaleEnabled(false)
            setPinchZoom(false)
            setDoubleTapToZoomEnabled(false)
            setNoDataText("Memuat data analitik...")

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                granularity = 1f
                setCenterAxisLabels(false)
                textColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_secondary)
            }

            axisLeft.apply {
                setDrawGridLines(true)
                gridColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.divider)
                axisMinimum = 0f
                textColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_secondary)
            }

            axisRight.isEnabled = false
            legend.isEnabled = true

            setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                override fun onValueSelected(e: Entry?, h: Highlight?) {
                    if (e != null && h != null) {
                        val count = e.y.toInt()
                        val dataSetIndex = h.dataSetIndex
                        val dataSetName = if (dataSetIndex == 0) "Input" else "Update"
                        val xIdx = e.x.toInt()
                        val labelName = currentChartLabels.getOrNull(xIdx) ?: "Tgl ${xIdx + 1}"

                        val msg = "📊 $labelName — $dataSetName: $count Aktivitas"
                        Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT)
                            .setBackgroundTint(Color.parseColor("#1F2937"))
                            .setTextColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.white))
                            .show()
                    }
                }

                override fun onNothingSelected() {}
            })
        }
    }

    private val monthlyLogCache = mutableMapOf<String, JSONArray>()

    private fun loadDashboardData() {
        binding.overlayLoading.visibility = View.VISIBLE
        val queue = VolleyHelper.getRequestQueue(this)

        val idRequest = StringRequest(Request.Method.GET, "$urlSheet?action=list_ids",
            { response ->
                try {
                    val json = JSONObject(response)
                    if (json.optString("status") == "success") {
                        val ids = json.optJSONArray("ids")
                        binding.tvTotalSite.text = (ids?.length() ?: 0).toString()
                    }
                } catch (_: Exception) { }
                loadActivityStats(isInitialOrRefresh = true)
            },
            { loadActivityStats(isInitialOrRefresh = true) }
        )
        VolleyHelper.apply60sTimeout(idRequest)
        queue.add(idRequest)
    }

    private fun fetchLogsForMonth(bulan: Int, tahun: Int, onComplete: (JSONArray?) -> Unit) {
        val cacheKey = "${bulan}_${tahun}"
        if (monthlyLogCache.containsKey(cacheKey)) {
            onComplete(monthlyLogCache[cacheKey])
            return
        }

        val queue = VolleyHelper.getRequestQueue(this)
        val request = object : StringRequest(
            Method.POST, urlSheet,
            { response ->
                try {
                    val json = JSONObject(response)
                    if (json.optString("status") == "success") {
                        val detailArr = json.optJSONArray("detail") ?: JSONArray()
                        monthlyLogCache[cacheKey] = detailArr
                        onComplete(detailArr)
                    } else {
                        onComplete(null)
                    }
                } catch (_: Exception) {
                    onComplete(null)
                }
            },
            { onComplete(null) }
        ) {
            override fun getParams(): MutableMap<String, String> {
                val params = HashMap<String, String>()
                params["action"] = "get_rekap"
                params["requester_role"] = SessionHelper.getRole(this@AdminDashboardActivity)
                params["bulan"] = bulan.toString()
                params["bulan_pad"] = String.format(Locale.US, "%02d", bulan)
                params["month"] = String.format(Locale.US, "%02d", bulan)
                params["tahun"] = tahun.toString()
                params["year"] = tahun.toString()
                return params
            }
        }
        VolleyHelper.apply60sTimeout(request)
        queue.add(request)
    }

    private fun loadActivityStats(isInitialOrRefresh: Boolean = false) {
        if (isInitialOrRefresh) {
            binding.overlayLoading.visibility = View.VISIBLE
        } else {
            binding.layoutChartLoading.visibility = View.VISIBLE
            binding.barChartAktivitas.visibility = View.GONE
            binding.lineChartAktivitas.visibility = View.GONE
        }

        val chartFilterText = binding.spinnerChartFilter.selectedItem?.toString() ?: ""
        val is7HariFilter = chartFilterText.startsWith("7 Hari", ignoreCase = true)
        val isTrenPerBulanFilter = chartFilterText.startsWith("Tren Per Bulan", ignoreCase = true)

        val monthTahunPairsToFetch = mutableSetOf<Pair<Int, Int>>()
        monthTahunPairsToFetch.add(Pair(selectedBulan, selectedTahun))

        if (is7HariFilter) {
            val tempCal = Calendar.getInstance()
            tempCal.add(Calendar.DAY_OF_YEAR, -6)
            val prevMonth = tempCal.get(Calendar.MONTH) + 1
            val prevYear = tempCal.get(Calendar.YEAR)
            monthTahunPairsToFetch.add(Pair(prevMonth, prevYear))
        } else if (isTrenPerBulanFilter) {
            for (m in 1..selectedBulan) {
                monthTahunPairsToFetch.add(Pair(m, selectedTahun))
            }
        }

        val resultsMap = ConcurrentHashMap<Pair<Int, Int>, JSONArray>()
        val pendingCounter = AtomicInteger(monthTahunPairsToFetch.size)

        fun finishAndRender() {
            val mergedList = mutableListOf<JSONObject>()
            monthTahunPairsToFetch.forEach { pair ->
                val arr = resultsMap[pair]
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        mergedList.add(arr.getJSONObject(i))
                    }
                }
            }

            val finalArray = JSONArray()
            mergedList.forEach { finalArray.put(it) }
            detailDataGlobal = finalArray

            processChartData(detailDataGlobal)

            var totalIn = 0
            var totalUp = 0
            val cal = Calendar.getInstance()
            for (i in 0 until finalArray.length()) {
                val obj = finalArray.getJSONObject(i)
                val rawTs = obj.optString("timestamp")
                val date = parseDateFlexible(rawTs) ?: continue
                cal.time = date
                val m = cal.get(Calendar.MONTH) + 1
                val y = cal.get(Calendar.YEAR)

                if (m == selectedBulan && y == selectedTahun) {
                    val type = obj.optString("action_type").lowercase()
                    if (type.contains("input")) totalIn++ else totalUp++
                }
            }
            binding.tvTotalInput.text = totalIn.toString()
            binding.tvTotalUpdate.text = totalUp.toString()

            renderDailyActivityFeed(finalArray)

            binding.layoutChartLoading.visibility = View.GONE
            binding.overlayLoading.visibility = View.GONE
            binding.swipeRefresh.isRefreshing = false
        }

        monthTahunPairsToFetch.forEach { pair ->
            fetchLogsForMonth(pair.first, pair.second) { jsonArr ->
                if (jsonArr != null) {
                    resultsMap[pair] = jsonArr
                }
                if (pendingCounter.decrementAndGet() == 0) {
                    runOnUiThread { finishAndRender() }
                }
            }
        }
    }

    private fun parseDateFlexible(timestampStr: String): Date? {
        if (timestampStr.isBlank()) return null
        val cleanStr = timestampStr.trim()
        val formats = arrayOf(
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd"
        )
        for (fmt in formats) {
            try {
                return SimpleDateFormat(fmt, Locale.getDefault()).parse(cleanStr)
            } catch (_: Exception) {}
        }
        return null
    }

    private var dailyCurrentPage = 1
    private val dailyItemsPerPage = 5
    private val currentTodayLogs = mutableListOf<JSONObject>()

    private fun renderDailyActivityFeed(detail: JSONArray?) {
        val todayStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        val dateBadgeStr = SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(Date())
        binding.tvDailyDateBadge.text = dateBadgeStr

        currentTodayLogs.clear()
        dailyCurrentPage = 1

        if (detail != null && detail.length() > 0) {
            for (i in 0 until detail.length()) {
                val obj = detail.getJSONObject(i)
                val rawTs = obj.optString("timestamp")
                val date = parseDateFlexible(rawTs) ?: continue
                val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date)

                if (dateStr == todayStr) {
                    currentTodayLogs.add(obj)
                }
            }
        }

        renderDailyPage()
    }

    private fun renderDailyPage() {
        if (currentTodayLogs.isEmpty()) {
            binding.tvDailyActivityEmpty.visibility = View.VISIBLE
            binding.layoutDailyActivityFeed.visibility = View.GONE
            binding.layoutDailyPagination.visibility = View.GONE
            return
        }

        binding.tvDailyActivityEmpty.visibility = View.GONE
        binding.layoutDailyActivityFeed.visibility = View.VISIBLE

        val totalItems = currentTodayLogs.size
        val totalPages = ceil(totalItems.toDouble() / dailyItemsPerPage).toInt().coerceAtLeast(1)

        if (dailyCurrentPage > totalPages) dailyCurrentPage = totalPages
        if (dailyCurrentPage < 1) dailyCurrentPage = 1

        if (totalPages > 1) {
            binding.layoutDailyPagination.visibility = View.VISIBLE
            binding.tvDailyPageInfo.text = "Halaman $dailyCurrentPage dari $totalPages"
            binding.btnDailyPrev.isEnabled = dailyCurrentPage > 1
            binding.btnDailyNext.isEnabled = dailyCurrentPage < totalPages
        } else {
            binding.layoutDailyPagination.visibility = View.GONE
        }

        binding.layoutDailyActivityFeed.removeAllViews()

        val startIndex = (dailyCurrentPage - 1) * dailyItemsPerPage
        val endIndex = min(startIndex + dailyItemsPerPage, totalItems)
        val pageLogs = currentTodayLogs.subList(startIndex, endIndex)

        val density = resources.displayMetrics.density
        val margin8 = (8 * density).toInt()
        val margin12 = (12 * density).toInt()

        for (item in pageLogs) {
            val uname = item.optString("username").trim().ifBlank { "Teknisi" }
            val siteId = item.optString("site_id").trim().ifBlank { "Site" }
            val rawType = item.optString("action_type").lowercase()
            val isInput = rawType.contains("input")
            val actionText = if (isInput) "INPUT" else "UPDATE"

            val rawTs = item.optString("timestamp")
            val date = parseDateFlexible(rawTs)
            val timeStr = if (date != null) SimpleDateFormat("HH:mm", Locale.getDefault()).format(date) + " WIB" else "Hari Ini"

            val cardView = MaterialCardView(this).apply {
                radius = 12 * density
                cardElevation = 0f
                setStrokeColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.input_border))
                strokeWidth = (1 * density).toInt()
                setCardBackgroundColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.white))
                isClickable = true
                isFocusable = true
                val typedValue = TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, typedValue, true)
                foreground = ContextCompat.getDrawable(this@AdminDashboardActivity, typedValue.resourceId)

                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 0, 0, margin8)
                }
                setOnClickListener {
                    showSiteDetailDialog(siteId)
                }
            }

            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(margin12, margin12, margin12, margin12)
            }

            val badgeTv = TextView(this).apply {
                text = actionText
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 6 * density
                    if (isInput) {
                        setColor(Color.parseColor("#E8F5E9"))
                    } else {
                        setColor(Color.parseColor("#FFF3E0"))
                    }
                }
                setTextColor(if (isInput) Color.parseColor("#2E7D32") else Color.parseColor("#E65100"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = margin12
                }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleTv = TextView(this).apply {
                text = "$uname • $siteId"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_primary))
            }

            val subtitleTv = TextView(this).apply {
                text = "Pukul $timeStr"
                textSize = 11f
                setTextColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_secondary))
            }

            textCol.addView(titleTv)
            textCol.addView(subtitleTv)

            val arrowTv = TextView(this).apply {
                text = "›"
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_secondary))
            }

            rowLayout.addView(badgeTv)
            rowLayout.addView(textCol)
            rowLayout.addView(arrowTv)

            cardView.addView(rowLayout)
            binding.layoutDailyActivityFeed.addView(cardView)
        }
    }

    private fun showSiteDetailDialog(siteId: String) {
        val queue = VolleyHelper.getRequestQueue(this)
        val url = "$urlSheet?action=get_detail&site_id=$siteId"

        val progressDialog = MaterialAlertDialogBuilder(this)
            .setMessage("Memuat data site $siteId...")
            .setCancelable(false)
            .show()

        val request = StringRequest(Request.Method.GET, url,
            { response ->
                progressDialog.dismiss()
                try {
                    val json = JSONObject(response)
                    if (json.optString("status") == "success") {
                        val data = json.optJSONObject("data")
                        if (data != null) {
                            displaySiteDetailModal(data)
                        } else {
                            Snackbar.make(binding.root, "Data site $siteId tidak ditemukan", Snackbar.LENGTH_SHORT).show()
                        }
                    } else {
                        Snackbar.make(binding.root, json.optString("message", "Gagal memuat data site"), Snackbar.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Snackbar.make(binding.root, "Terjadi kesalahan memuat detail site", Snackbar.LENGTH_SHORT).show()
                }
            },
            {
                progressDialog.dismiss()
                Snackbar.make(binding.root, "Koneksi gagal, coba lagi nanti", Snackbar.LENGTH_SHORT).show()
            }
        )
        VolleyHelper.apply60sTimeout(request)
        queue.add(request)
    }

    private fun displaySiteDetailModal(data: JSONObject) {
        val siteId = data.optString("site_id", "-")
        val siteName = data.optString("site_name", "-")
        val power = data.optString("power", "-")
        val idPelanggan = data.optString("id_pelanggan", "-")
        val mcbKwh = data.optString("mcb_kwh", "-")
        val daya = data.optString("daya", "-")
        val rV = data.optString("r_v", "-")
        val sV = data.optString("s_v", "-")
        val tV = data.optString("t_v", "-")
        val rA = data.optString("r_a", "-")
        val sA = data.optString("s_a", "-")
        val tA = data.optString("t_a", "-")
        val lastUpdate = data.optString("last_update", "-")

        val message = """
            🏢 Site Name: $siteName
            💡 Power: $power
            🆔 ID Pelanggan: $idPelanggan
            🔌 MCB kWh: $mcbKwh | Daya: $daya
            
            🔋 Tegangan (V): R: $rV | S: $sV | T: $tV
            ⚡ Arus (A): R: $rA | S: $sA | T: $tA
            
            🔄 Terakhir Update: $lastUpdate
        """.trimIndent()

        MaterialAlertDialogBuilder(this)
            .setTitle("📍 Detail Site: $siteId")
            .setMessage(message)
            .setPositiveButton("Buka Edit Data") { _, _ ->
                val intent = Intent(this, EditDataActivity::class.java).apply {
                    putExtra("SEARCH_SITE_ID", siteId)
                }
                startActivity(intent)
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun processChartData(detail: JSONArray?) {
        if (detail == null) return

        val filterText = binding.spinnerChartFilter.selectedItem?.toString() ?: "Mingguan"
        val entriesInput = mutableListOf<Entry>()
        val entriesUpdate = mutableListOf<Entry>()
        currentChartLabels.clear()
        val cal = Calendar.getInstance()

        when {
            filterText.startsWith("Hari Ini", ignoreCase = true) -> {
                val todayStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
                var todayInput = 0
                var todayUpdate = 0

                for (i in 0 until detail.length()) {
                    val obj = detail.getJSONObject(i)
                    val rawTs = obj.optString("timestamp")
                    val date = parseDateFlexible(rawTs) ?: continue
                    val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date)
                    val type = obj.optString("action_type").lowercase()

                    if (dateStr == todayStr) {
                        if (type.contains("input")) todayInput++ else todayUpdate++
                    }
                }

                entriesInput.add(BarEntry(0f, todayInput.toFloat()))
                entriesUpdate.add(BarEntry(0f, todayUpdate.toFloat()))
                currentChartLabels.add("Hari Ini")
            }
            filterText.startsWith("7 Hari", ignoreCase = true) -> {
                val dayMapInput = mutableMapOf<String, Int>()
                val dayMapUpdate = mutableMapOf<String, Int>()

                for (i in 0 until detail.length()) {
                    val obj = detail.getJSONObject(i)
                    val rawTs = obj.optString("timestamp")
                    val date = parseDateFlexible(rawTs) ?: continue
                    val fullDateKey = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date)
                    val type = obj.optString("action_type").lowercase()

                    if (type.contains("input")) {
                        dayMapInput[fullDateKey] = dayMapInput.getOrDefault(fullDateKey, 0) + 1
                    } else {
                        dayMapUpdate[fullDateKey] = dayMapUpdate.getOrDefault(fullDateKey, 0) + 1
                    }
                }

                var idx = 0f
                for (i in 6 downTo 0) {
                    val tempCal = Calendar.getInstance()
                    tempCal.add(Calendar.DAY_OF_YEAR, -i)
                    val fullDateKey = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(tempCal.time)
                    val displayLabel = SimpleDateFormat("dd/MM", Locale.getDefault()).format(tempCal.time)

                    val inCount = dayMapInput.getOrDefault(fullDateKey, 0)
                    val upCount = dayMapUpdate.getOrDefault(fullDateKey, 0)

                    entriesInput.add(BarEntry(idx, inCount.toFloat()))
                    entriesUpdate.add(BarEntry(idx, upCount.toFloat()))
                    currentChartLabels.add(displayLabel)
                    idx += 1f
                }
            }
            filterText.startsWith("Harian", ignoreCase = true) -> {
                val dayInput = mutableMapOf<Int, Int>()
                val dayUpdate = mutableMapOf<Int, Int>()

                for (i in 0 until detail.length()) {
                    val obj = detail.getJSONObject(i)
                    val rawTs = obj.optString("timestamp")
                    val date = parseDateFlexible(rawTs) ?: continue
                    val type = obj.optString("action_type").lowercase()

                    cal.time = date
                    val month = cal.get(Calendar.MONTH) + 1
                    val year = cal.get(Calendar.YEAR)

                    if (month == selectedBulan && year == selectedTahun) {
                        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
                        if (type.contains("input")) {
                            dayInput[dayOfMonth] = dayInput.getOrDefault(dayOfMonth, 0) + 1
                        } else {
                            dayUpdate[dayOfMonth] = dayUpdate.getOrDefault(dayOfMonth, 0) + 1
                        }
                    }
                }

                cal.set(selectedTahun, selectedBulan - 1, 1)
                val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                var idx = 0f
                for (d in 1..maxDays) {
                    entriesInput.add(BarEntry(idx, dayInput.getOrDefault(d, 0).toFloat()))
                    entriesUpdate.add(BarEntry(idx, dayUpdate.getOrDefault(d, 0).toFloat()))
                    currentChartLabels.add(d.toString())
                    idx += 1f
                }
            }
            filterText.startsWith("Tren Per Bulan", ignoreCase = true) -> {
                val monthInput = mutableMapOf<Int, Int>()
                val monthUpdate = mutableMapOf<Int, Int>()

                for (i in 0 until detail.length()) {
                    val obj = detail.getJSONObject(i)
                    val rawTs = obj.optString("timestamp")
                    val date = parseDateFlexible(rawTs) ?: continue
                    val type = obj.optString("action_type").lowercase()

                    cal.time = date
                    val month = cal.get(Calendar.MONTH) + 1
                    val year = cal.get(Calendar.YEAR)

                    if (year == selectedTahun) {
                        if (type.contains("input")) {
                            monthInput[month] = monthInput.getOrDefault(month, 0) + 1
                        } else {
                            monthUpdate[month] = monthUpdate.getOrDefault(month, 0) + 1
                        }
                    }
                }

                val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Ags", "Sep", "Okt", "Nov", "Des")
                var idx = 0f
                for (m in 1..12) {
                    entriesInput.add(BarEntry(idx, monthInput.getOrDefault(m, 0).toFloat()))
                    entriesUpdate.add(BarEntry(idx, monthUpdate.getOrDefault(m, 0).toFloat()))
                    currentChartLabels.add(monthNames[m - 1])
                    idx += 1f
                }
            }
            else -> { // Mingguan Bulan Ini (M1 - M5)
                val weekInput = mutableMapOf<Int, Int>()
                val weekUpdate = mutableMapOf<Int, Int>()

                for (i in 0 until detail.length()) {
                    val obj = detail.getJSONObject(i)
                    val rawTs = obj.optString("timestamp")
                    val date = parseDateFlexible(rawTs) ?: continue
                    val type = obj.optString("action_type").lowercase()

                    cal.time = date
                    val month = cal.get(Calendar.MONTH) + 1
                    val year = cal.get(Calendar.YEAR)

                    if (month == selectedBulan && year == selectedTahun) {
                        val week = cal.get(Calendar.WEEK_OF_MONTH)
                        if (type.contains("input")) {
                            weekInput[week] = weekInput.getOrDefault(week, 0) + 1
                        } else {
                            weekUpdate[week] = weekUpdate.getOrDefault(week, 0) + 1
                        }
                    }
                }

                var idx = 0f
                for (w in 1..5) {
                    entriesInput.add(BarEntry(idx, weekInput.getOrDefault(w, 0).toFloat()))
                    entriesUpdate.add(BarEntry(idx, weekUpdate.getOrDefault(w, 0).toFloat()))
                    currentChartLabels.add("M$w")
                    idx += 1f
                }
            }
        }



        val isLineChartMode = filterText.startsWith("Harian", ignoreCase = true) || filterText.startsWith("Tren Per Bulan", ignoreCase = true)

        if (isLineChartMode) {
            binding.barChartAktivitas.visibility = View.GONE
            binding.lineChartAktivitas.visibility = View.VISIBLE

            val set1 = LineDataSet(entriesInput, "Input").apply {
                color = ContextCompat.getColor(this@AdminDashboardActivity, R.color.brand_primary)
                setCircleColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.brand_primary))
                circleRadius = 4f
                lineWidth = 2.5f
                mode = LineDataSet.Mode.CUBIC_BEZIER
                setDrawFilled(true)
                fillColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.brand_primary_lightest)
                setDrawValues(true)
                valueTextSize = 10f
                valueTextColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_primary)
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return if (value > 0f) value.toInt().toString() else ""
                    }
                }
            }

            val set2 = LineDataSet(entriesUpdate, "Update").apply {
                color = ContextCompat.getColor(this@AdminDashboardActivity, R.color.warning)
                setCircleColor(ContextCompat.getColor(this@AdminDashboardActivity, R.color.warning))
                circleRadius = 4f
                lineWidth = 2.5f
                mode = LineDataSet.Mode.CUBIC_BEZIER
                setDrawFilled(true)
                fillColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.warning_soft)
                setDrawValues(true)
                valueTextSize = 10f
                valueTextColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_primary)
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return if (value > 0f) value.toInt().toString() else ""
                    }
                }
            }

            val lineData = LineData(set1, set2)

            binding.lineChartAktivitas.apply {
                this.data = lineData
                xAxis.apply {
                    valueFormatter = IndexAxisValueFormatter(currentChartLabels)
                    axisMinimum = 0f
                    axisMaximum = (currentChartLabels.size - 1).toFloat().coerceAtLeast(0f)
                    // Teknik 1: Untuk Harian 31 Hari, gunakan labelCount = 7 agar sumbu X lega dan tidak pernah bertumpuk!
                    labelCount = if (currentChartLabels.size > 12) 7 else currentChartLabels.size
                    granularity = 1f
                }
                notifyDataSetChanged()
                fitScreen()
                animateY(500)
                invalidate()
            }
        } else {
            binding.lineChartAktivitas.visibility = View.GONE
            binding.barChartAktivitas.visibility = View.VISIBLE

            val barEntriesInput = entriesInput.map { BarEntry(it.x, it.y) }
            val barEntriesUpdate = entriesUpdate.map { BarEntry(it.x, it.y) }

            val set1 = BarDataSet(barEntriesInput, "Input").apply {
                color = ContextCompat.getColor(this@AdminDashboardActivity, R.color.brand_primary)
                setDrawValues(true)
                valueTextSize = 10f
                valueTextColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_primary)
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return if (value > 0f) value.toInt().toString() else ""
                    }
                }
            }

            val set2 = BarDataSet(barEntriesUpdate, "Update").apply {
                color = ContextCompat.getColor(this@AdminDashboardActivity, R.color.warning)
                setDrawValues(true)
                valueTextSize = 10f
                valueTextColor = ContextCompat.getColor(this@AdminDashboardActivity, R.color.text_primary)
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return if (value > 0f) value.toInt().toString() else ""
                    }
                }
            }

            val groupSpace = 0.34f
            val barSpace = 0.03f
            val barWidth = 0.3f

            val data = BarData(set1, set2)
            data.barWidth = barWidth

            binding.barChartAktivitas.apply {
                this.data = data
                xAxis.apply {
                    valueFormatter = IndexAxisValueFormatter(currentChartLabels)
                    axisMinimum = 0f
                    axisMaximum = currentChartLabels.size.toFloat()
                    labelCount = currentChartLabels.size
                    setCenterAxisLabels(true)
                }
                groupBars(0f, groupSpace, barSpace)
                notifyDataSetChanged()

                if (currentChartLabels.size > 12) {
                    isDragEnabled = true
                    setVisibleXRangeMaximum(8f)
                    moveViewToX(0f)
                } else {
                    fitScreen()
                    setVisibleXRange(1f, currentChartLabels.size.toFloat())
                    moveViewToX(0f)
                    isDragEnabled = false
                }

                animateY(500)
                invalidate()
            }
        }
    }
}
