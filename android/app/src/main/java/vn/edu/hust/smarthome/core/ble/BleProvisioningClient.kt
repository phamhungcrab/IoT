package vn.edu.hust.smarthome.core.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import vn.edu.hust.smarthome.domain.model.BleAttestationResult
import vn.edu.hust.smarthome.domain.model.BleDeviceInfo
import vn.edu.hust.smarthome.domain.model.BleDiscoveredDevice
import vn.edu.hust.smarthome.domain.model.BleProvisionConfigPayload
import vn.edu.hust.smarthome.domain.model.BleProvisionErrorCode
import vn.edu.hust.smarthome.domain.model.BleProvisionException

/**
 * Android BLE GATT provisioning client matching synced firmware commit `44de425` 1:1.
 * Strict rules:
 * - Zero logging of Wi-Fi password or device access_token.
 * - Sequential GATT operations serialized via [Mutex].
 * - Always closes [BluetoothGatt] on disconnect, error, or coroutine cancellation.
 */
class BleProvisioningClient(
    private val context: Context
) {
    private val appContext = context.applicationContext

    fun hasBlePermissions(): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothSupported(): Boolean = bluetoothAdapter() != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter()?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun scanDevices(timeoutMs: Long = 12_000L): Flow<List<BleDiscoveredDevice>> = callbackFlow {
        val adapter = bluetoothAdapter()
            ?: run {
                close(
                    BleProvisionException(
                        BleProvisionErrorCode.BLUETOOTH_UNAVAILABLE,
                        "Thiết bị này không hỗ trợ Bluetooth Low Energy (BLE)."
                    )
                )
                return@callbackFlow
            }
        if (!hasBlePermissions()) {
            close(
                BleProvisionException(
                    BleProvisionErrorCode.PERMISSION_MISSING,
                    "Chưa được cấp quyền quét Bluetooth."
                )
            )
            return@callbackFlow
        }
        if (!adapter.isEnabled) {
            close(
                BleProvisionException(
                    BleProvisionErrorCode.BLUETOOTH_OFF,
                    "Vui lòng bật Bluetooth để tìm thiết bị ESP32."
                )
            )
            return@callbackFlow
        }
        val scanner = adapter.bluetoothLeScanner
            ?: run {
                close(
                    BleProvisionException(
                        BleProvisionErrorCode.BLUETOOTH_UNAVAILABLE,
                        "Không truy cập được bộ quét BLE trên thiết bị."
                    )
                )
                return@callbackFlow
            }

        val found = ConcurrentHashMap<String, BleDiscoveredDevice>()
        val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val addr = device.address ?: return
                val record = result.scanRecord
                val localName = record?.deviceName ?: runCatching { device.name }.getOrNull().orEmpty()
                val matchesService = record?.serviceUuids?.any {
                    it.uuid == BleProvisioningProtocol.SERVICE_UUID
                } == true
                val matchesPrefix = localName.startsWith(BleProvisioningProtocol.ADV_NAME_PREFIX)
                if (!matchesService && !matchesPrefix) return

                val serialHint = BleProvisioningProtocol.serialHintFromAdvertisedName(localName)
                val entry = BleDiscoveredDevice(
                    address = addr,
                    name = localName.ifBlank { "SmartHome ESP32" },
                    serialHint = serialHint,
                    rssi = result.rssi
                )
                found[addr] = entry
                trySend(found.values.sortedByDescending { it.rssi })
            }

            override fun onScanFailed(errorCode: Int) {
                close(
                    BleProvisionException(
                        BleProvisionErrorCode.GATT_ERROR,
                        "Quét Bluetooth thất bại (mã lỗi $errorCode)."
                    )
                )
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(BleProvisioningProtocol.SERVICE_UUID))
            .build()

        val started = runCatching {
            // Unfiltered scan fallback guarantees ESP32 devices whose adv packet omits full 128-bit UUID still appear
            scanner.startScan(null, settings, scanCallback)
        }.isSuccess
        if (!started) {
            runCatching { scanner.startScan(listOf(filter), settings, scanCallback) }.onFailure {
                close(
                    BleProvisionException(
                        BleProvisionErrorCode.GATT_ERROR,
                        "Không thể bắt đầu quét BLE.",
                        it
                    )
                )
                return@callbackFlow
            }
        }

        awaitClose {
            runCatching { scanner.stopScan(scanCallback) }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(address: String): BleProvisionSession {
        val adapter = bluetoothAdapter()
            ?: throw BleProvisionException(
                BleProvisionErrorCode.BLUETOOTH_UNAVAILABLE,
                "Thiết bị không hỗ trợ BLE."
            )
        if (!hasBlePermissions()) {
            throw BleProvisionException(
                BleProvisionErrorCode.PERMISSION_MISSING,
                "Chưa được cấp quyền kết nối Bluetooth."
            )
        }
        if (!adapter.isEnabled) {
            throw BleProvisionException(
                BleProvisionErrorCode.BLUETOOTH_OFF,
                "Vui lòng bật Bluetooth trước khi kết nối."
            )
        }
        val remote = runCatching { adapter.getRemoteDevice(address) }.getOrElse {
            throw BleProvisionException(
                BleProvisionErrorCode.CONNECT_FAILED,
                "Địa chỉ Bluetooth thiết bị không hợp lệ.",
                it
            )
        }

        val session = BleProvisionSession(appContext)
        try {
            session.openAndDiscover(remote)
            return session
        } catch (t: Throwable) {
            session.close()
            if (t is BleProvisionException) throw t
            throw BleProvisionException(
                BleProvisionErrorCode.CONNECT_FAILED,
                "Không thể kết nối BLE với thiết bị: ${t.message ?: t.javaClass.simpleName}",
                t
            )
        }
    }

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    companion object {
        fun requiredPermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    android.Manifest.permission.BLUETOOTH_SCAN,
                    android.Manifest.permission.BLUETOOTH_CONNECT
                )
            } else {
                arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
            }
    }
}

