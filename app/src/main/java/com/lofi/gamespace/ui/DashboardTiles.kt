package com.lofi.gamespace.ui

import android.view.LayoutInflater
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import com.lofi.gamespace.R

/** بطاقة قسم في الشاشة الرئيسية */
class Tile(val icon: Int, val title: Int, val subtitle: Int, val onClick: () -> Unit)

object DashboardTiles {

    fun fill(grid: GridLayout, tiles: List<Tile>) {
        val inflater = LayoutInflater.from(grid.context)
        val margin = grid.resources.getDimensionPixelSize(R.dimen.tile_margin)
        grid.removeAllViews()

        for (tile in tiles) {
            val view = inflater.inflate(R.layout.item_tile, grid, false)
            view.findViewById<ImageView>(R.id.tileIcon).setImageResource(tile.icon)
            view.findViewById<TextView>(R.id.tileTitle).setText(tile.title)
            view.findViewById<TextView>(R.id.tileSubtitle).setText(tile.subtitle)
            view.setOnClickListener { tile.onClick() }

            // كل بطاقة تأخذ حصة متساوية من العرض
            val params = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            )
            params.width = 0
            params.setMargins(margin, margin, margin, margin)
            grid.addView(view, params)
        }
    }
}
