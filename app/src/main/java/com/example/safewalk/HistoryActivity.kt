package com.example.safewalk

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class HistoryActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)

        val emptyLayout = findViewById<LinearLayout>(R.id.layoutEmptyHistory)
        val scrollHistory = findViewById<ScrollView>(R.id.scrollHistory)
        val cardsContainer = findViewById<LinearLayout>(R.id.historyCardsContainer)
        val btnClear = findViewById<Button>(R.id.btnClearHistory)

        val prefs = getSharedPreferences("SafeWalkPrefs", Context.MODE_PRIVATE)
        val historySet = prefs.getStringSet("sos_history_cards", emptySet()) ?: emptySet()
        val historyList = historySet.sortedDescending()

        if (historyList.isEmpty()) {
            emptyLayout.visibility = View.VISIBLE
            scrollHistory.visibility = View.GONE
            btnClear.visibility = View.GONE
        } else {
            emptyLayout.visibility = View.GONE
            scrollHistory.visibility = View.VISIBLE
            btnClear.visibility = View.VISIBLE

            val inflater = LayoutInflater.from(this)
            for (record in historyList) {
                // Format: timestamp|title|dateStr|count
                val parts = record.split("|")
                if (parts.size >= 4) {
                    val cardView = inflater.inflate(R.layout.item_history_card, cardsContainer, false)
                    cardView.findViewById<TextView>(R.id.tvHistoryTitle).text = parts[1]
                    cardView.findViewById<TextView>(R.id.tvHistoryDate).text = parts[2]
                    cardView.findViewById<TextView>(R.id.tvHistoryContacts).text = "Contacts notified: ${parts[3]}"
                    cardsContainer.addView(cardView)
                }
            }
        }

        btnClear.setOnClickListener {
            prefs.edit().remove("sos_history_cards").apply()
            emptyLayout.visibility = View.VISIBLE
            scrollHistory.visibility = View.GONE
            btnClear.visibility = View.GONE
            Toast.makeText(this, "History Cleared", Toast.LENGTH_SHORT).show()
        }
    }
}
