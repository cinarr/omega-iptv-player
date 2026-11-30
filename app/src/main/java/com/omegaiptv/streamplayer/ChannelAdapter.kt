package com.omegaiptv.streamplayer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ChannelAdapter(
    private val onSelect: (ChannelItem) -> Unit,
    private val onFocus: () -> Unit
) : RecyclerView.Adapter<ChannelAdapter.ChannelViewHolder>() {

    private var items: List<ChannelItem> = emptyList()
    private var activeUrl: String? = null

    class ChannelViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val box: View = view.findViewById(R.id.cardBox)
        val ivLogo: ImageView = view.findViewById(R.id.ivLogo)
        val tvBadge: TextView = view.findViewById(R.id.tvChannelBadge)
        val tvSub: TextView = view.findViewById(R.id.tvChannelSub)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelViewHolder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_channel_card, parent, false)
        val h = ChannelViewHolder(v)
        v.setOnClickListener {
            val pos = h.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onSelect(items[pos])
        }
        // tvOS tarzı: odaklanan kart büyür
        v.setOnFocusChangeListener { view, has ->
            val s = if (has) 1.18f else if (view.isSelected) 1.08f else 1f
            view.animate().scaleX(s).scaleY(s).translationZ(if (has) 12f else 0f).setDuration(140).start()
            if (has) onFocus()
        }
        return h
    }

    override fun onBindViewHolder(holder: ChannelViewHolder, position: Int) {
        val ch = items[position]
        holder.tvBadge.text = ch.name
        holder.tvSub.text = if (ch.isFavorite) "♥ ${ch.name}" else ch.name
        LogoLoader.load(ch.logo, holder.ivLogo, holder.tvBadge)
        val active = ch.url == activeUrl
        holder.itemView.isSelected = active
        val s = if (holder.itemView.hasFocus()) 1.18f else if (active) 1.08f else 1f
        holder.itemView.scaleX = s
        holder.itemView.scaleY = s
    }

    override fun getItemCount(): Int = items.size

    fun submit(newList: List<ChannelItem>, active: String?) {
        items = newList
        activeUrl = active
        notifyDataSetChanged()
    }

    fun setActive(url: String?) {
        activeUrl = url
        notifyDataSetChanged()
    }

    fun indexOf(url: String?): Int = items.indexOfFirst { it.url == url }
}
