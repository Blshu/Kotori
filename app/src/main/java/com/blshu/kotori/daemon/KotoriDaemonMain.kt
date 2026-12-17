package com.blshu.kotori.daemon

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket

object KotoriDaemonMain {
    const val PORT = 27183

    @JvmStatic
    fun main(args: Array<String>) {
        val server = ServerSocket(PORT, 16, InetAddress.getByName("127.0.0.1"))
        println("[kotori-d] Listening on 127.0.0.1:$PORT (uid=${android.os.Process.myUid()})")

        while (true) {
            val socket = server.accept()
            Thread {
                try {
                    socket.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        val writer = PrintWriter(s.getOutputStream(), true)

                        val cmd = reader.readLine()?.trim() ?: return@Thread
                        when (cmd) {
                            "PING" -> writer.println("PONG uid=${android.os.Process.myUid()}")
                            "EXIT" -> {
                                writer.println("BYE")
                                try { server.close() } catch (_: Exception) {}
                                kotlin.system.exitProcess(0)
                            }
                            else -> {
                                val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd))
                                process.inputStream.bufferedReader().forEachLine { writer.println(it) }
                                process.errorStream.bufferedReader().forEachLine { writer.println("ERR: $it") }
                                process.waitFor()
                                writer.println("__EOF__")
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }.start()
        }
    }
}
