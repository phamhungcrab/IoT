package vn.edu.hust.smarthome.ui.screens.devices

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.domain.model.BleDiscoveredDevice
import vn.edu.hust.smarthome.domain.model.DeviceQrPayload
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.ProvisionedDeviceCredentials
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProvisionDeviceWizardDialog(
    wizard: ProvisionWizardState,
    writableHomes: List<HomeMembership>,
    roomsForTargetHome: List<RoomInfo>,
    bleAvailable: Boolean,
    hasBlePermissions: Boolean,
    isBluetoothEnabled: Boolean,
    onSelectHome: (Long) -> Unit,
    onSelectMode: (ProvisionMode) -> Unit,
    onUpdateSerial: (String) -> Unit,
    onOpenQrScanner: () -> Unit,
    onCloseQrScanner: () -> Unit,
    onQrParsed: (DeviceQrPayload) -> Unit,
    onRequestChallenge: () -> Unit,
    onGoToStep: (Int) -> Unit,
    onUpdateDeviceName: (String) -> Unit,
    onSelectRoom: (Long?) -> Unit,
    onPastePayloadJson: (String) -> Unit,
    onToggleManualFields: (Boolean) -> Unit,
    onUpdateManualField: ((ProvisionWizardState) -> ProvisionWizardState) -> Unit,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onConnectAndAttestBle: (BleDiscoveredDevice) -> Unit,
    onUpdateWifiSsid: (String) -> Unit,
    onUpdateWifiPassword: (String) -> Unit,
    onRegisterAndSendBleConfig: () -> Unit,
    onBlePermissionResult: (Boolean) -> Unit,
    onSubmitRegister: () -> Unit,
    onDismiss: () -> Unit,
    onCopiedFeedback: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val context = LocalContext.current

    if (wizard.isQrScannerOpen) {
        QrScannerDialog(
            onQrParsed = onQrParsed,
            onDismiss = onCloseQrScanner
        )
    }

    AlertDialog(
        onDismissRequest = {
            if (!wizard.isRequestingChallenge && !wizard.isRegistering && !wizard.isNonCancellableBleBusy) {
                onDismiss()
            }
        },
        title = {
            Column {
                Text("Cài đặt thiết bị mới")
                Text(
                    text = if (wizard.step == 1) {
                        if (wizard.mode == ProvisionMode.BLE) {
                            "Bước 1/2: Quét mã QR hoặc kết nối Bluetooth"
                        } else {
                            "Bước 1/2: Lấy mã xác thực cho thiết bị"
                        }
                    } else {
                        if (wizard.mode == ProvisionMode.BLE) {
                            "Bước 2/2: Đặt tên, chọn phòng và cấu hình Wi-Fi"
                        } else {
                            "Bước 2/2: Đặt tên và hoàn tất cài đặt"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                if (!wizard.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = CornerTokens.Input,
                        color = semantic.alertContainer,
                        contentColor = semantic.onAlertContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = wizard.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(SpacingTokens.sm)
                        )
                    }
                }

                if (wizard.step == 1 && writableHomes.size > 1) {
                    Text(
                        text = "Chọn nhà để thêm thiết bị",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        writableHomes.distinctBy { it.homeId }.forEach { home ->
                            FilterChip(
                                selected = wizard.targetHomeId == home.homeId,
                                onClick = { onSelectHome(home.homeId) },
                                enabled = !wizard.isRequestingChallenge && !wizard.isRegistering && !wizard.isBleBusy,
                                label = { Text(home.homeName) },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    FilterChip(
                        selected = wizard.mode == ProvisionMode.BLE,
                        onClick = { onSelectMode(ProvisionMode.BLE) },
                        enabled = !wizard.isRegistering && !wizard.isBleBusy,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Bluetooth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Bluetooth") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                    FilterChip(
                        selected = wizard.mode == ProvisionMode.MANUAL,
                        onClick = { onSelectMode(ProvisionMode.MANUAL) },
                        enabled = !wizard.isRegistering && !wizard.isBleBusy,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Thủ công") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }

                if (wizard.step == 1) {
                    OutlinedTextField(
                        value = wizard.serialNumber,
                        onValueChange = onUpdateSerial,
                        enabled = !wizard.isRequestingChallenge && !wizard.isBleBusy,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Số sê-ri thiết bị") },
                        placeholder = { Text("Ví dụ: SMARTHOME-001") }
                    )

                    FilledTonalButton(
                        onClick = onOpenQrScanner,
                        enabled = !wizard.isRequestingChallenge && !wizard.isBleBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Quét mã QR trên thiết bị")
                    }

                    if (!wizard.scannedModelCode.isNullOrBlank() || !wizard.scannedCertSerialHex.isNullOrBlank()) {
                        Surface(
                            shape = CornerTokens.Input,
                            color = scheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(SpacingTokens.sm),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                wizard.scannedModelCode?.let { mc ->
                                    Text(
                                        text = "Dòng thiết bị: $mc",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSurface
                                    )
                                }
                                wizard.scannedCertSerialHex?.let { certSn ->
                                    Text(
                                        text = "Mã chứng thư: $certSn",
                                        style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (wizard.mode == ProvisionMode.BLE) {
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                        BleProvisioningPanel(
                            wizard = wizard,
                            bleAvailable = bleAvailable,
                            hasBlePermissions = hasBlePermissions,
                            isBluetoothEnabled = isBluetoothEnabled,
                            onStartScan = onStartBleScan,
                            onStopScan = onStopBleScan,
                            onConnectAndAttest = onConnectAndAttestBle,
                            onUpdateWifiSsid = onUpdateWifiSsid,
                            onUpdateWifiPassword = onUpdateWifiPassword,
                            onRegisterAndSendConfig = onRegisterAndSendBleConfig,
                            onPermissionResult = onBlePermissionResult
                        )
                    } else {
                        FilledTonalButton(
                            onClick = onRequestChallenge,
                            enabled = !wizard.isRequestingChallenge && wizard.serialNumber.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            if (wizard.isRequestingChallenge) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Lấy mã xác thực")
                        }

                        if (wizard.nonce.isNotBlank()) {
                            Surface(
                                shape = CornerTokens.Input,
                                color = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(SpacingTokens.sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                                ) {
                                    Text(
                                        text = "Mã xác thực (hiệu lực ${wizard.expiresInSeconds} giây):",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = wizard.nonce,
                                        style = MaterialTheme.typography.bodyMedium.tabularFigures(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.primary
                                    )
                                    val signCommand = "PKI_SIGN ${wizard.nonce}"
                                    FilledTonalButton(
                                        onClick = {
                                            copyText(context, "Lệnh xác thực thiết bị", signCommand)
                                            onCopiedFeedback("Đã sao chép lệnh xác thực.")
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Sao chép lệnh xác thực")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = wizard.deviceName,
                        onValueChange = onUpdateDeviceName,
                        enabled = !wizard.isRegistering && !wizard.isBleBusy,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Tên thiết bị") },
                        placeholder = { Text("Ví dụ: Cảm biến phòng khách") }
                    )

                    Text(
                        text = "Chọn phòng lắp đặt",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                    ) {
                        FilterChip(
                            selected = wizard.selectedRoomId == null,
                            onClick = { onSelectRoom(null) },
                            enabled = !wizard.isRegistering && !wizard.isBleBusy,
                            label = { Text("Chưa xếp phòng") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        roomsForTargetHome.distinctBy { it.id }.forEach { room ->
                            FilterChip(
                                selected = wizard.selectedRoomId == room.id,
                                onClick = { onSelectRoom(room.id) },
                                enabled = !wizard.isRegistering && !wizard.isBleBusy,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.MeetingRoom,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(room.name) },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                        }
                    }

                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                    if (wizard.mode == ProvisionMode.BLE) {
                        BleProvisioningPanel(
                            wizard = wizard,
                            bleAvailable = bleAvailable,
                            hasBlePermissions = hasBlePermissions,
                            isBluetoothEnabled = isBluetoothEnabled,
                            onStartScan = onStartBleScan,
                            onStopScan = onStopBleScan,
                            onConnectAndAttest = onConnectAndAttestBle,
                            onUpdateWifiSsid = onUpdateWifiSsid,
                            onUpdateWifiPassword = onUpdateWifiPassword,
                            onRegisterAndSendConfig = onRegisterAndSendBleConfig,
                            onPermissionResult = onBlePermissionResult
                        )
                    } else {
                        OutlinedTextField(
                            value = wizard.pastedDeviceJson,
                            onValueChange = onPastePayloadJson,
                            enabled = !wizard.isRegistering,
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 5,
                            label = { Text("Dán dữ liệu xác thực từ thiết bị") },
                            placeholder = { Text("Dán nội dung xác thực thu được từ thiết bị…") }
                        )

                        if (wizard.hasParsedCompletePayload) {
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
                                        text = "Đã nhận diện đầy đủ thông tin xác thực của thiết bị.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurface
                                    )
                                }
                            }
                        }

                        TextButton(
                            onClick = { onToggleManualFields(!wizard.showManualFields) },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Text(
                                if (wizard.showManualFields) {
                                    "Ẩn nhập chi tiết"
                                } else {
                                    "Nhập chi tiết từng mục"
                                }
                            )
                        }

                        if (wizard.showManualFields) {
                            OutlinedTextField(
                                value = wizard.nonce,
                                onValueChange = { v ->
                                    onUpdateManualField { it.copy(nonce = v, errorMessage = null) }
                                },
                                enabled = !wizard.isRegistering,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Mã xác thực") }
                            )
                            OutlinedTextField(
                                value = wizard.deviceCert,
                                onValueChange = { v ->
                                    onUpdateManualField { it.copy(deviceCert = v, errorMessage = null) }
                                },
                                enabled = !wizard.isRegistering,
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                maxLines = 4,
                                label = { Text("Chứng thư thiết bị") }
                            )
                            OutlinedTextField(
                                value = wizard.intermediateCert,
                                onValueChange = { v ->
                                    onUpdateManualField {
                                        it.copy(intermediateCert = v, errorMessage = null)
                                    }
                                },
                                enabled = !wizard.isRegistering,
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                maxLines = 3,
                                label = { Text("Chứng thư trung gian (tùy chọn)") }
                            )
                            OutlinedTextField(
                                value = wizard.signature,
                                onValueChange = { v ->
                                    onUpdateManualField { it.copy(signature = v, errorMessage = null) }
                                },
                                enabled = !wizard.isRegistering,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Chữ ký xác thực") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                wizard.step == 1 && (
                    wizard.mode == ProvisionMode.MANUAL ||
                        (wizard.hasParsedCompletePayload && wizard.bleConnectedDevice != null)
                    ) -> {
                    Button(
                        onClick = { onGoToStep(2) },
                        enabled = !wizard.isRequestingChallenge && !wizard.isBleBusy,
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Text("Tiếp tục")
                    }
                }
                wizard.step == 2 && wizard.mode == ProvisionMode.MANUAL -> {
                    Button(
                        onClick = onSubmitRegister,
                        enabled = !wizard.isRegistering,
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        if (wizard.isRegistering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Hoàn tất thêm thiết bị")
                    }
                }
                else -> {}
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                if (wizard.step == 2) {
                    OutlinedButton(
                        onClick = { onGoToStep(1) },
                        enabled = !wizard.isRegistering && !wizard.isBleBusy,
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Text("Quay lại")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !wizard.isRequestingChallenge &&
                        !wizard.isRegistering &&
                        !wizard.isNonCancellableBleBusy,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text(stringResource(R.string.ui_action_cancel))
                }
            }
        }
    )
}

@Composable
internal fun IssuedDeviceTokenDialog(
    title: String,
    deviceLabel: String,
    accessToken: String,
    mqttEndpoint: String,
    onDismiss: () -> Unit,
    onCopiedFeedback: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                Text(
                    text = "Thiết bị \"$deviceLabel\" đã được tạo. Hãy sao chép mã kết nối bên dưới để cấu hình cho thiết bị.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )

                Surface(
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Text(
                            text = "Mã kết nối thiết bị",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant
                        )
                        Text(
                            text = accessToken,
                            style = MaterialTheme.typography.titleMedium.tabularFigures(),
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary
                        )
                        if (mqttEndpoint.isNotBlank()) {
                            Text(
                                text = "Máy chủ kết nối: $mqttEndpoint",
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }

                FilledTonalButton(
                    onClick = {
                        copyText(context, "Mã kết nối thiết bị", accessToken)
                        onCopiedFeedback("Đã sao chép mã kết nối thiết bị.")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sao chép mã kết nối")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text(stringResource(R.string.ui_action_close))
            }
        }
    )
}

internal fun IssuedDeviceTokenFromCredentials(
    credentials: ProvisionedDeviceCredentials,
    deviceName: String,
    onDismiss: () -> Unit,
    onCopiedFeedback: (String) -> Unit
): @Composable () -> Unit = {
    IssuedDeviceTokenDialog(
        title = "Đã thêm thiết bị thành công",
        deviceLabel = deviceName.ifBlank { credentials.serialNumber },
        accessToken = credentials.accessToken,
        mqttEndpoint = "${credentials.mqttHost}:${credentials.mqttPort}",
        onDismiss = onDismiss,
        onCopiedFeedback = onCopiedFeedback
    )
}

private fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
