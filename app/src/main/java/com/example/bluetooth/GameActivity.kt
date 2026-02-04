package com.example.bluetooth
import android.graphics.Color
import androidx.core.content.ContextCompat

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.Gravity
import kotlin.math.min
import androidx.core.content.res.ResourcesCompat

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.gridlayout.widget.GridLayout
import android.app.AlertDialog

private const val TAG = "[Project 2: Networking]"


class GameActivity : ComponentActivity() {


    private lateinit var gridLayout: GridLayout
    private lateinit var statusText: TextView
    private lateinit var resetButton: Button
    private val buttons = Array(3) { Array<Button?>(3) { null } }
    private var myTurn = false
    private val mySymbol: String
    private val opponentSymbol: String
    private var hasChosenFirst = false
    private var choiceDialog: AlertDialog? = null
    private val handler = Handler(Looper.getMainLooper())

    private fun setMarkIcon(btn: Button, symbol: String, scale: Float = 0.6f) {
        val ctx = btn.context
        val resId = if (symbol == "X") R.drawable.ic_x else R.drawable.ic_o

        if (btn.width == 0 || btn.height == 0) {
            btn.post { setMarkIcon(btn, symbol, scale) }
            return
        }
        val side = (min(btn.width, btn.height) * scale).toInt()
        val d: Drawable = ResourcesCompat.getDrawable(ctx.resources, resId, ctx.theme)!!.mutate()
        d.setBounds(0, 0, side, side)

        // Draw centered on top of the button
        btn.foreground = d            // API 23+
        btn.foregroundGravity = Gravity.CENTER
    }

