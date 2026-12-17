package com.blshu.kotori.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PairingCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val code = results.getCharSequence(PairingNotificationHelper.KEY_PAIRING_CODE)?.toString()?.trim() ?: return
        val port = intent.getIntExtra(PairingNotificationHelper.EXTRA_PORT, -1)

        if (port <= 0 || code.length != 6 || !code.all(Char::isDigit)) {
            PairingNotificationHelper.updateResult(context, "포트 또는 6자리 코드 형식이 올바르지 않아.")
            return
        }

        val pendingResult = goAsync()
        PairingNotificationHelper.updateResult(context, "127.0.0.1:$port 페어링 시도 중...")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val manager = KotoriAdbConnectionManager.getInstance(context)
                val ok = manager.pair("127.0.0.1", port, code)
                if (ok) {
                    PairingNotificationHelper.updateResult(context, "페어링 성공! 이제 Kotori 앱으로 돌아가서 Activate 해.")
                } else {
                    PairingNotificationHelper.updateResult(context, "페어링 실패. 코드나 포트를 다시 확인해 줘.")
                }
            } catch (e: Exception) {
                PairingNotificationHelper.updateResult(context, "에러: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
