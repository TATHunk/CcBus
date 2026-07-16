package com.example.ccbus

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class BusStopAdapter(
    private val stopList: List<BusStopItem>,
    private val onItemClick: (BusStopItem) -> Unit
) : RecyclerView.Adapter<BusStopAdapter.BusStopViewHolder>() {

    class BusStopViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val txtStopName: TextView = itemView.findViewById(R.id.txtStopName)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BusStopViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bus_stop, parent, false)
        return BusStopViewHolder(view)
    }

    override fun onBindViewHolder(holder: BusStopViewHolder, position: Int) {
        val item = stopList[position]
        holder.txtStopName.text = "${item.seq}. ${item.stopName}"

        holder.itemView.setOnClickListener {
            onItemClick(item)
        }
    }

    override fun getItemCount(): Int = stopList.size
}