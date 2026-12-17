package com.blshu.kotori.daemon

import android.content.Context
import com.blshu.kotori.adb.KotoriAdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class DaemonLauncher(private val context: Context) {
    private val manager = KotoriAdbConnectionManager.getInstance(context)

    suspend fun launch(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apkPath = context.applicationInfo.sourceDir
            val cmd = buildString {
                append("rm -rf /data/local/tmp/kotori_dex /data/local/tmp/kotori-d.log; ")
                append("mkdir -p /data/local/tmp/kotori_dex && ")
                append("unzip -o '$apkPath' '*.dex' -d /data/local/tmp/kotori_dex >/dev/null 2>&1; ")
                append("CP=\$(ls -1 /data/local/tmp/kotori_dex/*.dex | paste -sd: -); ")
                append("chmod 644 /data/local/tmp/kotori_dex/*.dex && ")
                // HUP 무시 + 세션 분리 + 표준입출력 완전 차단
                append("trap '' HUP; ")
                append("CLASSPATH=\"\$CP\" ")
                append("nohup setsid /system/bin/app_process ")
                append("-Djava.class.path=\"\$CP\" ")
                append("/system/bin ")
                append("com.blshu.kotori.daemon.KotoriDaemonMain ")
                append("</dev/null >/data/local/tmp/kotori-d.log 2>&1 & ")
                append("sleep 1; ")
                append("cat /data/local/tmp/kotori-d.log; ")
                append("echo '---PS---'; ")
                append("ps -ef | grep KotoriDaemonMain | grep -v grep")
            }

            val output = runShell(cmd)
            "Launch output:\n$output"
        }
    }

    private suspend fun runShell(command: String): String {
        val stream = manager.openStream("shell:$command")
        return try {
            val input = stream.openInputStream()
            val buffer = ByteArray(4096)
            val sb = StringBuilder()
            while (true) {
                val read = try {
                    input.read(buffer)
                } catch (_: Exception) {
                    // 스트림이 정상 종료되면서 Stream Closed가 뜰 수 있으므로 무시하고 지금까지 읽은 내용 반환
                    break
                }
                if (read <= 0) break
                sb.append(String(buffer, 0, read))
            }
            sb.toString().trim()
        } finally {
            try {
                stream.close()
            } catch (_: Exception) {
            }
        }
    }
}
