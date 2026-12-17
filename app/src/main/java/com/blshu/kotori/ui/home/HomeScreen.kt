package com.blshu.kotori.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.blshu.kotori.adb.AdbManager
import com.blshu.kotori.adb.KotoriAdbConnectionManager
import com.blshu.kotori.adb.PairingNotificationHelper
import com.blshu.kotori.model.KotoriStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val adbManager = remember { AdbManager(context.applicationContext) }
    val adbConnectionManager = remember { KotoriAdbConnectionManager.getInstance(context) }

    var uiState by remember { mutableStateOf(HomeUiState()) }
    var showPairingDialog by remember { mutableStateOf(false) }
    var pairingScanJob by remember { mutableStateOf<Job?>(null) }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // 알림 권한 요청 런처 (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            uiState = uiState.copy(logs = uiState.logs + "Notification permission granted.")
        } else {
            uiState = uiState.copy(logs = uiState.logs + "WARN: Notification permission denied. Use manual dialog instead.")
        }
    }

    LaunchedEffect(uiState.logs.size) {
        if (uiState.logs.isNotEmpty()) {
            listState.animateScrollToItem(uiState.logs.lastIndex)
        }
    }

    // 화면 사라질 때 페어링 스캔 정리
    DisposableEffect(Unit) {
        onDispose { pairingScanJob?.cancel() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 헤더 & 상태 배지
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Kotori",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            StatusBadge(status = uiState.status)
        }

        // 실시간 로그 콘솔
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF111318))
                .padding(14.dp)
        ) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(uiState.logs) { line ->
                    Text(
                        text = line,
                        color = Color(0xFFD6E2F0),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
            }
        }

        val isRunning = uiState.status is KotoriStatus.Running
        val isActive = uiState.status is KotoriStatus.Active
        val isListeningForPairing = pairingScanJob?.isActive == true

        // 1) 알림 기반 페어링 버튼
        OutlinedButton(
            onClick = {
                if (isListeningForPairing) {
                    pairingScanJob?.cancel()
                    pairingScanJob = null
                    uiState = uiState.copy(logs = uiState.logs + "Pairing listener stopped.")
                    return@OutlinedButton
                }

                // Android 13 이상이면 알림 권한 체크
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        return@OutlinedButton
                    }
                }

                uiState = uiState.copy(
                    logs = uiState.logs + "Listening for pairing service (_adb-tls-pairing._tcp)... Open Wireless debugging -> Pair with code."
                )
                pairingScanJob = scope.launch {
                    try {
                        adbManager.discoverAdbServices(pairingMode = true).collect { service ->
                            PairingNotificationHelper.showPairingNotification(context, service.port)
                            uiState = uiState.copy(
                                logs = uiState.logs + "Pairing port detected: ${service.port} (check notification!)"
                            )
                        }
                    } catch (e: Exception) {
                        uiState = uiState.copy(
                            logs = uiState.logs + "Pairing listener stopped: ${e.message}"
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                if (isListeningForPairing) "페어링 알림 대기 중... (눌러서 중지)"
                else "알림으로 페어링 시작"
            )
        }

        // 2) 수동 페어링 다이얼로그 버튼 (분할 화면용 백업)
        TextButton(
            onClick = { showPairingDialog = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("직접 포트/코드 입력하기")
        }

        // 3) Activate (실제 TLS connect 시도) 버튼
        Button(
            onClick = {
                if (isActive) {
                    scope.launch {
                        val stopResult = com.blshu.kotori.api.KotoriApi.stop()
                        uiState = HomeUiState(
                            logs = listOf(
                                if (stopResult.ok) "kotori-d stopped (${stopResult.output})."
                                else "Stop failed or already stopped: ${stopResult.output}"
                            )
                        )
                    }
                } else {
                    scope.launch {
                        uiState = uiState.copy(
                            status = KotoriStatus.Running("Discovering"),
                            logs = listOf(
                                "Starting Kotori activation...",
                                "[1/3] Scanning wireless ADB port (mDNS)..."
                            )
                        )

                        val service = try {
                            withTimeoutOrNull(8_000L) {
                                adbManager.discoverAdbServices(pairingMode = false).first()
                            }
                        } catch (e: Exception) {
                            uiState = uiState.copy(
                                status = KotoriStatus.Error(e.message ?: "Discovery failed"),
                                logs = uiState.logs + "ERROR: ${e.message}"
                            )
                            return@launch
                        }

                        if (service == null) {
                            uiState = uiState.copy(
                                status = KotoriStatus.Error("Wireless ADB not found"),
                                logs = uiState.logs + "ERROR: Turn on Wireless debugging first."
                            )
                            return@launch
                        }

                        uiState = uiState.copy(
                            status = KotoriStatus.Running("Connecting"),
                            logs = uiState.logs + listOf(
                                "[1/3] Found: ${service.host}:${service.port}",
                                "[2/3] Performing TLS handshake with adbd..."
                            )
                        )

                        val connected = withContext(Dispatchers.IO) {
                            try {
                                adbConnectionManager.connect("127.0.0.1", service.port)
                            } catch (e: Exception) {
                                false
                            }
                        }

                        if (connected) {
                            uiState = uiState.copy(
                                status = KotoriStatus.Running("Launching daemon"),
                                logs = uiState.logs + listOf(
                                    "[2/3] TLS connected!",
                                    "[3/3] Launching kotori-d daemon..."
                                )
                            )

                            val launchResult = com.blshu.kotori.daemon.DaemonLauncher(context).launch()
                            kotlinx.coroutines.delay(500) // 데몬 소켓 열릴 때까지 살짝 대기
                            val pingResult = com.blshu.kotori.api.KotoriApi.ping()

                            uiState = uiState.copy(
                                status = if (pingResult.ok) KotoriStatus.Active(uid = 2000) else KotoriStatus.Error("Ping failed"),
                                logs = uiState.logs + listOf(
                                    launchResult.getOrElse { "Launch ERROR: ${it.message}" },
                                    if (pingResult.ok) pingResult.output else "Ping ERROR: ${pingResult.output}"
                                )
                            )
                        } else {
                            uiState = uiState.copy(
                                status = KotoriStatus.Error("TLS failed"),
                                logs = uiState.logs + "ERROR: Connection failed. Pair this device first!"
                            )
                        }
                    }
                }
            },
            enabled = !isRunning,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                text = when {
                    isRunning -> "Connecting..."
                    isActive -> "Stop Daemon"
                    else -> "Activate Kotori"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (showPairingDialog) {
        PairingDialog(
            onDismiss = { showPairingDialog = false },
            onPairClick = { port, code ->
                showPairingDialog = false
                uiState = uiState.copy(
                    logs = uiState.logs + "Manual pairing -> 127.0.0.1:$port..."
                )
                scope.launch(Dispatchers.IO) {
                    val result = try {
                        adbConnectionManager.pair("127.0.0.1", port, code)
                    } catch (e: Exception) {
                        false
                    }
                    withContext(Dispatchers.Main) {
                        uiState = uiState.copy(
                            logs = uiState.logs + if (result) {
                                "Manual pairing SUCCESS!"
                            } else {
                                "Manual pairing FAILED. Check port & 6-digit code."
                            }
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun StatusBadge(status: KotoriStatus) {
    val (label, bgColor, textColor) = when (status) {
        is KotoriStatus.Inactive -> Triple("Inactive", Color(0xFF2C2F36), Color(0xFFAEB4C0))
        is KotoriStatus.Running -> Triple("Working...", Color(0xFF3A301A), Color(0xFFF5C451))
        is KotoriStatus.Active -> Triple("Connected", Color(0xFF153424), Color(0xFF4ADE80))
        is KotoriStatus.Error -> Triple("Error", Color(0xFF3B1B1E), Color(0xFFF87171))
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun PairingDialog(
    initialPort: String = "",
    onDismiss: () -> Unit,
    onPairClick: (port: Int, code: String) -> Unit
) {
    var portText by remember { mutableStateOf(initialPort) }
    var codeText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("무선 디버깅 페어링") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit) },
                    label = { Text("페어링 포트 (예: 37123)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { if (it.length <= 6) codeText = it.filter(Char::isDigit) },
                    label = { Text("6자리 페어링 코드") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val port = portText.toIntOrNull() ?: return@Button
                    onPairClick(port, codeText)
                },
                enabled = portText.isNotEmpty() && codeText.length == 6
            ) {
                Text("페어링")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}
