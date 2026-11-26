package com.example.zaman_apps.utils

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.zaman_apps.R
import com.google.android.material.button.MaterialButton
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

class MasterSiteAdapter(
    private var items: List<JSONObject>,
    private val isAdmin: Boolean,
    private val onItemClick: (JSONObject) -> Unit,
    private val onEditClick: (JSONObject) -> Unit,
    private val onDeleteClick: (JSONObject) -> Unit
) : RecyclerView.Adapter<MasterSiteAdapter.MasterSiteViewHolder>() {

    fun updateItems(newItems: List<JSONObject>) {
        items = newItems.toList()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MasterSiteViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_master_site, parent, false)
        return MasterSiteViewHolder(view)
    }

    override fun onBindViewHolder(holder: MasterSiteViewHolder, position: Int) {
        holder.bind(items[position], isAdmin, onItemClick, onEditClick, onDeleteClick)
    }

    override fun getItemCount(): Int = items.size

    class MasterSiteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvId: TextView = itemView.findViewById(R.id.tvMasterSiteId)
        private val tvName: TextView = itemView.findViewById(R.id.tvMasterSiteName)
        private val tvClassBadge: TextView = itemView.findViewById(R.id.tvMasterClassBadge)
        private val tvSpecs: TextView = itemView.findViewById(R.id.tvMasterSiteSpecs)
        private val tvLastUpdate: TextView = itemView.findViewById(R.id.tvMasterLastUpdate)
        private val tvLastUser: TextView = itemView.findViewById(R.id.tvMasterLastUser)
        private val layoutAdminActions: LinearLayout = itemView.findViewById(R.id.layoutAdminActions)
        private val btnEdit: MaterialButton = itemView.findViewById(R.id.btnEditMasterSite)
        private val btnDelete: MaterialButton = itemView.findViewById(R.id.btnDeleteMasterSite)

        private fun formatReadableDate(rawDateStr: String): String {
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

        private fun bindClassBadge(badgeView: TextView, classVal: String) {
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
                    badgeView.setBackgroundResource(R.drawable.bg_badge_neutral)
                    badgeView.setTextColor(Color.parseColor("#475569"))
                }
            }
        }

        fun bind(
            obj: JSONObject,
            isAdmin: Boolean,
            onItemClick: (JSONObject) -> Unit,
            onEditClick: (JSONObject) -> Unit,
            onDeleteClick: (JSONObject) -> Unit
        ) {
            val siteId = obj.optString("site_id").ifEmpty { obj.optString("id_site", "-") }
            val siteName = obj.optString("site_name").ifEmpty { obj.optString("nama_site", "") }

            tvId.text = siteId
            tvName.text = if (siteName.isNotEmpty() && !siteName.equals(siteId, true) && !siteName.startsWith("Site ", true)) siteName else siteId

            val siteClass = obj.optString("class_sem2_2025").ifEmpty { obj.optString("class_site", obj.optString("site_class", obj.optString("class", "-"))) }
            val endSite = obj.optString("end_site").ifEmpty { obj.optString("endSite", "-") }
            val power = obj.optString("power").ifEmpty { obj.optString("sumber_power", "-") }

            bindClassBadge(tvClassBadge, siteClass)
            tvSpecs.text = "End Site: $endSite  •  Power: $power"

            val lastUpdate = obj.optString("updated_at").ifEmpty { obj.optString("last_update", "-") }
            val formattedDate = formatReadableDate(lastUpdate)
            tvLastUpdate.text = "Terakhir Di-update: $formattedDate"

            if (isAdmin) {
                val lastUser = obj.optString("last_user").ifEmpty { obj.optString("username", "-") }
                tvLastUser.visibility = View.VISIBLE
                if (formattedDate == "-" || formattedDate.isEmpty()) {
                    tvLastUser.text = "Di-input Oleh: $lastUser"
                } else {
                    tvLastUser.text = "Di-update Oleh: $lastUser"
                }

                layoutAdminActions.visibility = View.VISIBLE
                btnDelete.visibility = View.VISIBLE
            } else {
                tvLastUser.visibility = View.GONE
                layoutAdminActions.visibility = View.VISIBLE
                btnDelete.visibility = View.GONE // User cannot delete!
            }

            itemView.setOnClickListener { onItemClick(obj) }
            btnEdit.setOnClickListener { onEditClick(obj) }
            btnDelete.setOnClickListener { onDeleteClick(obj) }
        }
    }
}
