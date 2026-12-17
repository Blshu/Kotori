package com.blshu.kotori.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class AdbService(
    val name: String,
    val host: String,
    val port: Int,
    val isPairing: Boolean
)

class AdbManager(context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager

    // 무선 디버깅 연결 포트 (_adb-tls-connect._tcp) 또는 페어링 포트 (_adb-tls-pairing._tcp) 탐색
    fun discoverAdbServices(pairingMode: Boolean = false): Flow<AdbService> = callbackFlow {
        val serviceType = if (pairingMode) {
            "_adb-tls-pairing._tcp."
        } else {
            "_adb-tls-connect._tcp."
        }

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                close(IllegalStateException("mDNS discovery failed: $errorCode"))
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(service: NsdServiceInfo) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val host = serviceInfo.host?.hostAddress ?: return
                        trySend(
                            AdbService(
                                name = serviceInfo.serviceName,
                                host = host,
                                port = serviceInfo.port,
                                isPairing = pairingMode
                            )
                        )
                    }
                })
            }
        }

        nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)

        awaitClose {
            try {
                nsdManager.stopServiceDiscovery(discoveryListener)
            } catch (_: Exception) {
            }
        }
    }
}
