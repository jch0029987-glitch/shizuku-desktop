package com.jeremy.desktop

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

class DesktopStreamServer(
    private val port: Int = 7777,
    private val displayIdProvider: () -> Int,
    private val shellServiceProvider: () -> IShellService?,
    private val onClientStatusChanged: (String) -> Unit = {}
) {
    private val running = AtomicBoolean(false)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var activeClient: Socket? = null
    private var acceptThread: Thread? = null
    private var inputThread: Thread? = null

    fun start(onStreamReady: (OutputStream) -> Unit) {
        if (running.getAndSet(true)) return

        val socketServer = ServerSocket(port).apply { reuseAddress = true }
        serverSocket = socketServer
        onClientStatusChanged("Listening on :$port")

        acceptThread = Thread {
            while (running.get()) {
                try {
                    val client = socketServer.accept()
                    activeClient?.close()
                    activeClient = client
                    onClientStatusChanged("Connected: ${client.inetAddress.hostAddress}")

                    startInputReader(client)
                    onStreamReady(client.getOutputStream())
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }.apply {
            name = "desktop-tcp-accept"
            start()
        }
    }

    private fun startInputReader(client: Socket) {
        inputThread?.interrupt()
        inputThread = Thread {
            try {
                BufferedReader(InputStreamReader(client.getInputStream())).use { reader ->
                    while (running.get() && !client.isClosed) {
                        val line = reader.readLine() ?: break
                        handleInputLine(line)
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (running.get()) {
                    onClientStatusChanged("Listening on :$port")
                }
            }
        }.apply {
            name = "desktop-tcp-input"
            start()
        }
    }

    private fun handleInputLine(line: String) {
        val displayId = displayIdProvider()
        val service = shellServiceProvider() ?: return
        if (displayId < 0) return

        try {
            val json = JSONObject(line.trim())
            when (json.optString("type")) {
                "tap" -> {
                    val x = json.getInt("x")
                    val y = json.getInt("y")
                    service.tapOnDisplay(displayId, x, y)
                }
                "swipe" -> {
                    val x1 = json.getInt("x1")
                    val y1 = json.getInt("y1")
                    val x2 = json.getInt("x2")
                    val y2 = json.getInt("y2")
                    val duration = json.optInt("durationMs", 200)
                    service.swipeOnDisplay(displayId, x1, y1, x2, y2, duration)
                }
                "text" -> {
                    val text = json.optString("text", "")
                    if (text.isNotEmpty()) {
                        service.textOnDisplay(displayId, text)
                    }
                }
                "key" -> {
                    val keyCode = json.getInt("keyCode")
                    service.keyOnDisplay(displayId, keyCode)
                }
                "launch" -> {
                    val pkg = json.optString("package", "").trim()
                    if (pkg.isNotEmpty()) {
                        service.launchOnDisplay(displayId, pkg)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun stop() {
        running.set(false)
        inputThread?.interrupt()
        try {
            activeClient?.close()
        } catch (_: Exception) {
        }
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        activeClient = null
        serverSocket = null
        onClientStatusChanged("Stopped")
    }
}
