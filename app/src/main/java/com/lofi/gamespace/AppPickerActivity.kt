package com.lofi.gamespace

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

/** اختيار الألعاب أو تطبيقات الوصول السريع من قائمة التطبيقات */
class AppPickerActivity : AppCompatActivity() {

    private lateinit var games: GameManager
    private lateinit var settings: SettingsManager
    private val background = Executors.newSingleThreadExecutor()

    private var all: List<InstalledApp> = emptyList()
    private var shown: List<InstalledApp> = emptyList()
    private var selected: Set<String> = emptySet()
    private val favoritesMode by lazy { intent.getStringExtra(EXTRA_MODE) == MODE_FAVORITES }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
            val app = shown[position]
            view.findViewById<ImageView>(R.id.appIcon).setImageDrawable(app.icon)
            view.findViewById<TextView>(R.id.appName).text = app.label
            view.findViewById<TextView>(R.id.appState)
                .setText(if (app.packageName in selected) R.string.added else R.string.add)
            return view
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_picker)
        games = GameManager(this)
        settings = SettingsManager(this)
        findViewById<TextView>(R.id.pickerTitle)
            .setText(if (favoritesMode) R.string.quick_apps else R.string.add_game)

        val list = findViewById<ListView>(R.id.appList)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ -> toggle(shown[position].packageName) }

        findViewById<EditText>(R.id.searchField).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = filter()
        })

        background.execute {
            val (apps, gamePackages) = games.loadAllApps()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                all = apps
                selected = if (favoritesMode) settings.favorites else gamePackages
                findViewById<View>(R.id.loading).visibility = View.GONE
                filter()
            }
        }
    }

    private fun toggle(packageName: String) {
        if (favoritesMode) {
            settings.toggleFavorite(packageName)
        } else if (packageName in selected) {
            games.remove(packageName)
        } else {
            games.add(packageName)
        }
        selected = if (packageName in selected) selected - packageName else selected + packageName
        adapter.notifyDataSetChanged()
    }

    private fun filter() {
        val query = findViewById<EditText>(R.id.searchField).text.toString().trim()
        shown = all.filter { it.label.contains(query, ignoreCase = true) }
        adapter.notifyDataSetChanged()
    }

    override fun onDestroy() {
        background.shutdown()
        super.onDestroy()
    }

    companion object {
        const val MODE_GAMES = "games"
        const val MODE_FAVORITES = "favorites"
        private const val EXTRA_MODE = "mode"

        fun start(context: Context, mode: String) {
            context.startActivity(
                Intent(context, AppPickerActivity::class.java)
                    .putExtra(EXTRA_MODE, mode)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
