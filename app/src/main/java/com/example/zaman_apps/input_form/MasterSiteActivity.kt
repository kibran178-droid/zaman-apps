package com.example.zaman_apps.input_form

import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.transition.TransitionManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.CircularProgressDrawable
import androidx.viewpager2.widget.ViewPager2
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.bumptech.glide.Glide
import com.example.zaman_apps.R
import com.example.zaman_apps.databinding.ActivityMasterSiteBinding
import com.example.zaman_apps.utils.GalleryAdapter
import com.example.zaman_apps.utils.MasterSiteAdapter
import com.example.zaman_apps.utils.ServerConfig
import com.example.zaman_apps.utils.SessionHelper
import com.example.zaman_apps.utils.VolleyHelper
import com.google.android.material.card.MaterialCardView
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

class MasterSiteActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMasterSiteBinding
    private val urlSheet = ServerConfig.SCRIPT_URL

    private var masterSiteList = mutableListOf<JSONObject>()
    private var filteredSiteList = mutableListOf<JSONObject>()
    private var pageAdapter: MasterPageAdapter? = null

    private var currentPage = 1
    private val itemsPerPage = 20
    private var isAdmin = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMasterSiteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        isAdmin = SessionHelper.getRole(this) == "admin"

        val searchSiteId = intent.getStringExtra("SEARCH_SITE_ID")
        if (!searchSiteId.isNullOrBlank()) {
            binding.etSearchMasterSite.setText(searchSiteId)
        }

        setupToolbar()
        setupViewPager()
        setupListeners()

        loadMasterSiteData()
    }

    private fun setupToolbar() {
        binding.toolbarMasterSite.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupViewPager() {
        pageAdapter = MasterPageAdapter(
            totalPages = 1,
            filteredList = filteredSiteList,
            itemsPerPage = itemsPerPage,
            isAdmin = isAdmin,
            onItemClick = { obj -> showMasterSiteDetailDialog(obj) },
            onEditClick = { obj -> navigateToEditDataActivity(obj) },
            onDeleteClick = { obj -> showDeleteMasterSiteDialog(obj) }
        )
        binding.vpMasterPages.adapter = pageAdapter
        binding.vpMasterPages.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                val newPage = position + 1
                if (currentPage != newPage) {
                    currentPage = newPage
                    updatePaginationUI()
                }
            }
        })
    }

    private fun setupListeners() {
        binding.swipeRefreshMaster.setColorSchemeResources(R.color.brand_primary)
        binding.swipeRefreshMaster.setOnRefreshListener {
            loadMasterSiteData(isManualRefresh = true)
        }

        binding.btnTambahMasterSite.setOnClickListener {
            startActivity(Intent(this, InputanActivity::class.java))
        }

        binding.btnPrevPageMaster.setOnClickListener {
            if (currentPage > 1) {
                currentPage--
                binding.vpMasterPages.setCurrentItem(currentPage - 1, true)
                updatePaginationUI()
            }
        }

        binding.btnNextPageMaster.setOnClickListener {
            val totalPages = maxOf(1, Math.ceil(filteredSiteList.size.toDouble() / itemsPerPage).toInt())
            if (currentPage < totalPages) {
                currentPage++
                binding.vpMasterPages.setCurrentItem(currentPage - 1, true)
                updatePaginationUI()
            }
        }

        binding.etSearchMasterSite.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentPage = 1
                filterSiteList(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun filterSiteList(query: String) {
        val q = query.trim().lowercase()
        filteredSiteList.clear()
        if (q.isEmpty()) {
            filteredSiteList.addAll(masterSiteList)
        } else {
            masterSiteList.forEach { obj ->
                val id = obj.optString("site_id").ifEmpty { obj.optString("id_site") }.lowercase()
                val name = obj.optString("site_name").ifEmpty { obj.optString("nama_site") }.lowercase()
                val region = obj.optString("region").ifEmpty { obj.optString("wilayah") }.lowercase()
                if (id.contains(q) || name.contains(q) || region.contains(q)) {
                    filteredSiteList.add(obj)
                }
            }
        }
        renderPageData()
    }

    private fun renderPageData() {
        val totalItems = filteredSiteList.size
        val totalPages = maxOf(1, Math.ceil(totalItems.toDouble() / itemsPerPage).toInt())

        if (currentPage > totalPages) currentPage = totalPages
        if (currentPage < 1) currentPage = 1

        if (totalItems == 0) {
            binding.tvTotalSiteCount.text = "0 Master Site Terdaftar"
            binding.cardPaginationMaster.visibility = View.GONE
            binding.tvMasterEmpty.visibility = View.VISIBLE
            binding.vpMasterPages.visibility = View.GONE
            pageAdapter?.updateData(0, emptyList())
            return
        }

        binding.tvMasterEmpty.visibility = View.GONE
        binding.vpMasterPages.visibility = View.VISIBLE

        pageAdapter?.updateData(totalPages, filteredSiteList)
        if (binding.vpMasterPages.currentItem != currentPage - 1) {
            binding.vpMasterPages.setCurrentItem(currentPage - 1, false)
        }

        updatePaginationUI()
    }

    private fun updatePaginationUI() {
        val totalItems = filteredSiteList.size
        val totalPages = maxOf(1, Math.ceil(totalItems.toDouble() / itemsPerPage).toInt())

        val startIndex = (currentPage - 1) * itemsPerPage
        val endIndex = minOf(startIndex + itemsPerPage, totalItems)

        binding.tvTotalSiteCount.text = "Menampilkan ${startIndex + 1} – $endIndex dari $totalItems Master Site"

        if (totalPages > 1) {
            binding.cardPaginationMaster.visibility = View.VISIBLE

            binding.btnPrevPageMaster.isEnabled = (currentPage > 1)
            binding.btnPrevPageMaster.alpha = if (currentPage > 1) 1.0f else 0.3f

            binding.btnNextPageMaster.isEnabled = (currentPage < totalPages)
            binding.btnNextPageMaster.alpha = if (currentPage < totalPages) 1.0f else 0.3f

            binding.containerPageNumbersMaster.removeAllViews()
            val density = resources.displayMetrics.density

            for (p in 1..totalPages) {
                val isSelected = (p == currentPage)
                val btnPage = MaterialButton(this@MasterSiteActivity, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                    minWidth = (36 * density).toInt()
                    minimumWidth = (36 * density).toInt()
                    height = (36 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    setPadding(0, 0, 0, 0)
                    text = p.toString()
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    cornerRadius = (10 * density).toInt()

                    if (isSelected) {
                        backgroundTintList = ColorStateList.valueOf(Color.parseColor("#006837"))
                        setTextColor(Color.WHITE)
                    } else {
                        backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F1F5F9"))
                        setTextColor(Color.parseColor("#1E293B"))
                    }

                    setOnClickListener {
                        if (currentPage != p) {
                            currentPage = p
                            binding.vpMasterPages.setCurrentItem(currentPage - 1, true)
                            updatePaginationUI()
                        }
                    }
                }

                val params = LinearLayout.LayoutParams((36 * density).toInt(), (36 * density).toInt()).apply {
                    marginEnd = (4 * density).toInt()
                }
                binding.containerPageNumbersMaster.addView(btnPage, params)
            }

            binding.containerPageNumbersMaster.post {
                val activePill = binding.containerPageNumbersMaster.getChildAt(currentPage - 1)
                if (activePill != null) {
                    val scrollX = activePill.left - (binding.hsPageNumbersMaster.width / 2) + (activePill.width / 2)
                    binding.hsPageNumbersMaster.smoothScrollTo(scrollX.coerceAtLeast(0), 0)
                }
            }
        } else {
            binding.cardPaginationMaster.visibility = View.GONE
        }
    }

    private fun loadMasterSiteData(isManualRefresh: Boolean = false) {
        if (!isManualRefresh) {
            binding.pbMasterLoading.visibility = View.VISIBLE
        }
        binding.tvMasterEmpty.visibility = View.GONE

        val queue = VolleyHelper.getRequestQueue(this)
        val requestUrl = "$urlSheet?action=list_ids&mode=rich"

        val request = StringRequest(
            Request.Method.GET, requestUrl,
            { response ->
                try {
                    val json = JSONObject(response)
                    if (json.optString("status") == "success") {
                        val idsArray = json.optJSONArray("ids")
                            ?: json.optJSONArray("sites")
                            ?: json.optJSONArray("master_site")
                            ?: json.optJSONArray("data")
                        masterSiteList.clear()

                        var hasRichData = false
                        if (idsArray != null && idsArray.length() > 0) {
                            for (i in 0 until idsArray.length()) {
                                val item = idsArray.get(i)
                                val siteObj = JSONObject()
                                if (item is JSONObject) {
                                    val siteId = item.optString("site_id").ifEmpty { item.optString("id_site") }
                                    siteObj.put("site_id", siteId)
                                    siteObj.put("site_name", item.optString("site_name").ifEmpty { item.optString("nama_site", siteId) })
                                    siteObj.put("end_site", item.optString("end_site").ifEmpty { item.optString("endSite", "-") })
                                    siteObj.put("class_sem2_2025", item.optString("class_sem2_2025").ifEmpty { item.optString("class_site", item.optString("site_class", item.optString("class", "-"))) })
                                    siteObj.put("power", item.optString("power").ifEmpty { item.optString("sumber_power", "-") })
                                    val rawUpd = optVal(item, "updated_at", "last_update")
                                    siteObj.put("last_update", if (rawUpd != "-") rawUpd else "-")
                                    siteObj.put("last_user", item.optString("last_user").ifEmpty { item.optString("username", "Teknisi") })
                                    if (siteObj.optString("end_site") != "-" || siteObj.optString("class_sem2_2025") != "-") {
                                        hasRichData = true
                                    }
                                } else {
                                    val idStr = item.toString()
                                    siteObj.put("site_id", idStr)
                                    siteObj.put("site_name", idStr)
                                    siteObj.put("end_site", "-")
                                    siteObj.put("class_sem2_2025", "-")
                                    siteObj.put("power", "-")
                                    siteObj.put("last_update", "-")
                                    siteObj.put("last_user", "Teknisi")
                                }
                                masterSiteList.add(siteObj)
                            }
                            if (hasRichData) {
                                binding.pbMasterLoading.visibility = View.GONE
                                binding.swipeRefreshMaster.isRefreshing = false
                                currentPage = 1
                                filterSiteList(binding.etSearchMasterSite.text.toString())
                                loadFallbackSiteDataFromRekap()
                            } else {
                                loadFallbackSiteDataFromRekap()
                            }
                        } else {
                            loadFallbackSiteDataFromRekap()
                        }
                    } else {
                        loadFallbackSiteDataFromRekap()
                    }
                } catch (_: Exception) {
                    loadFallbackSiteDataFromRekap()
                }
            },
            {
                loadFallbackSiteDataFromRekap()
            }
        )

        VolleyHelper.apply60sTimeout(request)
        queue.add(request)
    }

    private fun loadFallbackSiteDataFromRekap() {
        val username = SessionHelper.getUsername(this)

        val queue = VolleyHelper.getRequestQueue(this)
        val request = object : StringRequest(
            Method.POST, urlSheet,
            { response ->
                binding.pbMasterLoading.visibility = View.GONE
                binding.swipeRefreshMaster.isRefreshing = false
                try {
                    val json = JSONObject(response)
                    if (json.optString("status") == "success") {
                        val detailArray = json.optJSONArray("detail") ?: json.optJSONArray("rekap")
                        val siteMap = LinkedHashMap<String, JSONObject>()

                        if (detailArray != null) {
                            for (i in 0 until detailArray.length()) {
                                val item = detailArray.getJSONObject(i)
                                val siteId = item.optString("site_id").ifEmpty { item.optString("id_site") }
                                val actionType = item.optString("action_type").uppercase()
                                val isUpdateAction = (actionType == "UPDATE" || actionType == "EDIT")

                                if (siteId.isNotEmpty() && !siteMap.containsKey(siteId)) {
                                    val siteObj = JSONObject().apply {
                                        put("site_id", siteId)
                                        put("site_name", item.optString("site_name").ifEmpty { item.optString("nama_site", siteId) })
                                        put("end_site", item.optString("end_site").ifEmpty { item.optString("endSite", "-") })
                                        put("class_sem2_2025", item.optString("class_sem2_2025").ifEmpty { item.optString("class_site", item.optString("site_class", item.optString("class", "-"))) })
                                        put("power", item.optString("power").ifEmpty { item.optString("sumber_power", "-") })
                                        put("last_update", if (isUpdateAction) item.optString("timestamp").ifEmpty { item.optString("tanggal", "-") } else "-")
                                        put("last_user", item.optString("username").ifEmpty { item.optString("name", "Teknisi") })
                                    }
                                    siteMap[siteId] = siteObj
                                }
                            }
                        }

                        if (siteMap.isNotEmpty()) {
                            if (masterSiteList.isNotEmpty()) {
                                for (i in 0 until masterSiteList.size) {
                                    val oldObj = masterSiteList[i]
                                    val sId = oldObj.optString("site_id")
                                    val richObj = siteMap[sId]
                                    if (richObj != null) {
                                        val logUser = richObj.optString("last_user")
                                        if (logUser.isNotEmpty() && logUser != "-") {
                                            oldObj.put("last_user", logUser)
                                        }
                                        val logUpdate = richObj.optString("last_update")
                                        if (logUpdate.isNotEmpty() && logUpdate != "-") {
                                            oldObj.put("last_update", logUpdate)
                                        }
                                    }
                                }
                                val existingIds = masterSiteList.map { it.optString("site_id") }.toSet()
                                for ((sId, richObj) in siteMap) {
                                    if (!existingIds.contains(sId)) {
                                        masterSiteList.add(richObj)
                                    }
                                }
                            } else {
                                masterSiteList.clear()
                                masterSiteList.addAll(siteMap.values)
                            }
                            currentPage = 1
                            filterSiteList(binding.etSearchMasterSite.text.toString())
                        } else if (masterSiteList.isNotEmpty()) {
                            currentPage = 1
                            filterSiteList(binding.etSearchMasterSite.text.toString())
                        }
                    } else if (masterSiteList.isNotEmpty()) {
                        currentPage = 1
                        filterSiteList(binding.etSearchMasterSite.text.toString())
                    }
                } catch (_: Exception) {
                    if (masterSiteList.isNotEmpty()) {
                        currentPage = 1
                        filterSiteList(binding.etSearchMasterSite.text.toString())
                    }
                }
            },
            {
                binding.pbMasterLoading.visibility = View.GONE
                binding.swipeRefreshMaster.isRefreshing = false
                if (masterSiteList.isNotEmpty()) {
                    currentPage = 1
                    filterSiteList(binding.etSearchMasterSite.text.toString())
                } else {
                    showSnackbar("Koneksi bermasalah saat memuat data site", isError = true)
                }
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                val params = HashMap<String, String>()
                params["action"] = "get_rekap"
                params["username"] = username
                params["role"] = "admin"
                params["requester_role"] = "admin"
                return params
            }
        }

        VolleyHelper.apply60sTimeout(request)
        queue.add(request)
    }

    private fun showMasterSiteDetailDialog(obj: JSONObject) {
        val siteId = obj.optString("site_id").ifEmpty { obj.optString("id_site") }
        if (siteId.isEmpty()) {
            showSnackbar("ID Site tidak valid", isError = true)
            return
        }

        val dialog = Dialog(this, R.style.DialogEditTheme)
        val dialogView = layoutInflater.inflate(R.layout.dialog_master_site_detail_full, null)
        dialog.setContentView(dialogView)

        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = ContextCompat.getColor(this@MasterSiteActivity, R.color.brand_primary_dark)
        }

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvFullDetailTitle)
        val tvSubtitle = dialogView.findViewById<TextView>(R.id.tvFullDetailSubtitle)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btnCloseFullDetail)
        val pbLoading = dialogView.findViewById<ProgressBar>(R.id.pbFullDetailLoading)
        val scrollContent = dialogView.findViewById<NestedScrollView>(R.id.scrollFullDetail)

        // Identitas
        val tvSiteId = dialogView.findViewById<TextView>(R.id.tvDetailSiteId)
        val tvSiteName = dialogView.findViewById<TextView>(R.id.tvDetailSiteName)
        val tvEndSite = dialogView.findViewById<TextView>(R.id.tvDetailEndSite)
        val tvClass = dialogView.findViewById<TextView>(R.id.tvDetailClass)
        val tvCreatedDate = dialogView.findViewById<TextView>(R.id.tvDetailCreatedDate)
        val tvUpdatedDate = dialogView.findViewById<TextView>(R.id.tvDetailUpdatedDate)

        // PLN & Kelistrikan
        val tvPower = dialogView.findViewById<TextView>(R.id.tvDetailPower)
        val tvIdPelanggan = dialogView.findViewById<TextView>(R.id.tvDetailIdPelanggan)
        val tvMcb = dialogView.findViewById<TextView>(R.id.tvDetailMcb)
        val tvDaya = dialogView.findViewById<TextView>(R.id.tvDetailDaya)
        val tvTeganganR = dialogView.findViewById<TextView>(R.id.tvDetailTeganganR)
        val tvTeganganS = dialogView.findViewById<TextView>(R.id.tvDetailTeganganS)
        val tvTeganganT = dialogView.findViewById<TextView>(R.id.tvDetailTeganganT)
        val tvArusR = dialogView.findViewById<TextView>(R.id.tvDetailArusR)
        val tvArusS = dialogView.findViewById<TextView>(R.id.tvDetailArusS)
        val tvArusT = dialogView.findViewById<TextView>(R.id.tvDetailArusT)

        // EAS Alarm Badges
        val badgeMainsFail = dialogView.findViewById<TextView>(R.id.badgeMainsFail)
        val badgeRectiFail = dialogView.findViewById<TextView>(R.id.badgeRectiFail)
        val badgeStolen = dialogView.findViewById<TextView>(R.id.badgeStolen)
        val badgeLowBatt = dialogView.findViewById<TextView>(R.id.badgeLowBatt)
        val badgeEngRun = dialogView.findViewById<TextView>(R.id.badgeEngRun)

        // Genset
        val cardGenset = dialogView.findViewById<MaterialCardView>(R.id.cardDetailGenset)
        val containerGenset1 = dialogView.findViewById<LinearLayout>(R.id.containerGenset1)
        val tvGenset1Merk = dialogView.findViewById<TextView>(R.id.tvGenset1Merk)
        val tvGenset1Cap = dialogView.findViewById<TextView>(R.id.tvGenset1Cap)
        val tvGenset1Status = dialogView.findViewById<TextView>(R.id.tvGenset1Status)
        val tvGenset1Remark = dialogView.findViewById<TextView>(R.id.tvGenset1Remark)

        val containerGenset2 = dialogView.findViewById<LinearLayout>(R.id.containerGenset2)
        val tvGenset2Merk = dialogView.findViewById<TextView>(R.id.tvGenset2Merk)
        val tvGenset2Cap = dialogView.findViewById<TextView>(R.id.tvGenset2Cap)
        val tvGenset2Status = dialogView.findViewById<TextView>(R.id.tvGenset2Status)
        val tvGenset2Remark = dialogView.findViewById<TextView>(R.id.tvGenset2Remark)

        // Rectifier Container
        val containerRecti = dialogView.findViewById<LinearLayout>(R.id.containerDetailRectifiers)

        // Photos & Actions
        val tvPhotoHeader = dialogView.findViewById<TextView>(R.id.tvDetailPhotoHeader)
        val containerPhotos = dialogView.findViewById<LinearLayout>(R.id.containerDetailPhotos)
        val tvEmptyPhotos = dialogView.findViewById<TextView>(R.id.tvEmptyDetailPhotos)
        val btnGoToEdit = dialogView.findViewById<MaterialButton>(R.id.btnDialogGoToEdit)

        tvTitle.text = siteId
        tvSubtitle.visibility = View.GONE

        pbLoading.visibility = View.VISIBLE
        scrollContent.visibility = View.GONE

        btnClose.setOnClickListener { dialog.dismiss() }
        btnGoToEdit.setOnClickListener {
            dialog.dismiss()
            navigateToEditDataActivity(obj)
        }

        fun formatReadableDate(rawDateStr: String): String {
            val trimmed = rawDateStr.trim()
            if (trimmed.isEmpty() || trimmed == "-") return "-"
            if (trimmed.matches(Regex("^\\d{10,13}$"))) {
                try {
                    val epoch = trimmed.toLong()
                    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                    return sdf.format(Date(epoch))
                } catch (_: Exception) {}
            }
            return trimmed
        }

        fun bindClassBadge(badgeView: TextView, classVal: String) {
            val cUpper = classVal.uppercase(Locale.US).trim()
            badgeView.text = if (classVal != "-") classVal else "Non-Class"
            when {
                cUpper.contains("PLATINUM") -> {
                    badgeView.setBackgroundResource(R.drawable.bg_badge_platinum)
                    badgeView.setTextColor(Color.parseColor("#6D28D9"))
                }
                cUpper.contains("GOLD") -> {
                    badgeView.setBackgroundResource(R.drawable.bg_badge_gold)
                    badgeView.setTextColor(Color.parseColor("#B45309"))
                }
                cUpper.contains("SILVER") -> {
                    badgeView.setBackgroundResource(R.drawable.bg_badge_silver)
                    badgeView.setTextColor(Color.parseColor("#334155"))
                }
                cUpper.contains("BRONZE") -> {
                    badgeView.setBackgroundResource(R.drawable.bg_badge_bronze)
                    badgeView.setTextColor(Color.parseColor("#C2410C"))
                }
                else -> {
                    badgeView.setBackgroundResource(R.drawable.bg_badge)
                    badgeView.setTextColor(ContextCompat.getColor(this@MasterSiteActivity, R.color.brand_primary))
                }
            }
        }

        fun bindAlarmBadge(badgeView: TextView, valueStr: String, isEngRun: Boolean = false) {
            val vUpper = valueStr.uppercase(Locale.US).trim()
            if (valueStr == "-" || valueStr.isEmpty()) {
                badgeView.text = "-"
                badgeView.setBackgroundResource(R.drawable.bg_badge_neutral)
                badgeView.setTextColor(Color.parseColor("#475569"))
                return
            }

            when {
                vUpper == "RUNNING" || (isEngRun && (vUpper == "ON" || vUpper == "1")) -> {
                    badgeView.text = "RUNNING"
                    badgeView.setBackgroundResource(R.drawable.bg_badge_warning)
                    badgeView.setTextColor(Color.parseColor("#B45309"))
                }
                vUpper == "OK" || vUpper == "NORMAL" || vUpper == "BAGUS" || vUpper == "AUTO" || vUpper == "AKTIF" || vUpper == "ACTIVE" -> {
                    badgeView.text = if (vUpper == "OK") "OK" else if (vUpper == "AKTIF" || vUpper == "ACTIVE") "AKTIF" else "NORMAL"
                    badgeView.setBackgroundResource(R.drawable.bg_badge_success)
                    badgeView.setTextColor(Color.parseColor("#006837"))
                }
                vUpper == "NOK" || vUpper == "OFF" || vUpper == "0" || vUpper.contains("ALARM") || vUpper.contains("FAIL") || vUpper == "TRUE" || vUpper == "YES" || vUpper == "ADA" || vUpper == "RUSAK" -> {
                    badgeView.text = "NOK"
                    badgeView.setBackgroundResource(R.drawable.bg_badge_error)
                    badgeView.setTextColor(Color.parseColor("#DC2626"))
                }
                else -> {
                    badgeView.text = valueStr.uppercase(Locale.US)
                    badgeView.setBackgroundResource(R.drawable.bg_badge_neutral)
                    badgeView.setTextColor(Color.parseColor("#475569"))
                }
            }
        }

        val url = "$urlSheet?action=get_detail&site_id=$siteId"
        val queue = VolleyHelper.getRequestQueue(this)
        val request = StringRequest(
            Request.Method.GET, url,
            { response ->
                pbLoading.visibility = View.GONE
                scrollContent.visibility = View.VISIBLE
                try {
                    val json = JSONObject(response)
                    if (json.optString("status") == "success") {
                        val data = json.getJSONObject("data")

                        // 1. IDENTITAS SITE
                        val siteNameVal = optVal(data, "site_name", "nama_site", "siteName")
                        val endSiteVal = optVal(data, "end_site", "endSite", "endSiteName")
                        val classVal = optVal(data, "class_sem2_2025", "class_site", "site_class", "siteClass", "class")

                        val rawUpdated = optVal(
                            data,
                            "updated_at", "last_update", "tgl_update"
                        )
                        val updatedVal = if (rawUpdated != "-") rawUpdated else "-"

                        val rawCreated = optVal(
                            data,
                            "created_at", "tanggal_buat", "created_date", "tgl_buat", "waktu_input", "tanggal_input", "created", "tgl_dibuat"
                        )
                        val createdVal = if (rawCreated != "-") rawCreated else "-"

                        tvTitle.text = siteId
                        tvSubtitle.visibility = View.VISIBLE
                        tvSubtitle.text = siteNameVal

                        tvSiteId.text = siteId
                        tvSiteName.text = siteNameVal
                        tvEndSite.text = endSiteVal
                        bindClassBadge(tvClass, classVal)
                        tvCreatedDate.text = formatReadableDate(createdVal)
                        tvUpdatedDate.text = formatReadableDate(updatedVal)

                        // 2. DATA PLN & KELISTRIKAN
                        val powerVal = optVal(data, "power", "sumber_power", "status_power")
                        val idPelVal = optVal(data, "id_pelanggan", "idPelanggan", "idPel")
                        val mcbVal = optVal(data, "mcb_kwh", "mcbKwh", "mcb")
                        val dayaVal = optVal(data, "daya", "daya_pln")
                        val rVVal = optVal(data, "v_r", "r_v", "rV", "tegangan_r")
                        val sVVal = optVal(data, "v_s", "s_v", "sV", "tegangan_s")
                        val tVVal = optVal(data, "v_t", "t_v", "tV", "tegangan_t")
                        val rAVal = optVal(data, "i_r", "r_a", "rA", "arus_r")
                        val sAVal = optVal(data, "i_s", "s_a", "sA", "arus_s")
                        val tAVal = optVal(data, "i_t", "t_a", "tA", "arus_t")

                        tvPower.text = powerVal
                        tvIdPelanggan.text = idPelVal
                        tvMcb.text = mcbVal
                        tvDaya.text = dayaVal

                        tvTeganganR.text = if (rVVal != "-") "R: $rVVal V" else "-"
                        tvTeganganS.text = if (sVVal != "-") "S: $sVVal V" else "-"
                        tvTeganganT.text = if (tVVal != "-") "T: $tVVal V" else "-"

                        tvArusR.text = if (rAVal != "-") "R: $rAVal A" else "-"
                        tvArusS.text = if (sAVal != "-") "S: $sAVal A" else "-"
                        tvArusT.text = if (tAVal != "-") "T: $tAVal A" else "-"

                        // 3. STATUS ALARM EAS
                        val mainsFailVal = optVal(data, "mains_fail", "mainsFail")
                        val rectyFailVal = optVal(data, "recti_fail", "rectyFail", "rectifier_fail")
                        val stolenVal = optVal(data, "stolen", "alarm_stolen", "theft")
                        val lowBattVal = optVal(data, "low_batt", "lowBatt", "low_battery")
                        val engRunVal = optVal(data, "eng_run", "engRun", "engine_running")

                        bindAlarmBadge(badgeMainsFail, mainsFailVal)
                        bindAlarmBadge(badgeRectiFail, rectyFailVal)
                        bindAlarmBadge(badgeStolen, stolenVal)
                        bindAlarmBadge(badgeLowBatt, lowBattVal)
                        bindAlarmBadge(badgeEngRun, engRunVal, isEngRun = true)

                        // 4. GENSET 1 & 2
                        val merkG1 = optVal(data, "merk_genset_1", "merkGenset1", "merk_genset")
                        val capG1 = optVal(data, "capacity_genset_1", "capacityGenset1", "kapasitas_genset")
                        val statG1 = optVal(data, "status_genset_1", "statusGenset1", "status_genset")
                        val remG1 = optVal(data, "remark_genset_1", "remarkGenset1", "remark_genset")

                        val merkG2 = optVal(data, "merk_genset_2", "merkGenset2")
                        val capG2 = optVal(data, "capacity_genset_2", "capacityGenset2")
                        val statG2 = optVal(data, "status_genset_2", "statusGenset2")
                        val remG2 = optVal(data, "remark_genset_2", "remarkGenset2")

                        val hasG1 = (merkG1 != "-" || capG1 != "-" || statG1 != "-")
                        val hasG2 = (merkG2 != "-" || capG2 != "-" || statG2 != "-")

                        if (hasG1 || hasG2) {
                            cardGenset.visibility = View.VISIBLE
                            if (hasG1) {
                                containerGenset1.visibility = View.VISIBLE
                                tvGenset1Merk.text = merkG1
                                tvGenset1Cap.text = capG1
                                tvGenset1Status.text = statG1
                                tvGenset1Remark.text = remG1
                            } else {
                                containerGenset1.visibility = View.GONE
                            }

                            if (hasG2) {
                                containerGenset2.visibility = View.VISIBLE
                                tvGenset2Merk.text = merkG2
                                tvGenset2Cap.text = capG2
                                tvGenset2Status.text = statG2
                                tvGenset2Remark.text = remG2
                            } else {
                                containerGenset2.visibility = View.GONE
                            }
                        } else {
                            cardGenset.visibility = View.GONE
                        }

                        // 5. RECTIFIERS 1 s/d 7 (Render structured item views)
                        containerRecti.removeAllViews()
                        var rectiCount = 0
                        for (i in 1..7) {
                            val type = optVal(data, "type_rectifier_$i", "typeRectifier$i", "typeRectifier")
                            val status = optVal(data, "status_rectifier_$i", "statusRectifier$i", "statusRectifier")
                            val modul = optVal(data, "jumlah_modul_$i", "jumlahModul$i", "jumlahModul")
                            val modulRusak = optVal(data, "jumlah_modul_rusak_$i", "jumlahModulRusak$i")
                            val jenisBatt = optVal(data, "jenis_baterai_$i", "jenisBaterai$i", "jenisBaterai")
                            val merkBatt = optVal(data, "merk_baterai_$i", "merkBaterai$i", "merkBaterai")

                            val jmlBatt = data.optString(if (i == 1) "jumlah_battery_p" else "jumlah_battery_p_$i", "")
                                .ifBlank { data.optString("jumlah_battery_p_$i", "") }
                                .ifBlank { data.optString("jumlah_battery_$i", "") }
                                .ifBlank { data.optString("jumlahBatteryP$i", "") }
                                .ifBlank { data.optString("jumlahBattery$i", "") }
                                .trim().ifEmpty { "-" }

                            val balting = data.optString("battery_recti_$i", "")
                                .ifBlank { data.optString("status_balting_$i", "") }
                                .ifBlank { data.optString("balting_$i", "") }
                                .ifBlank { data.optString("batteryRecti$i", "") }
                                .trim().ifEmpty { "-" }

                            val mcbBatt = data.optString("mcb_battery_recti_$i", "")
                                .ifBlank { data.optString("mcb_battery_$i", "") }
                                .ifBlank { data.optString("mcbBatteryRecti$i", "") }
                                .trim().ifEmpty { "-" }

                            val bankNotAktif = data.optString("jumlah_battery_not_aktif_$i", "")
                                .ifBlank { data.optString("jumlah_bank_not_aktif_$i", "") }
                                .ifBlank { if (i == 1) data.optString("jumlah_battery_not_aktif_1", data.optString("jumlah_bank_not_aktif_1", "")) else "" }
                                .ifBlank { data.optString("jumlahBankNotAktif$i", "") }
                                .trim().ifEmpty { "-" }

                            val backupTime = optVal(data, "backup_time_$i", "backupTime$i")
                            val busV = optVal(data, "bus_voltage_$i", "busVoltage$i", "tegangan_float_$i")
                            val loadA = optVal(data, "load_a_$i", "loadA$i", "arus_recti_$i")
                            val perangkat = optVal(data, "perangkat_terhubung_$i", "perangkatTerhubung$i")
                            val arester = optVal(data, "kondisi_arester_$i", "kondisiArester$i")
                            val remark = optVal(data, "remark_$i", "remark$i", "catatan_$i")

                            if (type != "-" || status != "-" || busV != "-" || loadA != "-" || merkBatt != "-" || modul != "-" || jmlBatt != "-" || bankNotAktif != "-") {
                                rectiCount++
                                val rectiView = layoutInflater.inflate(R.layout.item_master_site_detail_rectifier, containerRecti, false)

                                val layoutRectiHeader = rectiView.findViewById<LinearLayout>(R.id.layoutRectiHeader)
                                val tvRectiHeaderTitle = rectiView.findViewById<TextView>(R.id.tvRectiHeaderTitle)
                                val tvRectiStatusBadge = rectiView.findViewById<TextView>(R.id.tvRectiStatusBadge)
                                val tvRectiChevron = rectiView.findViewById<TextView>(R.id.tvRectiChevron)
                                val layoutRectiContentDetail = rectiView.findViewById<LinearLayout>(R.id.layoutRectiContentDetail)

                                val tvRectiType = rectiView.findViewById<TextView>(R.id.tvRectiType)
                                val tvRectiStatusText = rectiView.findViewById<TextView>(R.id.tvRectiStatusText)
                                val tvRectiModul = rectiView.findViewById<TextView>(R.id.tvRectiModul)
                                val tvRectiModulRusak = rectiView.findViewById<TextView>(R.id.tvRectiModulRusak)
                                val tvRectiBusVoltage = rectiView.findViewById<TextView>(R.id.tvRectiBusVoltage)
                                val tvRectiLoadA = rectiView.findViewById<TextView>(R.id.tvRectiLoadA)
                                val tvRectiMerkBatt = rectiView.findViewById<TextView>(R.id.tvRectiMerkBatt)
                                val tvRectiJenisBatt = rectiView.findViewById<TextView>(R.id.tvRectiJenisBatt)
                                val tvRectiJmlBatt = rectiView.findViewById<TextView>(R.id.tvRectiJmlBatt)
                                val tvRectiBattNotAktif = rectiView.findViewById<TextView>(R.id.tvRectiBattNotAktif)
                                val tvRectiStatusBalting = rectiView.findViewById<TextView>(R.id.tvRectiStatusBalting)
                                val tvRectiMcbBatt = rectiView.findViewById<TextView>(R.id.tvRectiMcbBatt)
                                val tvRectiBackupTime = rectiView.findViewById<TextView>(R.id.tvRectiBackupTime)
                                val tvRectiKondisiArester = rectiView.findViewById<TextView>(R.id.tvRectiKondisiArester)
                                val tvRectiPerangkat = rectiView.findViewById<TextView>(R.id.tvRectiPerangkat)
                                val layoutRectiRemark = rectiView.findViewById<LinearLayout>(R.id.layoutRectiRemark)
                                val tvRectiRemark = rectiView.findViewById<TextView>(R.id.tvRectiRemark)

                                tvRectiHeaderTitle.text = "Rectifier #$i"
                                val statusClean = if (status != "-") status else "Aktif"
                                bindAlarmBadge(tvRectiStatusBadge, statusClean)

                                tvRectiType.text = type
                                tvRectiStatusText.text = statusClean
                                tvRectiModul.text = if (modul != "-") "$modul Modul" else "-"
                                tvRectiModulRusak.text = modulRusak
                                tvRectiBusVoltage.text = if (busV != "-") "$busV V" else "-"
                                tvRectiLoadA.text = if (loadA != "-") "$loadA A" else "-"

                                tvRectiMerkBatt.text = merkBatt
                                tvRectiJenisBatt.text = jenisBatt
                                tvRectiJmlBatt.text = jmlBatt
                                tvRectiBattNotAktif.text = bankNotAktif
                                tvRectiStatusBalting.text = balting
                                tvRectiMcbBatt.text = mcbBatt
                                tvRectiBackupTime.text = backupTime
                                tvRectiKondisiArester.text = arester
                                tvRectiPerangkat.text = perangkat

                                // Expandable state: Rectifier #1 (or first item) is expanded, others collapsed
                                val isFirstItem = (rectiCount == 1)
                                layoutRectiContentDetail.visibility = if (isFirstItem) View.VISIBLE else View.GONE
                                tvRectiChevron.rotation = if (isFirstItem) 180f else 0f

                                layoutRectiHeader.setOnClickListener {
                                    TransitionManager.beginDelayedTransition(containerRecti)
                                    val isExpanded = (layoutRectiContentDetail.visibility == View.VISIBLE)
                                    if (isExpanded) {
                                        layoutRectiContentDetail.visibility = View.GONE
                                        tvRectiChevron.animate().rotation(0f).setDuration(200).start()
                                    } else {
                                        layoutRectiContentDetail.visibility = View.VISIBLE
                                        tvRectiChevron.animate().rotation(180f).setDuration(200).start()
                                    }
                                }

                                layoutRectiRemark.visibility = View.VISIBLE
                                tvRectiRemark.text = if (remark.isNotBlank()) remark else "-"

                                containerRecti.addView(rectiView)
                            }
                        }
                        if (rectiCount == 0) {
                            val tvEmptyR = TextView(this@MasterSiteActivity).apply {
                                textSize = 13f
                                setTextColor(ContextCompat.getColor(this@MasterSiteActivity, R.color.text_secondary))
                                text = "Tidak ada data rectifier terdaftar."
                            }
                            containerRecti.addView(tvEmptyR)
                        }

                        val photos = mutableListOf<String>()

                        // 1. Try parsing photo_urls (JSON Array String)
                        val rawPhotoUrls = data.optString("photo_urls", "")
                        if (rawPhotoUrls.isNotBlank() && rawPhotoUrls != "[]") {
                            try {
                                val jsonArr = JSONArray(rawPhotoUrls)
                                for (pIdx in 0 until jsonArr.length()) {
                                    val u = jsonArr.optString(pIdx, "").trim()
                                    if (u.isNotEmpty() && u != "-" && u != "null") {
                                        photos.add(u)
                                    }
                                }
                            } catch (_: Exception) {}
                        }

                        // 2. Fallback to image_url_1..10, foto_1..10, photo_1..10
                        if (photos.isEmpty()) {
                            for (pIdx in 1..10) {
                                val u = optVal(data, "image_url_$pIdx", "foto_$pIdx", "photo_$pIdx", "photo_url_$pIdx")
                                if (u != "-") {
                                    photos.add(u)
                                }
                            }
                        }

                        tvPhotoHeader.text = "FOTO DOKUMENTASI (${photos.size}/10)"

                        containerPhotos.removeAllViews()
                        if (photos.isEmpty()) {
                            tvEmptyPhotos.visibility = View.VISIBLE
                        } else {
                            tvEmptyPhotos.visibility = View.GONE
                            val density = resources.displayMetrics.density

                            photos.forEachIndexed { photoIndex, photoUrl ->
                                val cardPhoto = MaterialCardView(this@MasterSiteActivity).apply {
                                    radius = 12 * density
                                    cardElevation = 2 * density
                                    strokeWidth = (1 * density).toInt()
                                    strokeColor = ContextCompat.getColor(this@MasterSiteActivity, R.color.divider)
                                    layoutParams = LinearLayout.LayoutParams(
                                        (100 * density).toInt(), (100 * density).toInt()
                                    ).apply {
                                        marginEnd = (10 * density).toInt()
                                    }
                                    setOnClickListener {
                                        showLogPhotoViewer(photos, photoIndex)
                                    }
                                }

                                val iv = ImageView(this@MasterSiteActivity).apply {
                                    layoutParams = FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
                                    )
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                }

                                if (photoUrl.startsWith("http")) {
                                    val fileIdMatch = Regex("/d/([a-zA-Z0-9_-]+)").find(photoUrl)
                                        ?: Regex("[?&]id=([a-zA-Z0-9_-]+)").find(photoUrl)
                                    val directUrl = if (fileIdMatch != null) {
                                        "https://drive.google.com/uc?export=view&id=${fileIdMatch.groupValues[1]}"
                                    } else {
                                        photoUrl
                                    }

                                    val progressSpinner = CircularProgressDrawable(this@MasterSiteActivity).apply {
                                        strokeWidth = 5f
                                        centerRadius = 24f
                                        setColorSchemeColors(ContextCompat.getColor(this@MasterSiteActivity, R.color.brand_primary))
                                        start()
                                    }

                                    Glide.with(this@MasterSiteActivity)
                                        .load(directUrl)
                                        .placeholder(progressSpinner)
                                        .error(android.R.drawable.ic_menu_report_image)
                                        .into(iv)
                                } else {
                                    try {
                                        val uri = Uri.parse(photoUrl)
                                        iv.setImageURI(uri)
                                    } catch (_: Exception) {
                                        iv.setImageResource(android.R.drawable.ic_menu_gallery)
                                    }
                                }

                                cardPhoto.addView(iv)
                                containerPhotos.addView(cardPhoto)
                            }
                        }

                    } else {
                        showSnackbar("Data detail site $siteId tidak ditemukan", isError = true)
                        scrollContent.visibility = View.VISIBLE
                    }
                } catch (_: Exception) {
                    showSnackbar("Gagal membaca detail data site", isError = true)
                    scrollContent.visibility = View.VISIBLE
                }
            },
            {
                pbLoading.visibility = View.GONE
                scrollContent.visibility = View.VISIBLE
                showSnackbar("Koneksi terputus saat membaca detail site", isError = true)
            }
        )

        VolleyHelper.apply60sTimeout(request)
        queue.add(request)

        dialog.show()
    }

    private fun showLogPhotoViewer(photos: List<String>, initialIndex: Int) {
        if (initialIndex !in photos.indices) return

        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.BLACK
            navigationBarColor = Color.BLACK
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_gallery_viewer, null)
        dialog.setContentView(dialogView)

        val vpGallery = dialogView.findViewById<ViewPager2>(R.id.vpGallery)
        val tvGalleryCount = dialogView.findViewById<TextView>(R.id.tvGalleryCount)
        val btnCloseGallery = dialogView.findViewById<MaterialButton>(R.id.btnCloseGallery)
        val btnEditGallery = dialogView.findViewById<MaterialButton>(R.id.btnEditGallery)
        val btnDeleteGallery = dialogView.findViewById<MaterialButton>(R.id.btnDeleteGallery)

        btnEditGallery.visibility = View.GONE
        btnDeleteGallery.visibility = View.GONE

        fun updateCountText(pos: Int) {
            if (photos.isNotEmpty() && pos in photos.indices) {
                tvGalleryCount.text = "Foto ${pos + 1} dari ${photos.size}"
            }
        }

        val adapter = GalleryAdapter(
            items = photos,
            onZoomStateChanged = { isZoomed ->
                vpGallery.isUserInputEnabled = !isZoomed
            }
        )

        vpGallery.adapter = adapter
        vpGallery.setCurrentItem(initialIndex, false)
        updateCountText(initialIndex)

        vpGallery.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updateCountText(position)
            }
        })

        btnCloseGallery.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun navigateToEditDataActivity(obj: JSONObject) {
        val siteId = obj.optString("site_id").ifEmpty { obj.optString("id_site") }
        if (siteId.isEmpty()) {
            showSnackbar("ID Site tidak valid", isError = true)
            return
        }
        val intent = Intent(this, EditDataActivity::class.java).apply {
            putExtra("site_id", siteId)
            putExtra("id_site", siteId)
        }
        startActivity(intent)
    }

    private fun showDeleteMasterSiteDialog(obj: JSONObject) {
        val dialog = Dialog(this, R.style.DialogEditTheme)
        val view = layoutInflater.inflate(R.layout.dialog_delete_master_reason, null)
        dialog.setContentView(view)

        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = ContextCompat.getColor(this@MasterSiteActivity, R.color.brand_primary_dark)
        }

        val tvTitle = view.findViewById<TextView>(R.id.tvDeleteTitle)
        val etReason = view.findViewById<TextInputEditText>(R.id.etDeleteReason)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btnCancelDeleteReason)
        val btnConfirm = view.findViewById<MaterialButton>(R.id.btnConfirmDeleteReason)

        val siteId = obj.optString("site_id").ifEmpty { obj.optString("id_site") }
        tvTitle.text = "Hapus Master Site #$siteId?"

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            val reason = etReason.text.toString().trim()
            if (reason.isEmpty()) {
                showSnackbar("Alasan penghapusan wajib diisi", isError = true)
                return@setOnClickListener
            }

            dialog.dismiss()
            submitMasterSiteApi(
                action = "delete_master_site",
                siteId = siteId,
                siteName = "",
                region = "",
                daya = "",
                genset = "",
                recti = "",
                batt = "",
                reason = reason
            )
        }

        dialog.show()
    }

    private fun submitMasterSiteApi(
        action: String,
        siteId: String,
        siteName: String,
        region: String,
        daya: String,
        genset: String,
        recti: String,
        batt: String,
        reason: String
    ) {
        binding.pbMasterLoading.visibility = View.VISIBLE

        val username = SessionHelper.getUsername(this)
        val name = SessionHelper.getName(this)
        val role = SessionHelper.getRole(this)

        val requestUrl = "$urlSheet?action=$action&site_id=$siteId&site_name=$siteName&username=$username&role=$role"

        val queue = VolleyHelper.getRequestQueue(this)
        val request = object : StringRequest(
            Method.POST, requestUrl,
            { response ->
                try {
                    val json = JSONObject(response)
                    if (json.optString("status") == "success") {
                        showSnackbar("Berhasil memproses master site #$siteId")
                        loadMasterSiteData(isManualRefresh = true)
                    } else {
                        binding.pbMasterLoading.visibility = View.GONE
                        showSnackbar("Gagal: ${json.optString("message")}", isError = true)
                    }
                } catch (_: Exception) {
                    binding.pbMasterLoading.visibility = View.GONE
                    showSnackbar("Gagal membaca respon server", isError = true)
                }
            },
            {
                binding.pbMasterLoading.visibility = View.GONE
                showSnackbar("Koneksi bermasalah saat mengirim data master site", isError = true)
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                val headers = HashMap<String, String>()
                headers["Connection"] = "close"
                return headers
            }

            override fun getBodyContentType(): String {
                return "application/x-www-form-urlencoded; charset=utf-8"
            }

            override fun getParamsEncoding(): String {
                return "UTF-8"
            }

            override fun getParams(): MutableMap<String, String> {
                val params = HashMap<String, String>()
                params["action"] = action
                params["site_id"] = siteId
                params["site_name"] = siteName
                params["region"] = region
                params["daya"] = daya
                params["merk_genset"] = genset
                params["merk_rectifier"] = recti
                params["merk_baterai"] = batt
                params["reason"] = reason
                params["username"] = username
                params["user_name"] = name
                params["role"] = role
                return params
            }
        }

        VolleyHelper.apply60sTimeout(request)
        queue.add(request)
    }

    private fun optVal(data: JSONObject, vararg keys: String): String {
        // 1. Direct match check
        for (k in keys) {
            if (data.has(k)) {
                val v = data.optString(k).trim()
                if (v.isNotEmpty() && v != "-" && v != "N/A" && v != "null") {
                    return v
                }
            }
        }
        // 2. Case-insensitive & normalized match check across all JSON keys
        val normalizedRequested = keys.map { it.lowercase(Locale.US).replace("_", "").replace(" ", "").replace("-", "") }
        val iterator = data.keys()
        while (iterator.hasNext()) {
            val jsonKey = iterator.next()
            val normKey = jsonKey.lowercase(Locale.US).replace("_", "").replace(" ", "").replace("-", "")
            if (normalizedRequested.contains(normKey)) {
                val v = data.optString(jsonKey).trim()
                if (v.isNotEmpty() && v != "-" && v != "N/A" && v != "null") {
                    return v
                }
            }
        }
        return "-"
    }

    private fun showSnackbar(message: String, isError: Boolean = false) {
        val snackbar = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
        val color = if (isError) ContextCompat.getColor(this, R.color.error) else ContextCompat.getColor(this, R.color.success)
        snackbar.view.setBackgroundColor(color)
        snackbar.show()
    }
}

