package com.example.zaman_apps.utils

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.zaman_apps.R
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.*

class OutboxAdapter(
    private var items: List<Outbox.Item>,
    private val onSendSingle: (Outbox.Item) -> Unit,
    private val onDeleteSingle: (Outbox.Item) -> Unit
) : RecyclerView.Adapter<OutboxAdapter.OutboxViewHolder>() {

    fun updateItems(newItems: List<Outbox.Item>) {
        items = newItems.toList()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OutboxViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_outbox, parent, false)
        return OutboxViewHolder(view)
    }

    override fun onBindViewHolder(holder: OutboxViewHolder, position: Int) {
        holder.bind(items[position], onSendSingle, onDeleteSingle)
    }

    override fun getItemCount(): Int = items.size

    class OutboxViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvSiteId: TextView = itemView.findViewById(R.id.tvOutboxSiteId)
        private val tvBadgeType: TextView = itemView.findViewById(R.id.tvOutboxTypeBadge)
        private val tvSiteName: TextView = itemView.findViewById(R.id.tvOutboxSiteName)
        private val tvTime: TextView = itemView.findViewById(R.id.tvOutboxTime)
        private val tvStatus: TextView = itemView.findViewById(R.id.tvOutboxStatus)
        private val btnSend: MaterialButton = itemView.findViewById(R.id.btnOutboxSendSingle)
        private val btnDelete: MaterialButton = itemView.findViewById(R.id.btnOutboxDeleteSingle)

        private fun formatTime(epochMs: Long): String {
            return try {
                val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm 'WIB'", Locale.getDefault())
                sdf.format(Date(epochMs))
            } catch (_: Exception) {
                "-"
            }
        }

        fun bind(
            item: Outbox.Item,
            onSendSingle: (Outbox.Item) -> Unit,
            onDeleteSingle: (Outbox.Item) -> Unit
        ) {
            tvSiteId.text = item.siteId

            val isInput = item.jenis.lowercase(Locale.US) == "input"
            if (isInput) {
                tvBadgeType.text = "INPUT BARU"
                tvBadgeType.setBackgroundResource(R.drawable.bg_badge_success)
                tvBadgeType.setTextColor(Color.parseColor("#006837"))
            } else {
                tvBadgeType.text = "UPDATE DATA"
                tvBadgeType.setBackgroundResource(R.drawable.bg_stat_item)
                tvBadgeType.setTextColor(ContextCompat.getColor(itemView.context, R.color.brand_primary))
            }

            // Load site name from data file if available
            val params = Outbox.muatParams(itemView.context, item)
            val siteName = params?.get("site_name")?.ifEmpty { item.siteId } ?: item.siteId
            tvSiteName.text = siteName

            tvTime.text = "Disimpan: ${formatTime(item.createdAt)}"

            val attempts = item.attempts
            if (attempts > 0) {
                tvStatus.text = "Status: Mencoba kirim ($attempts x gagal)"
                tvStatus.setTextColor(Color.parseColor("#B45309"))
            } else {
                tvStatus.text = "Status: Menunggu Sinyal / Kirim Manual"
                tvStatus.setTextColor(ContextCompat.getColor(itemView.context, R.color.brand_primary))
            }

            btnSend.setOnClickListener { onSendSingle(item) }
            btnDelete.setOnClickListener { onDeleteSingle(item) }
        }
    }
}
