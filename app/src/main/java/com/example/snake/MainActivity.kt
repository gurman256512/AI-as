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
import android.graphics.*
import android.view.View
import android.view.Gravity
import android.widget.*
import android.app.AlertDialog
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
            if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 77)
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 77)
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
            val move = Move(uci, board.sideToMove)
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
            val button = ChessPieceView(
                this, piece,
                (rr + cc) % 2 == 0,
                selected == name
            ) { tap(name) }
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
        board.loadFromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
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

/** Hand-drawn shaded chessmen: sculpted silhouettes, metallic highlights and soft cast shadows. */
private class ChessPieceView(
    context: android.content.Context,
    private val piece: Char,
    private val lightSquare: Boolean,
    private val isSelected: Boolean,
    onTap: () -> Unit
) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        setOnClickListener { onTap() }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(if (isSelected) 0xffd9b84f.toInt() else if (lightSquare) 0xffe8d2ae.toInt() else 0xff956b4d.toInt())
        if (piece == ' ') return

        val white = piece.isUpperCase()
        val gold = if (white) 0xfff7edcf.toInt() else 0xff596574.toInt()
        val mid = if (white) 0xffd7c49b.toInt() else 0xff202a38.toInt()
        val dark = if (white) 0xff88734f.toInt() else 0xff080d16.toInt()
        val shine = if (white) 0xffffffff.toInt() else 0xffb9d1e8.toInt()
        val s = minOf(w, h)
        val cx = w / 2f
        val baseY = h * 0.83f
        val unit = s / 100f

        canvas.save()
        canvas.translate(cx, baseY)
        canvas.scale(unit, unit)

        fun shaded(top: Int = gold, center: Int = mid, bottom: Int = dark): Paint {
            return Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(-34f, -55f, 35f, 8f, intArrayOf(top, center, bottom), null, Shader.TileMode.CLAMP)
                setShadowLayer(2.4f, 1.5f, 3f, 0x99000000.toInt())
            }
        }
        fun oval(y: Float, rx: Float, ry: Float, paint: Paint) {
            canvas.drawOval(-rx, y-ry, rx, y+ry, paint)
        }
        fun body(path: Path) { canvas.drawPath(path, shaded()) }
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, strokeColor: Int, sw: Float = 2.2f) {
            canvas.drawLine(x1,y1,x2,y2,Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = strokeColor; style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND
            })
        }

        // Wide tiered plinth shared by every piece.
        oval(-5f, 31f, 7f, shaded(shine, mid, dark))
        canvas.drawRoundRect(-29f,-13f,29f,-5f,4f,4f,shaded())
        canvas.drawRoundRect(-24f,-20f,24f,-12f,4f,4f,shaded(shine,mid,dark))
        line(-22f,-17f,22f,-17f,if(white) 0xfffff9e8.toInt() else 0xff91a5ba.toInt(),1.4f)

        when (piece.lowercaseChar()) {
            'p' -> {
                canvas.drawRoundRect(-12f,-48f,12f,-18f,8f,8f,shaded())
                canvas.drawCircle(0f,-58f,13f,shaded(shine,gold,dark))
                oval(-47f,14f,4f,shaded())
                line(-8f,-45f,8f,-45f,shine,1.3f)
            }
            'r' -> {
                canvas.drawRoundRect(-20f,-55f,20f,-18f,5f,5f,shaded())
                canvas.drawRoundRect(-24f,-61f,24f,-52f,3f,3f,shaded(shine,mid,dark))
                for (x in listOf(-19f,-7f,7f,19f)) {
                    canvas.drawRect(x-4f,-73f,x+4f,-59f,shaded(shine,mid,dark))
                }
                line(-13f,-49f,13f,-49f,shine,1.5f)
            }
            'n' -> {
                val horse = Path().apply {
                    moveTo(-19f,-18f); lineTo(-20f,-42f); quadTo(-24f,-53f,-14f,-63f)
                    lineTo(-8f,-78f); lineTo(2f,-67f); quadTo(17f,-70f,20f,-57f)
                    lineTo(13f,-48f); lineTo(17f,-19f); close()
                }
                body(horse)
                val mane = Path().apply { moveTo(-16f,-48f); quadTo(-31f,-63f,-13f,-77f); lineTo(-7f,-62f); close() }
                canvas.drawPath(mane, shaded(shine,mid,dark))
                canvas.drawCircle(7f,-59f,2.4f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=shine })
                line(10f,-50f,19f,-48f,shine,1.5f)
            }
            'b' -> {
                val mitre = Path().apply {
                    moveTo(-17f,-19f); lineTo(-12f,-49f); quadTo(-24f,-63f,-5f,-79f)
                    lineTo(0f,-88f); lineTo(6f,-78f); quadTo(24f,-62f,12f,-49f)
                    lineTo(17f,-19f); close()
                }
                body(mitre)
                line(0f,-83f,0f,-50f,shine,1.8f)
                canvas.drawCircle(0f,-67f,3f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=shine })
            }
            'q' -> {
                canvas.drawRoundRect(-17f,-52f,17f,-18f,8f,8f,shaded())
                val crown = Path().apply {
                    moveTo(-21f,-51f); lineTo(-25f,-75f); lineTo(-11f,-64f); lineTo(0f,-84f)
                    lineTo(11f,-64f); lineTo(25f,-75f); lineTo(21f,-51f); close()
                }
                body(crown)
                for (x in listOf(-24f,0f,24f)) canvas.drawCircle(x,if(x==0f)-85f else -76f,4f,shaded(shine,gold,dark))
                line(-15f,-55f,15f,-55f,shine,1.5f)
            }
            'k' -> {
                canvas.drawRoundRect(-17f,-53f,17f,-18f,8f,8f,shaded())
                canvas.drawRoundRect(-8f,-77f,8f,-48f,3f,3f,shaded())
                canvas.drawRoundRect(-17f,-72f,17f,-65f,3f,3f,shaded(shine,gold,dark))
                canvas.drawRoundRect(-3f,-91f,3f,-72f,2f,2f,shaded(shine,gold,dark))
                line(-12f,-49f,12f,-49f,shine,1.5f)
            }
        }
        // Fine edge glint and a polished highlight on the front-left contour.
        line(-25f,-8f,-15f,-7f,shine,1.1f)
        canvas.restore()
    }
}
