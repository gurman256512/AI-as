package com.example.snake

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.*
import androidx.core.app.ActivityCompat
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.Square
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.util.UUID
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val adapter: BluetoothAdapter? get() = BluetoothAdapter.getDefaultAdapter()
    private val uuid = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8")
    private val ui = Handler(Looper.getMainLooper())
    private var socket: BluetoothSocket? = null
    private var writer: PrintWriter? = null
    private var reader: BufferedReader? = null
    private var host = false
    private var myColor = "w"
    private val board = Board()
    private var selected: String? = null
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var grid: GridLayout
    private lateinit var connection: TextView
    private val squares = "abcdefgh"
    private val symbols = mapOf('K' to "♔",'Q' to "♕",'R' to "♖",'B' to "♗",'N' to "♘",'P' to "♙",
        'k' to "♚",'q' to "♛",'r' to "♜",'b' to "♝",'n' to "♞",'p' to "♟")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xff17202b.toInt()
        window.navigationBarColor = 0xff17202b.toInt()
        buildUi()
        askBluetoothPermissions()
        render()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(12, 14, 12, 12)
            setBackgroundColor(0xff17202b.toInt())
        }
        val title = TextView(this).apply {
            text = "♟  ШАХМАТЫ BLUETOOTH"
            textSize = 23f; gravity = Gravity.CENTER; setTextColor(-1)
        }
        status = TextView(this).apply {
            textSize = 16f; gravity = Gravity.CENTER; setTextColor(0xfff5d6a0.toInt())
            setPadding(4, 12, 4, 12)
        }
        connection = TextView(this).apply {
            text = "Локальная игра · два игрока на одном телефоне"
            textSize = 13f; gravity = Gravity.CENTER; setTextColor(0xffb7c3d0.toInt())
        }
        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        actions.addView(makeButton("Создать игру") { startHost() })
        actions.addView(makeButton("Подключиться") { chooseDevice() })
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        controls.addView(makeButton("Новая игра") { resetGame() })
        controls.addView(makeButton("Сдаться") { status.text = if (board.sideToMove.toString()=="WHITE") "Чёрные победили" else "Белые победили" })
        grid = GridLayout(this).apply { columnCount = 8; rowCount = 8 }
        root.addView(title, match())
        root.addView(status, match())
        root.addView(connection, match())
        root.addView(actions, match())
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(controls, match())
        setContentView(root)
    }

    private fun match() = LinearLayout.LayoutParams(-1, -2)
    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; setOnClickListener { action() }
    }

    private fun askBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            val needed = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (needed.isNotEmpty()) ActivityCompat.requestPermissions(this, needed.toTypedArray(), 77)
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 77)
        }
    }

    private fun allowed(): Boolean {
        return Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    private fun startHost() {
        if (adapter == null) { toast("На телефоне нет Bluetooth"); return }
        if (!allowed()) { askBluetoothPermissions(); return }
        host = true; myColor = "w"
        connection.text = "Ожидание второго игрока… Белые фигуры — ваши"
        thread {
            try {
                val server: BluetoothServerSocket = adapter!!.listenUsingRfcommWithServiceRecord("ChessBluetooth", uuid)
                val connected = server.accept()
                server.close()
                attach(connected)
            } catch (e: Exception) { ui.post { toast("Bluetooth: ${e.message}") } }
        }
    }

    private fun chooseDevice() {
        if (adapter == null) { toast("На телефоне нет Bluetooth"); return }
        if (!allowed()) { askBluetoothPermissions(); return }
        val devices = try { adapter!!.bondedDevices.toList() } catch (_: SecurityException) { emptyList() }
        if (devices.isEmpty()) { toast("Сначала выполните сопряжение телефонов в настройках Bluetooth"); return }
        val labels = devices.map { "${it.name ?: "Устройство"}  ·  ${it.address}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Выберите второй телефон")
            .setItems(labels) { _, which -> connect(devices[which]) }.setNegativeButton("Отмена", null).show()
    }

    private fun connect(device: BluetoothDevice) {
        if (!allowed()) { askBluetoothPermissions(); return }
        host = false; myColor = "b"
        connection.text = "Подключение к ${device.name}…"
        thread {
            try {
                val s = device.createRfcommSocketToServiceRecord(uuid)
                adapter?.cancelDiscovery()
                s.connect()
                attach(s)
            } catch (e: Exception) { ui.post { toast("Не удалось подключиться: ${e.message}") } }
        }
    }

    @Synchronized private fun attach(s: BluetoothSocket) {
        socket = s
        writer = PrintWriter(s.outputStream, true)
        reader = BufferedReader(InputStreamReader(s.inputStream))
        ui.post { connection.text = "Bluetooth подключён · Вы играете ${if (host) "белыми" else "чёрными"}" }
        thread {
            try {
                while (true) {
                    val message = reader?.readLine() ?: break
                    if (message.startsWith("MOVE|")) {
                        val uci = message.substringAfter("|")
                        ui.post { applyRemoteMove(uci) }
                    } else if (message == "RESET") ui.post { resetGame(false) }
                }
            } catch (_: Exception) {
                ui.post { connection.text = "Соединение Bluetooth прервано" }
            }
        }
    }

    private fun applyRemoteMove(uci: String) {
        try {
            val move = board.fromUci(uci)
            if (board.legalMoves().any { it.toString() == uci }) {
                board.doMove(move); selected = null; render()
            }
        } catch (_: Exception) { toast("Получен некорректный ход") }
    }

    private fun render() {
        grid.removeAllViews()
        val fen = board.fen.split(" ")[0].split("/")
        val cells = Array(8) { CharArray(8) { ' ' } }
        fen.forEachIndexed { row, rank ->
            var col = 0
            rank.forEach { ch ->
                if (ch.isDigit()) col += ch.digitToInt()
                else { cells[row][col] = ch; col++ }
            }
        }
        for (r in 0..7) for (c in 0..7) {
            val rr = if (myColor == "b" && socket != null) 7-r else r
            val cc = if (myColor == "b" && socket != null) 7-c else c
            val piece = cells[rr][cc]
            val name = "${squares[cc]}${8-rr}"
            val button = TextView(this).apply {
                text = symbols[piece] ?: ""
                textSize = 34f; gravity = Gravity.CENTER
                setTextColor(if (piece.isUpperCase()) 0xffffffff.toInt() else 0xff101820.toInt())
                setBackgroundColor(if ((rr+cc)%2==0) 0xfff0d9b5.toInt() else 0xffb58863.toInt())
                if (selected == name) setBackgroundColor(0xffe6c84f.toInt())
                setOnClickListener { tap(name) }
            }
            grid.addView(button, GridLayout.LayoutParams().apply {
                width = 0; height = 0; columnSpec = GridLayout.spec(c, 1, 1f); rowSpec = GridLayout.spec(r, 1, 1f)
            })
        }
        val turn = if (board.sideToMove.toString() == "WHITE") "Белые" else "Чёрные"
        val end = when {
            board.isMated -> "Мат! Победили ${if (turn=="Белые") "чёрные" else "белые"}"
            board.isDraw -> "Ничья"
            else -> "$turn ходят" + if (board.isKingAttacked) " · ШАХ" else ""
        }
        status.text = end
    }

    private fun tap(square: String) {
        if (board.isMated || board.isDraw) return
        if (socket != null) {
            val turn = if (board.sideToMove.toString()=="WHITE") "w" else "b"
            if (turn != myColor) return
        }
        val from = selected
        if (from == null) { selected = square; render(); return }
        val uci = from + square
        val candidate = board.legalMoves().firstOrNull { it.toString().startsWith(uci) }
        if (candidate != null) {
            board.doMove(candidate)
            writer?.println("MOVE|${candidate}")
            selected = null
        } else selected = square
        render()
    }

    private fun resetGame(send: Boolean = true) {
        board.loadFromFen(com.github.bhlangonijr.chesslib.Board.DEFAULT_STARTING_FEN)
        selected = null
        if (send) writer?.println("RESET")
        render()
    }

    private fun toast(message: String) = ui.post { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }

    override fun onDestroy() {
        try { socket?.close() } catch (_: Exception) {}
        super.onDestroy()
    }
}
