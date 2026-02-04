package com.example.bluetooth

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.ComponentActivity

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.game_selector)
        val offlineGameButton = findViewById<Button>(R.id.offline_game)
        val onlineGameButton = findViewById<Button>(R.id.online_game)
        val historyButton = findViewById<Button>(R.id.history)
        historyButton.setOnClickListener {
            val intent = Intent(this, HistoryActivity::class.java)
            startActivity(intent)
        }
        offlineGameButton.setOnClickListener {
            val intent = Intent(this, OfflineGameActivity::class.java)
            startActivity(intent)
        }


        onlineGameButton.setOnClickListener {
            val intent = Intent(this, PairActivity::class.java)
            startActivity(intent)
        }

    }
}