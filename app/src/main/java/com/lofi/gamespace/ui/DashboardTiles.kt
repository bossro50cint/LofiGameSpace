package com.lofi.gamespace.ui

import android.view.LayoutInflater
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import com.lofi.gamespace.R

/** يبني بطاقات الأقسام داخل الشبكة */
object DashboardTiles {

    private class Tile(val icon: Int, val title: Int, val stage: Int)

    private val tiles = listOf(
        Tile(R.drawable.ic_speed, R.string.tile_performance, 6),
        Tile(R.drawable.ic_tools, R.string.tile_toolbox, 3),
        Tile(R.drawable.ic_sidebar, R.string.tile_sidebar, 4),
        Tile(R.drawable.ic_settings, R.string.tile_settings, 7)
    )

    fun fill(grid: GridLayout, onClick: (stage: Int) -> Unit) {
        val inflater = LayoutInflater.from(grid.context)
        val margin = grid.resources.getDimensionPixelSize(R.dimen.tile_margin)
        grid.removeAllViews()

        for (tile in tiles) {
            val view = inflater.inflate(R.layout.item_tile, grid, false)
            view.findViewById<ImageView>(R.id.tileIcon).setImageResource(tile.icon)
            view.findViewById<TextView>(R.id.tileTitle).setText(tile.title)
            view.findViewById<TextView>(R.id.tileStage).text =
                grid.context.getString(R.string.stage_badge, tile.stage)
            view.setOnClickListener { onClick(tile.stage) }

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