    private fun buildBoard() {
        for (i in 0..2) for (j in 0..2) {
            val b = Button(this).apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0; height = 0
                    columnSpec = GridLayout.spec(j, 1f)
                    rowSpec = GridLayout.spec(i, 1f)
                    setMargins(8, 8, 8, 8)
                }
                background = ColorDrawable(Color.WHITE) // pure white cell
                backgroundTintList = null               // prevent Material gray tint on disable
                minHeight = 0; minWidth = 0
                setPadding(0, 0, 0, 0)

                text = ""                               // keep text for logic; hide visually
                setTextColor(Color.TRANSPARENT)
                setOnClickListener { onButtonClick(i, j) }
            }
            buttons[i][j] = b
            gridLayout.addView(b)
        }
    }

    init {
        // Server plays as X, Client plays as O
        if (BluetoothConnection.isServer) {
            mySymbol = "X"
            opponentSymbol = "O"
        } else {
            mySymbol = "O"
            opponentSymbol = "X"
        }
        // Don't set myTurn here - will be determined by choice dialog
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        gridLayout = findViewById(R.id.gridLayout)
        statusText = findViewById(R.id.statusText)
        resetButton = findViewById(R.id.resetButton)

        buildBoard()

        // Set up reset button click listener
        resetButton.setOnClickListener {
            // Send reset message to opponent
            BluetoothConnection.connectedThread?.write("RESET")
            Log.d(TAG, "Sent RESET message")

            // Reset local game
            resetGame()

            Toast.makeText(this, "Game reset!", Toast.LENGTH_SHORT).show()
        }

        // Disable all buttons until choice is made
        disableAllButtons()
        statusText.text = "Waiting to choose who goes first..."

        // Set up message listener BEFORE showing dialog
        BluetoothConnection.connectedThread?.messageListener = { message ->
            runOnUiThread { handleReceivedMessage(message) }
        }

        // Verify connection is active
        if (BluetoothConnection.connectedThread == null) {
            Log.e(TAG, "No active Bluetooth connection!")
            Toast.makeText(this, "Connection error. Returning to pairing...", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        Log.d(TAG, "GameActivity started. IsServer: ${BluetoothConnection.isServer}")

        // Delay showing dialog slightly to ensure everything is set up
        handler.postDelayed({
            showChoiceDialog()
        }, 500)
    }

    private fun showChoiceDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("Who goes first?")
        builder.setMessage("Choose who should make the first move:")
        builder.setCancelable(false)

        builder.setPositiveButton("Me") { dialog, _ ->
            onChoiceSelected(true) // I go first
            dialog.dismiss()
        }

        builder.setNegativeButton("Opponent") { dialog, _ ->
            onChoiceSelected(false) // Opponent goes first
            dialog.dismiss()
        }

        choiceDialog = builder.create()
        choiceDialog?.show()
    }

    private fun onChoiceSelected(meFirst: Boolean) {
        if (hasChosenFirst) {
            Log.d(TAG, "Already made a choice, ignoring")
            return // Already made a choice
        }

        hasChosenFirst = true

        // Send choice to opponent
        val message = if (meFirst) "CHOICE:ME" else "CHOICE:OPPONENT"
        BluetoothConnection.connectedThread?.write(message)
        Log.d(TAG, "Sent choice: $message")

        // Determine if I go first based on choice
        myTurn = meFirst

        // Enable buttons and update UI
        enableAllButtons()
        updateUI()

        val whoFirst = if (myTurn) "You" else "Opponent"
        Toast.makeText(this, "$whoFirst will go first!", Toast.LENGTH_SHORT).show()
    }

    private fun handleChoiceMessage(theyChoseMe: Boolean) {
        if (hasChosenFirst) {
            Log.d(TAG, "Already made a choice, ignoring opponent's message")
            return // Already made a choice, ignore opponent's message
        }

        Log.d(TAG, "Received opponent's choice: ${if (theyChoseMe) "ME" else "OPPONENT"}")

        // If opponent chose "Me", they go first (I go second)
        // If opponent chose "Opponent", I go first
        myTurn = !theyChoseMe

        // Close the dialog if still open
        choiceDialog?.dismiss()

        hasChosenFirst = true

        // Enable buttons and update UI
        enableAllButtons()
        updateUI()

        val whoFirst = if (myTurn) "You" else "Opponent"
        Toast.makeText(this, "Opponent chose! $whoFirst will go first!", Toast.LENGTH_SHORT).show()
    }

    private fun onButtonClick(row: Int, col: Int) {
        val button = buttons[row][col] ?: return

        // Check if it's the user's turn and button is empty
        if (!myTurn) {
            Toast.makeText(this, "Wait for your turn!", Toast.LENGTH_SHORT).show()
            return
        }

        if (button.text.isNotEmpty()) {
            Toast.makeText(this, "This cell is already taken!", Toast.LENGTH_SHORT).show()
            return
        }

        // Mark the button
        button.text = mySymbol
        setMarkIcon(button, mySymbol, scale = 0.6f)
        button.isEnabled = false

        // Send move to opponent
        sendMove(row, col)

        // Switch turn
        myTurn = false
        updateUI()

        // Check for win or draw
        checkGameState()
    }

    private fun sendMove(row: Int, col: Int) {
        val message = "MOVE:$row,$col,$mySymbol"
        BluetoothConnection.connectedThread?.write(message)
        Log.d(TAG, "Sent move: $message")
    }

    private fun handleReceivedMessage(message: String) {
        Log.d(TAG, "Received message: $message")

        when {
            message.startsWith("CHOICE:") -> {
                val choice = message.substringAfter("CHOICE:")
                val theyChoseMe = (choice == "ME")
                handleChoiceMessage(theyChoseMe)
            }
            message.startsWith("MOVE:") -> {
                val parts = message.substringAfter("MOVE:").split(",")
                if (parts.size == 3) {
                    val row = parts[0].toIntOrNull() ?: return
                    val col = parts[1].toIntOrNull() ?: return
                    val symbol = parts[2]

                    // Update the button
                    buttons[row][col]?.apply {
                        text = symbol
                        setMarkIcon(this, symbol, scale = 0.6f)
                        isEnabled = false
                    }

                    // Switch turn
                    myTurn = true
                    updateUI()

                    // Check for win or draw
                    checkGameState()
                }
            }
            message == "RESET" -> {
                resetGame()
                Toast.makeText(this, "Opponent reset the game!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateUI() {
        if (myTurn) {
            statusText.text = "Your turn ($mySymbol)"
            statusText.setTextColor(getColor(android.R.color.holo_green_dark))
        } else {
            statusText.text = "Opponent's turn ($opponentSymbol)"
            statusText.setTextColor(getColor(android.R.color.holo_red_dark))
        }
    }

    private fun checkGameState() {
        val loser = checkWinner()
        if (loser != null) {

            // In Misere, getting 3 in a row means you lose
            if (loser == mySymbol) {
                statusText.text = "You Lost!"
                statusText.setTextColor(getColor(android.R.color.holo_red_dark))
                insertTestData(this, "Lost", "P2P")

            } else {
                statusText.text = "You Won!"
                statusText.setTextColor(getColor(android.R.color.holo_green_dark))
                insertTestData(this, "Won", "P2P")
            }
            disableAllButtons()
            Toast.makeText(this, "Game Over! $loser got 3 in a row and loses!", Toast.LENGTH_LONG).show()
        } else if (isBoardFull()) {
            statusText.text = "It's a Draw!"
            statusText.setTextColor(getColor(android.R.color.holo_orange_dark))
            insertTestData(this, "Draw", "P2P")
            disableAllButtons()
            Toast.makeText(this, "Game Over! It's a draw!", Toast.LENGTH_LONG).show()

        }
    }

    private fun checkWinner(): String? {
        // Check rows
        for (i in 0..2) {
            if (buttons[i][0]?.text == buttons[i][1]?.text &&
                buttons[i][1]?.text == buttons[i][2]?.text &&
                buttons[i][0]?.text?.isNotEmpty() == true) {
                return buttons[i][0]?.text.toString()
            }
        }

        // Check columns
        for (j in 0..2) {
            if (buttons[0][j]?.text == buttons[1][j]?.text &&
                buttons[1][j]?.text == buttons[2][j]?.text &&
                buttons[0][j]?.text?.isNotEmpty() == true) {
                return buttons[0][j]?.text.toString()
            }
        }

        // Check diagonals
        if (buttons[0][0]?.text == buttons[1][1]?.text &&
            buttons[1][1]?.text == buttons[2][2]?.text &&
            buttons[0][0]?.text?.isNotEmpty() == true) {
            return buttons[0][0]?.text.toString()
        }

        if (buttons[0][2]?.text == buttons[1][1]?.text &&
            buttons[1][1]?.text == buttons[2][0]?.text &&
            buttons[0][2]?.text?.isNotEmpty() == true) {
            return buttons[0][2]?.text.toString()
        }

        return null
    }

    private fun isBoardFull(): Boolean {
        for (i in 0..2) {
            for (j in 0..2) {
                if (buttons[i][j]?.text?.isEmpty() == true) {
                    return false
                }
            }
        }
        return true
    }

    private fun disableAllButtons() {
        for (i in 0..2) {
            for (j in 0..2) {
                buttons[i][j]?.isEnabled = false
            }
        }
    }

    private fun enableAllButtons() {
        for (i in 0..2) {
            for (j in 0..2) {
                buttons[i][j]?.isEnabled = true
            }
        }
    }

    private fun resetGame() {
        for (i in 0..2) {
            for (j in 0..2) {
                buttons[i][j]?.apply {
                    text = ""
                    foreground = null
                    isEnabled = false
                }
            }
        }

        // Reset choice flag and show dialog again
        hasChosenFirst = false
        showChoiceDialog()
    }

    override fun onDestroy() {
        super.onDestroy()
        BluetoothConnection.connectedThread?.messageListener = null
        choiceDialog?.dismiss()
    }
}