@SuppressLint("MissingPermission")
class BleProvisionSession internal constructor(
    private val appContext: Context
) : AutoCloseable {
    private val opMutex = Mutex()
    private var gatt: BluetoothGatt? = null
    private var negotiatedMtu: Int = 23

    @Volatile
    private var closed = false
    private var connectDeferred: CompletableDeferred<Unit>? = null
    private var mtuDeferred: CompletableDeferred<Int>? = null
    private var discoverDeferred: CompletableDeferred<Unit>? = null
    private var readDeferred: CompletableDeferred<ByteArray>? = null
    private var writeDeferred: CompletableDeferred<Unit>? = null
    private var descriptorWriteDeferred: CompletableDeferred<Unit>? = null

    @Volatile
    private var signatureNotifyDeferred: CompletableDeferred<String>? = null
    @Volatile
    private var statusNotifyDeferred: CompletableDeferred<String>? = null
    @Volatile
    private var lastStatusValue: String = ""

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                val err = BleProvisionException(
                    BleProvisionErrorCode.CONNECT_FAILED,
                    "Kết nối BLE bị ngắt (status=$status)."
                )
                failAllPending(err)
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> connectDeferred?.complete(Unit)
                BluetoothProfile.STATE_DISCONNECTED -> {
                    failAllPending(
                        BleProvisionException(
                            BleProvisionErrorCode.CONNECT_FAILED,
                            "Thiết bị ESP32 đã ngắt kết nối Bluetooth."
                        )
                    )
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                negotiatedMtu = mtu
            }
            mtuDeferred?.complete(negotiatedMtu)
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                discoverDeferred?.complete(Unit)
            } else {
                discoverDeferred?.completeExceptionally(
                    BleProvisionException(
                        BleProvisionErrorCode.GATT_ERROR,
                        "Không khám phá được dịch vụ BLE (status=$status)."
                    )
                )
            }
        }

        @Deprecated("Legacy API < 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: ByteArray(0)
            handleReadCallback(status, value)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            handleReadCallback(status, value)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                writeDeferred?.complete(Unit)
            } else {
                writeDeferred?.completeExceptionally(
                    BleProvisionException(
                        BleProvisionErrorCode.GATT_ERROR,
                        "Ghi dữ liệu BLE thất bại (status=$status)."
                    )
                )
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                descriptorWriteDeferred?.complete(Unit)
            } else {
                descriptorWriteDeferred?.completeExceptionally(
                    BleProvisionException(
                        BleProvisionErrorCode.GATT_ERROR,
                        "Bật thông báo BLE thất bại (status=$status)."
                    )
                )
            }
        }

        @Deprecated("Legacy API < 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            handleNotifyCallback(characteristic.uuid, value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleNotifyCallback(characteristic.uuid, value)
        }
    }

    internal suspend fun openAndDiscover(device: android.bluetooth.BluetoothDevice) {
        val cDeferred = CompletableDeferred<Unit>().also { connectDeferred = it }
        gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(appContext, false, gattCallback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(appContext, false, gattCallback)
        } ?: throw BleProvisionException(
            BleProvisionErrorCode.CONNECT_FAILED,
            "Không khởi tạo được kết nối GATT."
        )

        withTimeout(CONNECT_TIMEOUT_MS) { cDeferred.await() }

        // Best-effort MTU negotiation to 512 bytes (matches NimBLEDevice::setMTU(512) on ESP32)
        runCatching {
            val mDeferred = CompletableDeferred<Int>().also { mtuDeferred = it }
            if (gatt?.requestMtu(BleProvisioningProtocol.REQUESTED_MTU) == true) {
                withTimeout(3_000L) { mDeferred.await() }
            }
        }

        val dDeferred = CompletableDeferred<Unit>().also { discoverDeferred = it }
        if (gatt?.discoverServices() != true) {
            throw BleProvisionException(
                BleProvisionErrorCode.GATT_ERROR,
                "Không thể yêu cầu danh sách dịch vụ BLE."
            )
        }
        withTimeout(OPERATION_TIMEOUT_MS) { dDeferred.await() }

        val service = gatt?.getService(BleProvisioningProtocol.SERVICE_UUID)
            ?: throw BleProvisionException(
                BleProvisionErrorCode.SERVICE_NOT_FOUND,
                "Thiết bị này không có dịch vụ cài đặt SmartHome BLE."
            )
        if (service.getCharacteristic(BleProvisioningProtocol.CHAR_DEVICE_INFO_UUID) == null) {
            throw BleProvisionException(
                BleProvisionErrorCode.SERVICE_NOT_FOUND,
                "Dịch vụ BLE trên thiết bị chưa tương thích firmware hiện tại."
            )
        }
    }

    suspend fun readDeviceInfo(): BleDeviceInfo = opMutex.withLock {
        val raw = readChar(BleProvisioningProtocol.CHAR_DEVICE_INFO_UUID)
        BleProvisioningProtocol.parseDeviceInfoJson(raw)
    }

    suspend fun readCertificatesAndSignNonce(
        deviceInfo: BleDeviceInfo,
        nonce: String
    ): BleAttestationResult = opMutex.withLock {
        val devCertB64 = readChunkedCert(
            BleProvisioningProtocol.CHAR_DEVICE_CERT_UUID,
            deviceInfo.devChunks
        )
        val interCertB64 = if (deviceInfo.interChunks > 0) {
            readChunkedCert(
                BleProvisioningProtocol.CHAR_INTERMEDIATE_CERT_UUID,
                deviceInfo.interChunks
            )
        } else {
            ""
        }

        enableNotifications(BleProvisioningProtocol.CHAR_NONCE_SIGNATURE_UUID)
        enableNotifications(BleProvisioningProtocol.CHAR_PROVISION_STATUS_UUID)

        val sigDeferred = CompletableDeferred<String>().also { signatureNotifyDeferred = it }
        writeChar(
            BleProvisioningProtocol.CHAR_CHALLENGE_NONCE_UUID,
            BleProvisioningProtocol.encodeNonce(nonce)
        )

        val sig = runCatching {
            withTimeout(SIGN_TIMEOUT_MS) { sigDeferred.await() }
        }.getOrElse {
            readChar(BleProvisioningProtocol.CHAR_NONCE_SIGNATURE_UUID)
                .toString(StandardCharsets.US_ASCII)
                .trim()
        }

        if (sig.isBlank()) {
            val statusText = runCatching {
                readChar(BleProvisioningProtocol.CHAR_PROVISION_STATUS_UUID)
                    .toString(StandardCharsets.UTF_8)
                    .trim()
            }.getOrDefault(lastStatusValue)
            throw BleProvisionException(
                BleProvisionErrorCode.SIGNING_FAILED,
                "Thiết bị chưa ký được mã xác thực (trạng thái: ${statusText.ifBlank { "không rõ" }})."
            )
        }

        BleAttestationResult(
            deviceInfo = deviceInfo,
            deviceCertBase64 = devCertB64,
            intermediateCertBase64 = interCertB64,
            signatureBase64 = sig
        )
    }

    suspend fun writeProvisionConfigAndWaitStatus(payload: BleProvisionConfigPayload): String = opMutex.withLock {
        val bytes = BleProvisioningProtocol.buildProvisionConfigJson(payload)
        val chunks = BleProvisioningProtocol.splitConfigChunks(
            bytes = bytes,
            negotiatedMtu = negotiatedMtu
        )

        runCatching { enableNotifications(BleProvisioningProtocol.CHAR_PROVISION_STATUS_UUID) }
        val statusWaiter = CompletableDeferred<String>().also { statusNotifyDeferred = it }

        chunks.forEach { chunk ->
            writeChar(BleProvisioningProtocol.CHAR_PROVISION_CONFIG_UUID, chunk)
        }

        val status = runCatching {
            withTimeout(CONFIG_STATUS_TIMEOUT_MS) { statusWaiter.await() }
        }.getOrElse {
            runCatching {
                readChar(BleProvisioningProtocol.CHAR_PROVISION_STATUS_UUID)
                    .toString(StandardCharsets.UTF_8)
                    .trim()
            }.getOrDefault("SAVED_REBOOTING")
        }

        if (status.startsWith("ERROR", ignoreCase = true)) {
            throw BleProvisionException(
                BleProvisionErrorCode.PROTOCOL_ERROR,
                "Thiết bị từ chối cấu hình Wi-Fi/MQTT ($status)."
            )
        }
        status
    }

    private suspend fun readChunkedCert(charUuid: UUID, totalChunks: Int): String {
        val sb = StringBuilder()
        for (idx in 0 until totalChunks) {
            if (idx > 0) {
                writeChar(charUuid, BleProvisioningProtocol.encodeChunkIndex(idx))
            }
            val chunkBytes = readChar(charUuid)
            sb.append(chunkBytes.toString(StandardCharsets.US_ASCII))
        }
        return sb.toString()
    }

    private suspend fun readChar(charUuid: UUID): ByteArray {
        val activeGatt = requireActiveGatt()
        val ch = requireCharacteristic(activeGatt, charUuid)
        val deferred = CompletableDeferred<ByteArray>().also { readDeferred = it }
        if (!activeGatt.readCharacteristic(ch)) {
            throw BleProvisionException(
                BleProvisionErrorCode.GATT_ERROR,
                "Không gửi được lệnh đọc BLE."
            )
        }
        return withTimeout(OPERATION_TIMEOUT_MS) { deferred.await() }
    }

    private suspend fun writeChar(charUuid: UUID, data: ByteArray) {
        val activeGatt = requireActiveGatt()
        val ch = requireCharacteristic(activeGatt, charUuid)
        val deferred = CompletableDeferred<Unit>().also { writeDeferred = it }
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeGatt.writeCharacteristic(
                ch,
                data,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            ) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            ch.value = data
            @Suppress("DEPRECATION")
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            activeGatt.writeCharacteristic(ch)
        }
        if (!started) {
            throw BleProvisionException(
                BleProvisionErrorCode.GATT_ERROR,
                "Không gửi được dữ liệu BLE tới thiết bị."
            )
        }
        withTimeout(OPERATION_TIMEOUT_MS) { deferred.await() }
    }

    private suspend fun enableNotifications(charUuid: UUID) {
        val activeGatt = requireActiveGatt()
        val ch = requireCharacteristic(activeGatt, charUuid)
        activeGatt.setCharacteristicNotification(ch, true)
        val cccd = ch.getDescriptor(BleProvisioningProtocol.CCCD_UUID) ?: return
        val deferred = CompletableDeferred<Unit>().also { descriptorWriteDeferred = it }
        val enableBytes = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeGatt.writeDescriptor(cccd, enableBytes) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = enableBytes
            @Suppress("DEPRECATION")
            activeGatt.writeDescriptor(cccd)
        }
        if (started) {
            runCatching { withTimeout(OPERATION_TIMEOUT_MS) { deferred.await() } }
        }
    }

    private fun handleReadCallback(status: Int, value: ByteArray) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            readDeferred?.complete(value)
        } else {
            readDeferred?.completeExceptionally(
                BleProvisionException(
                    BleProvisionErrorCode.GATT_ERROR,
                    "Đọc dữ liệu BLE thất bại (status=$status)."
                )
            )
        }
    }

    private fun handleNotifyCallback(uuid: UUID, value: ByteArray) {
        when (uuid) {
            BleProvisioningProtocol.CHAR_NONCE_SIGNATURE_UUID -> {
                val sig = value.toString(StandardCharsets.US_ASCII).trim()
                if (sig.isNotEmpty()) {
                    signatureNotifyDeferred?.complete(sig)
                }
            }
            BleProvisioningProtocol.CHAR_PROVISION_STATUS_UUID -> {
                val status = value.toString(StandardCharsets.UTF_8).trim()
                if (status.isNotEmpty()) {
                    lastStatusValue = status
                    statusNotifyDeferred?.complete(status)
                }
            }
        }
    }

    private fun requireActiveGatt(): BluetoothGatt {
        if (closed) {
            throw BleProvisionException(
                BleProvisionErrorCode.CANCELLED,
                "Phiên kết nối BLE đã đóng."
            )
        }
        return gatt ?: throw BleProvisionException(
            BleProvisionErrorCode.CONNECT_FAILED,
            "Chưa kết nối tới thiết bị BLE."
        )
    }

    private fun requireCharacteristic(gatt: BluetoothGatt, uuid: UUID): BluetoothGattCharacteristic {
        val service = gatt.getService(BleProvisioningProtocol.SERVICE_UUID)
            ?: throw BleProvisionException(
                BleProvisionErrorCode.SERVICE_NOT_FOUND,
                "Không tìm thấy dịch vụ SmartHome BLE."
            )
        return service.getCharacteristic(uuid)
            ?: throw BleProvisionException(
                BleProvisionErrorCode.SERVICE_NOT_FOUND,
                "Thiếu characteristic BLE yêu cầu."
            )
    }

    private fun failAllPending(err: BleProvisionException) {
        connectDeferred?.completeExceptionally(err)
        mtuDeferred?.completeExceptionally(err)
        discoverDeferred?.completeExceptionally(err)
        readDeferred?.completeExceptionally(err)
        writeDeferred?.completeExceptionally(err)
        descriptorWriteDeferred?.completeExceptionally(err)
        signatureNotifyDeferred?.completeExceptionally(err)
        statusNotifyDeferred?.completeExceptionally(err)
    }

    override fun close() {
        if (closed) return
        closed = true
        failAllPending(
            BleProvisionException(BleProvisionErrorCode.CANCELLED, "Đã đóng kết nối BLE.")
        )
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 12_000L
        private const val OPERATION_TIMEOUT_MS = 8_000L
        private const val SIGN_TIMEOUT_MS = 10_000L
        private const val CONFIG_STATUS_TIMEOUT_MS = 6_000L
    }
}
