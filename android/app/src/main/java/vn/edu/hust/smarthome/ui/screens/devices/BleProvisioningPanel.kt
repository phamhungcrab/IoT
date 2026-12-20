package vn.edu.hust.smarthome.ui.screens.devices

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.core.ble.BleProvisioningClient
import vn.edu.hust.smarthome.domain.model.BleDiscoveredDevice
import vn.edu.hust.smarthome.domain.model.BleProvisionPhase
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@Composable
internal fun BleProvisioningPanel(
    wizard: ProvisionWizardState,
    bleAvailable: Boolean,
    hasBlePermissions: Boolean,
    isBluetoothEnabled: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectAndAttest: (BleDiscoveredDevice) -> Unit,
    onUpdateWifiSsid: (String) -> Unit,
    onUpdateWifiPassword: (String) -> Unit,
    onRegisterAndSendConfig: () -> Unit,
    onPermissionResult: (Boolean) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    var showWifiPassword by remember { mutableStateOf(false) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        onPermissionResult(allGranted)
        if (allGranted) {
            onStartScan()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onStartScan()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
        if (!bleAvailable) {
            Surface(
                shape = CornerTokens.Input,
                color = semantic.warningContainer,
                contentColor = semantic.onWarningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Thiết bị này không hỗ trợ Bluetooth Low Energy (BLE). Hãy dùng chế độ Thủ công (PKI_SIGN).",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(SpacingTokens.sm)
                )
            }
            return@Column
        }

        // Phase status chip
        if (wizard.blePhase != BleProvisionPhase.IDLE) {
            val isCompleted = wizard.blePhase == BleProvisionPhase.COMPLETED
            val isError = wizard.blePhase == BleProvisionPhase.ERROR
            Surface(
                shape = CornerTokens.Input,
                color = when {
                    isCompleted -> semantic.onlineContainer
                    isError -> semantic.alertContainer
                    else -> scheme.primaryContainer
                },
                contentColor = when {
                    isCompleted -> semantic.onOnlineContainer
                    isError -> semantic.onAlertContainer
                    else -> scheme.onPrimaryContainer
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(SpacingTokens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    if (isCompleted) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    } else if (wizard.isBleBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Bluetooth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = wizard.bleStatusMessage ?: wizard.blePhase.displayLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Scan controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            if (wizard.blePhase == BleProvisionPhase.SCANNING) {
                OutlinedButton(
                    onClick = onStopScan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Dừng quét Bluetooth")
                }
            } else {
                FilledTonalButton(
                    onClick = {
                        when {
                            !hasBlePermissions -> {
                                blePermissionLauncher.launch(BleProvisioningClient.requiredPermissions())
                            }
                            !isBluetoothEnabled -> {
                                val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                runCatching { enableBtLauncher.launch(intent) }
                            }
                            else -> onStartScan()
                        }
                    },
                    enabled = !wizard.isBleBusy && !wizard.isRegistering,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.BluetoothSearching,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        when {
                            !hasBlePermissions -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                "Cấp quyền Bluetooth & Quét"
                            } else {
                                "Cấp quyền Vị trí (BLE) & Quét"
                            }
                            !isBluetoothEnabled -> "Bật Bluetooth & Quét ESP32"
                            else -> "Quét thiết bị ESP32 gần đây"
                        }
                    )
                }
            }
        }

        // Discovered BLE devices
        if (wizard.bleDiscoveredDevices.isNotEmpty() && !wizard.hasParsedCompletePayload) {
            Text(
                text = "Thiết bị SmartHome tìm thấy (${wizard.bleDiscoveredDevices.size}):",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant
            )
            wizard.bleDiscoveredDevices.distinctBy { it.address }.forEach { dev ->
                val matchesQrSerial = wizard.serialNumber.isNotBlank() &&
                    dev.serialHint.equals(wizard.serialNumber.trim(), ignoreCase = true)
                Surface(
                    shape = CornerTokens.Input,
                    color = if (matchesQrSerial) scheme.primaryContainer.copy(alpha = 0.45f) else scheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (matchesQrSerial) scheme.primary else scheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dev.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${dev.address} • ${dev.rssi} dBm" +
                                    if (matchesQrSerial) " • Khớp QR" else "",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onConnectAndAttest(dev) },
                            enabled = !wizard.isBleBusy && !wizard.isRegistering,
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Text("Kết nối")
                        }
                    }
                }
            }
        } else if (wizard.blePhase == BleProvisionPhase.IDLE && !wizard.hasParsedCompletePayload) {
            Text(
                text = "Đưa điện thoại lại gần ESP32 đang ở chế độ cài đặt (tên phát sóng bắt đầu bằng SmartHome-). " +
                    "Lưu ý: Android Emulator không hỗ trợ Bluetooth thật.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }

        // Once attested over BLE, collect Wi-Fi credentials & complete registration + config push
        if (wizard.hasParsedCompletePayload && wizard.bleConnectedDevice != null) {
            Surface(
                shape = CornerTokens.Input,
                color = semantic.onlineContainer,
                contentColor = semantic.onOnlineContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(SpacingTokens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Đã xác thực chứng chỉ X.509 từ ${wizard.bleConnectedDevice.name}. Nhập Wi-Fi để nạp vào mạch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurface
                    )
                }
            }

            OutlinedTextField(
                value = wizard.wifiSsid,
                onValueChange = onUpdateWifiSsid,
                enabled = !wizard.isBleBusy && !wizard.isRegistering,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null) },
                label = { Text("Tên mạng Wi-Fi (SSID 2.4GHz)") }
            )

            OutlinedTextField(
                value = wizard.wifiPassword,
                onValueChange = onUpdateWifiPassword,
                enabled = !wizard.isBleBusy && !wizard.isRegistering,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (showWifiPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(
                        onClick = { showWifiPassword = !showWifiPassword },
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = if (showWifiPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showWifiPassword) "Ẩn mật khẩu Wi-Fi" else "Hiện mật khẩu Wi-Fi"
                        )
                    }
                },
                label = { Text("Mật khẩu Wi-Fi (để trống nếu không có)") }
            )

            Button(
                onClick = onRegisterAndSendConfig,
                enabled = !wizard.isBleBusy && !wizard.isRegistering &&
                    wizard.wifiSsid.isNotBlank() && wizard.deviceName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (wizard.isBleBusy || wizard.isRegistering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Đăng ký & Nạp Wi-Fi qua BLE")
            }
        }
    }
}
