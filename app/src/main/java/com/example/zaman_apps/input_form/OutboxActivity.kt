package com.example.zaman_apps.input_form

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.zaman_apps.R
import com.example.zaman_apps.databinding.ActivityOutboxBinding
import com.example.zaman_apps.utils.AppLog
import com.example.zaman_apps.utils.Outbox
import com.example.zaman_apps.utils.OutboxAdapter
import com.example.zaman_apps.utils.OutboxWorker
import com.google.android.material.snackbar.Snackbar
import java.util.Locale

class OutboxActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOutboxBinding
    private var adapter: OutboxAdapter? = null
    private var outboxList = mutableListOf<Outbox.Item>()
    private var isSyncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOutboxBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupRecyclerView()
        setupListeners()

        refreshData()
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    private fun setupToolbar() {
        binding.toolbarOutbox.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupRecyclerView() {
        binding.rvOutboxList.layoutManager = LinearLayoutManager(this)
        adapter = OutboxAdapter(
            items = outboxList,
            onSendSingle = { item -> handleSendSingle(item) },
            onDeleteSingle = { item -> handleDeleteSingle(item) }
        )
        binding.rvOutboxList.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnSyncAllOutbox.setOnClickListener {
            handleSyncAll()
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } else {
            @Suppress("DEPRECATION")
            val networkInfo = cm.activeNetworkInfo
            @Suppress("DEPRECATION")
            networkInfo != null && networkInfo.isConnected
        }
    }

    private fun refreshData() {
        Outbox.serahkanYatim(this)

        val isOnline = isNetworkAvailable()
        if (isOnline) {
            binding.layoutNetworkBanner.setBackgroundColor(ContextCompat.getColor(this, R.color.brand_primary_dark))
            binding.tvNetworkStatus.text = "Terhubung ke Internet (Siap Sinkronisasi)"
        } else {
            binding.layoutNetworkBanner.setBackgroundColor(ContextCompat.getColor(this, R.color.warning_soft))
            binding.tvNetworkStatus.text = "Mode Offline (Data Tersimpan Aman di HP)"
        }

        outboxList.clear()
        outboxList.addAll(Outbox.antreanSiap(this))

        if (outboxList.isEmpty()) {
            binding.tvTotalOutboxCount.text = "0 Laporan Menunggu Pengiriman"
            binding.btnSyncAllOutbox.visibility = View.GONE
            binding.layoutOutboxEmpty.visibility = View.VISIBLE
            binding.rvOutboxList.visibility = View.GONE
        } else {
            binding.tvTotalOutboxCount.text = "${outboxList.size} Laporan Menunggu Pengiriman"
            binding.btnSyncAllOutbox.visibility = View.VISIBLE
            binding.layoutOutboxEmpty.visibility = View.GONE
            binding.rvOutboxList.visibility = View.VISIBLE
        }

        adapter?.updateItems(outboxList)
    }

    private fun handleSyncAll() {
        if (isSyncing) return
        if (!isNetworkAvailable()) {
            showSnackbar("HP Anda sedang offline. Mohon aktifkan internet.", isError = true)
            return
        }

        if (outboxList.isEmpty()) {
            showSnackbar("Tidak ada laporan tertahan di memori.", isError = false)
            return
        }

        isSyncing = true
        binding.btnSyncAllOutbox.isEnabled = false
        binding.btnSyncAllOutbox.text = "Mengirim..."
        binding.pbOutboxLoading.visibility = View.VISIBLE

        OutboxWorker.jadwalkan(this)
        showSnackbar("Proses sinkronisasi dijadwalkan...", isError = false)

        binding.root.postDelayed({
            isSyncing = false
            binding.btnSyncAllOutbox.isEnabled = true
            binding.btnSyncAllOutbox.text = "Kirim Semua"
            binding.pbOutboxLoading.visibility = View.GONE
            refreshData()
        }, 3000)
    }

    private fun handleSendSingle(item: Outbox.Item) {
        if (!isNetworkAvailable()) {
            showSnackbar("HP Anda sedang offline. Mohon aktifkan internet.", isError = true)
            return
        }

        OutboxWorker.jadwalkan(this)
        showSnackbar("Mengirim laporan #${item.siteId}...", isError = false)

        binding.root.postDelayed({
            refreshData()
        }, 2000)
    }

    private fun handleDeleteSingle(item: Outbox.Item) {
        Outbox.hapus(this, item)
        showSnackbar("Laporan #${item.siteId} dihapus dari antrean.", isError = false)
        refreshData()
    }

    private fun showSnackbar(message: String, isError: Boolean = false) {
        val snackbar = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
        val color = if (isError) ContextCompat.getColor(this, R.color.error) else ContextCompat.getColor(this, R.color.success)
        snackbar.view.setBackgroundColor(color)
        snackbar.show()
    }
}
