package com.lofi.gamespace.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.lofi.gamespace.InstalledApp
import com.lofi.gamespace.R

/** يبني بطاقات الألعاب في الشبكة وفي صف "لُعبت مؤخرًا" */
object GameCards {

    fun fillGrid(
        grid: GridLayout,
        games: List<InstalledApp>,
        onClick: (InstalledApp) -> Unit,
        onLongClick: (InstalledApp) -> Unit
    ) {
        val margin = grid.resources.getDimensionPixelSize(R.dimen.tile_margin)
        val columns = grid.columnCount
        grid.removeAllViews()

        for (game in games) {
            val card = createCard(grid, game, onClick, onLongClick)
            val params = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            )
            params.width = 0
            params.setMargins(margin, margin, margin, margin)
            grid.addView(card, params)
        }

        // فراغات حتى لا تتمدد البطاقات إذا كان الصف الأخير ناقصًا أو عدد الألعاب قليلًا
        val empty = (columns - games.size % columns) % columns
        repeat(empty) {
            val params = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            )
            params.width = 0
            params.height = 0
            params.setMargins(margin, 0, margin, 0)
            grid.addView(View(grid.context), params)
        }
    }

    fun fillRow(
        row: LinearLayout,
        games: List<InstalledApp>,
        onClick: (InstalledApp) -> Unit,
        onLongClick: (InstalledApp) -> Unit
    ) {
        val margin = row.resources.getDimensionPixelSize(R.dimen.tile_margin)
        val width = row.resources.getDimensionPixelSize(R.dimen.recent_card_width)
        row.removeAllViews()

        for (game in games) {
            val card = createCard(row, game, onClick, onLongClick)
            val params = LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.setMargins(margin, margin, margin, margin)
            row.addView(card, params)
        }
    }

    private fun createCard(
        parent: ViewGroup,
        game: InstalledApp,
        onClick: (InstalledApp) -> Unit,
        onLongClick: (InstalledApp) -> Unit
    ): View {
        val card = LayoutInflater.from(parent.context).inflate(R.layout.item_game, parent, false)
        card.findViewById<ImageView>(R.id.gameIcon).setImageDrawable(game.icon)
        card.findViewById<TextView>(R.id.gameName).text = game.label
        card.setOnClickListener { onClick(game) }
        card.setOnLongClickListener {
            onLongClick(game)
            true
        }
        return card
    }
}