class MasterPageAdapter(
    private var totalPages: Int,
    private var filteredList: List<JSONObject>,
    private val itemsPerPage: Int,
    private val isAdmin: Boolean,
    private val onItemClick: (JSONObject) -> Unit,
    private val onEditClick: (JSONObject) -> Unit,
    private val onDeleteClick: (JSONObject) -> Unit
) : RecyclerView.Adapter<MasterPageAdapter.MasterPageViewHolder>() {

    fun updateData(newTotalPages: Int, newList: List<JSONObject>) {
        totalPages = newTotalPages
        filteredList = newList.toList()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MasterPageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_master_page, parent, false)
        return MasterPageViewHolder(view)
    }

    override fun onBindViewHolder(holder: MasterPageViewHolder, position: Int) {
        val startIndex = position * itemsPerPage
        val endIndex = minOf(startIndex + itemsPerPage, filteredList.size)
        val pageItems = if (startIndex < filteredList.size) filteredList.subList(startIndex, endIndex) else emptyList()
        holder.bind(pageItems, isAdmin, onItemClick, onEditClick, onDeleteClick)
    }

    override fun getItemCount(): Int = totalPages

    class MasterPageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val rvPageItems: RecyclerView = itemView.findViewById(R.id.rvMasterPageItems)

        fun bind(
            items: List<JSONObject>,
            isAdmin: Boolean,
            onItemClick: (JSONObject) -> Unit,
            onEditClick: (JSONObject) -> Unit,
            onDeleteClick: (JSONObject) -> Unit
        ) {
            rvPageItems.layoutManager = LinearLayoutManager(itemView.context)
            rvPageItems.adapter = MasterSiteAdapter(items, isAdmin, onItemClick, onEditClick, onDeleteClick)
        }
    }
}
