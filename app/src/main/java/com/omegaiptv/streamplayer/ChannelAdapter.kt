package com.omegaiptv.streamplayer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ChannelAdapter(
    private var items: List<ChannelItem>,
    private var selectedIndex: Int,
    private val onSelect: (Int) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.ChannelViewHolder>() {

    class ChannelViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvBadge: TextView = view.findViewById(R.id.tvChannelBadge)
        val tvSub: TextView = view.findViewById(R.id.tvChannelSub)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelViewHolder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_channel_card, parent, false)
        return ChannelViewHolder(v)
    }

    override fun onBindViewHolder(holder: ChannelViewHolder, position: Int) {
        val ch = items[position]
        holder.tvBadge.text = ch.badge
        val favPrefix = if (ch.isFavorite) "♥ " else ""
        holder.tvSub.text = "$favPrefix${ch.quality}"
        holder.itemView.isSelected = (position == selectedIndex)
        holder.itemView.setOnClickListener {
            selectedIndex = position
            notifyDataSetChanged()
            onSelect(position)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newList: List<ChannelItem>, newIdx: Int) {
        items = newList
        selectedIndex = newIdx
        notifyDataSetChanged()
    }
}
