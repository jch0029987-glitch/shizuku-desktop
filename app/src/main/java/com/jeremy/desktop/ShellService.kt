package com.jeremy.desktop

import android.os.Process
import kotlin.system.exitProcess

class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun execShell(command: String): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            val stdout = process.inputStream.bufferedReader().use { it.readText() }
            val stderr = process.errorStream.bufferedReader().use { it.readText() }
            process.waitFor()
            if (stderr.isNotEmpty()) "$stdout$stderr" else stdout
        } catch (e: Exception) {
            e.message ?: "execShell failed"
        }
    }

    override fun launchOnDisplay(displayId: Int, packageName: String) {
        val safePkg = packageName.replace("'", "'\\''")
        execShell("monkey -p '$safePkg' --display $displayId -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || cmd activity start-activity --display $displayId '$safePkg'")
    }

    override fun tapOnDisplay(displayId: Int, x: Int, y: Int) {
        execShell("input -d $displayId tap $x $y")
    }

    override fun swipeOnDisplay(
        displayId: Int,
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        durationMs: Int
    ) {
        execShell("input -d $displayId swipe $x1 $y1 $x2 $y2 $durationMs")
    }

    override fun textOnDisplay(displayId: Int, text: String) {
        val escaped = text.replace("\\", "\\\\").replace("'", "'\\''").replace(" ", "%s")
        execShell("input -d $displayId text '$escaped'")
    }

    override fun keyOnDisplay(displayId: Int, keyCode: Int) {
        execShell("input -d $displayId keyevent $keyCode")
    }

    fun uid(): Int = Process.myUid()
}
