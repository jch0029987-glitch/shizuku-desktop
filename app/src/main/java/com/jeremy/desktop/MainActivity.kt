package com.jeremy.desktop

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.OutputStream
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private var shellService: IShellService? = null
    private var streamer: VirtualDisplayStreamer? = null
    private var sinkStream: OutputStream? = null

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(packageName, ShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("desktop_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(1)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            shellService = IShellService.Stub.asInterface(service)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaterialTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    DesktopControlScreen(
                        modifier = Modifier.padding(innerPadding),
                        onBindShizuku = { bindShellService() },
                        onStartDisplay = { width, height, dpi ->
                            startDesktopDisplay(width, height, dpi)
                        },
                        onStopDisplay = { stopDesktopDisplay() },
                        onLaunchPackage = { displayId, pkg ->
                            shellService?.launchOnDisplay(displayId, pkg)
                        },
                        onSendText = { displayId, text ->
                            shellService?.textOnDisplay(displayId, text)
                        }
                    )
                }
            }
        }
    }

    private fun bindShellService() {
        if (!Shizuku.pingBinder()) return
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            Shizuku.bindUserService(serviceArgs, serviceConnection)
        } else {
            Shizuku.requestPermission(1001)
        }
    }

    private fun startDesktopDisplay(width: Int, height: Int, dpi: Int): Int {
        stopDesktopDisplay()
        val nullOut = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) = Unit
        }
        sinkStream = nullOut
        val nextStreamer = VirtualDisplayStreamer(
            context = applicationContext,
            width = width,
            height = height,
            densityDpi = dpi
        )
        nextStreamer.start(nullOut)
        streamer = nextStreamer
        return nextStreamer.displayId
    }

    private fun stopDesktopDisplay() {
        streamer?.stop()
        streamer = null
        sinkStream?.close()
        sinkStream = null
    }

    override fun onDestroy() {
        stopDesktopDisplay()
        try {
            Shizuku.unbindUserService(serviceArgs, serviceConnection, true)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}

@Composable
private fun DesktopControlScreen(
    modifier: Modifier = Modifier,
    onBindShizuku: () -> Unit,
    onStartDisplay: (Int, Int, Int) -> Int,
    onStopDisplay: () -> Unit,
    onLaunchPackage: (Int, String) -> Unit,
    onSendText: (Int, String) -> Unit
) {
    var shizukuReady by remember { mutableStateOf(false) }
    var activeDisplayId by remember { mutableIntStateOf(-1) }
    var targetPackage by remember { mutableStateOf("com.android.settings") }
    var inputText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        fun refreshStatus() {
            shizukuReady = Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }

        val binderReceived = Shizuku.OnBinderReceivedListener { refreshStatus() }
        val binderDead = Shizuku.OnBinderDeadListener { shizukuReady = false }
        val permResult = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            shizukuReady = grantResult == PackageManager.PERMISSION_GRANTED
            if (shizukuReady) {
                onBindShizuku()
            }
        }

        refreshStatus()
        Shizuku.addBinderReceivedListener(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permResult)

        onDispose {
            Shizuku.removeBinderReceivedListener(binderReceived)
            Shizuku.removeBinderDeadListener(binderDead)
            Shizuku.removeRequestPermissionResultListener(permResult)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Jeremy Desktop",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = if (shizukuReady) "Shizuku: Ready" else "Shizuku: Not Ready",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = if (activeDisplayId >= 0) "Active Display ID: $activeDisplayId" else "Virtual Display: Stopped",
            style = MaterialTheme.typography.bodyMedium
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onBindShizuku) {
                Text("Bind Shizuku")
            }
            Button(
                onClick = { activeDisplayId = onStartDisplay(1280, 720, 160) }
            ) {
                Text("Start 720p VD")
            }
            OutlinedButton(
                onClick = {
                    onStopDisplay()
                    activeDisplayId = -1
                }
            ) {
                Text("Stop")
            }
        }

        OutlinedTextField(
            value = targetPackage,
            onValueChange = { targetPackage = it },
            label = { Text("Package Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                if (activeDisplayId >= 0 && targetPackage.isNotBlank()) {
                    onLaunchPackage(activeDisplayId, targetPackage.trim())
                }
            },
            enabled = activeDisplayId >= 0 && shizukuReady
        ) {
            Text("Launch on Display $activeDisplayId")
        }

        OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it },
            label = { Text("Send Text to Display") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                if (activeDisplayId >= 0 && inputText.isNotEmpty()) {
                    onSendText(activeDisplayId, inputText)
                    inputText = ""
                }
            },
            enabled = activeDisplayId >= 0 && shizukuReady
        ) {
            Text("Inject Text")
        }
    }
}
