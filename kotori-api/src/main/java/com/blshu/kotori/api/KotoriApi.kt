package com.blshu.kotori.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.Socket

data class KotoriResult(
    val ok: Boolean,
    val output: String
)

object KotoriApi {
    const val DEFAULT_HOST = "127.0.0.1"
    const val DEFAULT_PORT = 27183

    suspend fun ping(retries: Int = 5, delayMs: Long = 300): KotoriResult =
        withContext(Dispatchers.IO) {
            var last: KotoriResult = KotoriResult(false, "Ping failed")
            repeat(retries) {
                val res = sendRaw("PING", singleLine = true)
                if (res.ok) return@withContext res
                last = res
                delay(delayMs)
            }
            last
        }

    suspend fun isAvailable(): Boolean = ping(retries = 1).ok

    suspend fun stop(): KotoriResult = sendRaw("EXIT", singleLine = true)

    suspend fun exec(command: String): KotoriResult = sendRaw(command, singleLine = false)

    suspend fun installApk(apkPath: String): KotoriResult =
        exec("pm install -r '$apkPath'")

    suspend fun uninstallPackage(packageName: String): KotoriResult =
        exec("pm uninstall '$packageName'")

    suspend fun setPackageEnabled(packageName: String, enabled: Boolean): KotoriResult {
        val action = if (enabled) "enable" else "disable-user --user 0"
        return exec("pm $action '$packageName'")
    }

    private suspend fun sendRaw(payload: String, singleLine: Boolean): KotoriResult =
        withContext(Dispatchers.IO) {
            runCatching {
                Socket(InetAddress.getByName(DEFAULT_HOST), DEFAULT_PORT).use { s ->
                    s.soTimeout = 10_000
                    PrintWriter(s.getOutputStream(), true).println(payload)
                    val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                    val text = if (singleLine) {
                        reader.readLine().orEmpty()
                    } else {
                        buildString {
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line == "__EOF__") break
                                appendLine(line)
                            }
                        }.trim()
                    }
                    KotoriResult(ok = true, output = text)
                }
            }.getOrElse {
                KotoriResult(ok = false, output = it.message ?: "Connection failed")
            }
        }
}
