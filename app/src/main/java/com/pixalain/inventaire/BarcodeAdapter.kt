package com.pixalain.inventaire

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class BarcodeAdapter(
    private val onDelete: (Int) -> Unit
) : RecyclerView.Adapter<BarcodeAdapter.BarcodeViewHolder>() {

    private val mutableItems = mutableListOf<ScannedBarcode>()
    val items: List<ScannedBarcode> get() = mutableItems

    fun add(item: ScannedBarcode) {
        mutableItems.add(0, item)
        notifyItemInserted(0)
    }

    fun removeAt(position: Int) {
        if (position in mutableItems.indices) {
            mutableItems.removeAt(position)
            notifyItemRemoved(position)
        }
    }

    fun clear() {
        val size = mutableItems.size
        mutableItems.clear()
        notifyItemRangeRemoved(0, size)
    }

    override fun getItemCount(): Int = mutableItems.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BarcodeViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_barcode, parent, false)
        return BarcodeViewHolder(view)
    }

    override fun onBindViewHolder(holder: BarcodeViewHolder, position: Int) {
        val item = mutableItems[position]
        holder.codeText.text = item.code
        holder.timeText.text = item.horodatage
        holder.deleteButton.setOnClickListener { onDelete(holder.bindingAdapterPosition) }
    }

    class BarcodeViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val codeText: TextView = view.findViewById(R.id.textCode)
        val timeText: TextView = view.findViewById(R.id.textHeure)
        val deleteButton: ImageButton = view.findViewById(R.id.buttonSupprimer)
    }
}
