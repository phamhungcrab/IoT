package vn.edu.hust.smarthome.data.remote.mapper

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import vn.edu.hust.smarthome.data.remote.dto.DeviceAttributesResponseDto
import vn.edu.hust.smarthome.data.remote.dto.DeviceLatestTelemetryResponseDto
import vn.edu.hust.smarthome.data.remote.dto.DeviceResponseDto
import vn.edu.hust.smarthome.data.remote.dto.TelemetryHistoryResponseDto
import vn.edu.hust.smarthome.data.remote.dto.TelemetryPointResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeJoinRequestResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeLookupResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeMemberResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeMembershipDto
import vn.edu.hust.smarthome.data.remote.dto.HomeResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PageResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PatchDeviceRequestDto
import vn.edu.hust.smarthome.data.remote.dto.ProvisionChallengeResponseDto
import vn.edu.hust.smarthome.data.remote.dto.ProvisionedDeviceCredentialsResponseDto
import vn.edu.hust.smarthome.data.remote.dto.RegisterX509DeviceRequestDto
import vn.edu.hust.smarthome.data.remote.dto.RoomResponseDto
import vn.edu.hust.smarthome.data.remote.dto.RotateDeviceTokenResponseDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateDeviceRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UserProfileResponseDto
import vn.edu.hust.smarthome.data.remote.dto.UserSummaryResponseDto
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceAttributes
import vn.edu.hust.smarthome.domain.model.DeviceLatestTelemetry
import vn.edu.hust.smarthome.domain.model.DeviceScopeAttributes
import vn.edu.hust.smarthome.domain.model.DeviceTelemetryHistory
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.TelemetryHistorySeriesPoint
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.HomeDetail
import vn.edu.hust.smarthome.domain.model.HomeJoinRequest
import vn.edu.hust.smarthome.domain.model.HomeLookupPreview
import vn.edu.hust.smarthome.domain.model.HomeMember
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.ProvisionChallenge
import vn.edu.hust.smarthome.domain.model.ProvisionedDeviceCredentials
import vn.edu.hust.smarthome.domain.model.RegisterX509DeviceInput
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.RotatedDeviceToken
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SensorHealth
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.SystemRole
import vn.edu.hust.smarthome.domain.model.UpdateDeviceInput
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.model.UserSummary

private const val STALE_TELEMETRY_SECONDS = 120L

fun parseHomeRole(raw: String?): HomeRole = when (raw?.trim()?.uppercase()) {
    "ADMIN" -> HomeRole.ADMIN
    "MEMBER" -> HomeRole.MEMBER
    "OWNER" -> HomeRole.OWNER
    else -> HomeRole.UNKNOWN
}

fun parseHomeRoleOrNull(raw: String?): HomeRole? =
    if (raw.isNullOrBlank()) null else parseHomeRole(raw)

/**
 * Backend v2 strictly accepts ["ADMIN", "MEMBER"] on the wire — NEVER transmit legacy "OWNER".
 */
fun HomeRole.toWireRoleString(): String = if (isHomeAdmin) "ADMIN" else "MEMBER"

fun parseDeviceType(raw: String?): DeviceType = when (raw?.trim()?.uppercase()) {
    "ENVIRONMENT" -> DeviceType.ENVIRONMENT
    "SECURITY" -> DeviceType.SECURITY
    "OTHER" -> DeviceType.OTHER
    else -> DeviceType.UNKNOWN
}

fun parseJoinRequestStatus(raw: String?): JoinRequestStatus = when (raw?.trim()?.uppercase()) {
    "PENDING" -> JoinRequestStatus.PENDING
    "APPROVED" -> JoinRequestStatus.APPROVED
    "REJECTED" -> JoinRequestStatus.REJECTED
    "CANCELLED" -> JoinRequestStatus.CANCELLED
    else -> JoinRequestStatus.UNKNOWN
}

fun JoinRequestStatus.toWireQueryOrNull(): String? = when (this) {
    JoinRequestStatus.PENDING -> "PENDING"
    JoinRequestStatus.APPROVED -> "APPROVED"
    JoinRequestStatus.REJECTED -> "REJECTED"
    JoinRequestStatus.CANCELLED -> "CANCELLED"
    JoinRequestStatus.UNKNOWN -> null
}

fun HomeMembershipDto.toDomain(): HomeMembership = HomeMembership(
    homeId = homeId,
    homeName = homeName,
    homeRole = parseHomeRole(homeRole)
)

fun UserProfileResponseDto.toDomain(): UserProfile = UserProfile(
    id = id,
    username = username,
    email = email,
    fullName = fullName,
    systemRole = when (systemRole.uppercase()) {
        "ROLE_ADMIN" -> SystemRole.ROLE_ADMIN
        "ROLE_USER" -> SystemRole.ROLE_USER
        else -> SystemRole.UNKNOWN
    },
    isActive = isActive,
    createdAt = createdAt,
    homes = homes.map { it.toDomain() }
)

fun UserSummaryResponseDto.toDomain(): UserSummary = UserSummary(
    id = id,
    username = username,
    email = email,
    fullName = fullName
)

fun HomeResponseDto.toDomain(): HomeDetail = HomeDetail(
    id = id,
    name = name,
    address = address,
    inviteCode = inviteCode,
    myHomeRole = parseHomeRoleOrNull(myHomeRole),
    primaryAdmin = primaryAdmin?.toDomain(),
    memberCount = memberCount.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
    roomCount = roomCount.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
    deviceCount = deviceCount.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
    createdAt = createdAt
)

fun HomeLookupResponseDto.toDomain(): HomeLookupPreview = HomeLookupPreview(
    id = id,
    name = name,
    address = address,
    primaryAdminName = primaryAdminName,
    memberCount = memberCount,
    alreadyMember = alreadyMember,
    hasPendingRequest = hasPendingRequest
)

fun HomeJoinRequestResponseDto.toDomain(): HomeJoinRequest = HomeJoinRequest(
    id = id,
    homeId = homeId,
    homeName = homeName,
    requester = user?.toDomain(),
    status = parseJoinRequestStatus(status),
    message = message,
    reviewNote = reviewNote,
    reviewedBy = reviewedBy?.toDomain(),
    createdAt = createdAt,
    reviewedAt = reviewedAt
)

fun HomeMemberResponseDto.toDomain(primaryAdminUserId: Long? = null): HomeMember = HomeMember(
    userId = userId,
    username = username,
    email = email,
    fullName = fullName,
    homeRole = parseHomeRole(homeRole),
    isPrimaryAdmin = primaryAdminUserId != null && primaryAdminUserId == userId,
    joinedAt = joinedAt
)

fun RoomResponseDto.toDomain(): RoomInfo = RoomInfo(
    id = id,
    homeId = homeId,
    name = name,
    description = description,
    deviceCount = deviceCount,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ProvisionChallengeResponseDto.toDomain(): ProvisionChallenge = ProvisionChallenge(
    nonce = nonce,
    expiresInSeconds = expiresInSeconds
)

fun RegisterX509DeviceInput.toRequestDto(): RegisterX509DeviceRequestDto = RegisterX509DeviceRequestDto(
    deviceName = deviceName.trim(),
    roomId = roomId,
    nonce = nonce.trim(),
    deviceCert = deviceCert.trim(),
    intermediateCert = intermediateCert?.trim()?.takeIf { it.isNotEmpty() },
    signature = signature.trim()
)

fun ProvisionedDeviceCredentialsResponseDto.toDomain(): ProvisionedDeviceCredentials =
    ProvisionedDeviceCredentials(
        deviceId = deviceId,
        tbDeviceId = tbDeviceId,
        serialNumber = serialNumber,
        modelCode = modelCode,
        deviceType = parseDeviceType(deviceType),
        mqttHost = mqttHost,
        mqttPort = mqttPort,
        accessToken = accessToken,
        mqttScheme = mqttScheme?.takeIf { it.isNotBlank() }
    )

fun TelemetryPointResponseDto.toDomain(): TelemetryHistorySeriesPoint {
    val prim = (value as? JsonPrimitive)?.takeIf { value !is JsonNull }
    val numeric = prim?.doubleOrNull?.takeIf { it.isFinite() }
        ?: prim?.booleanOrNull?.let { if (it) 1.0 else 0.0 }
    val rawText = when {
        value == null || value is JsonNull -> ""
        prim != null -> prim.content
        else -> value.toString()
    }
    val epoch = parseIsoInstantOrNull(ts)?.toEpochMilli() ?: 0L
    return TelemetryHistorySeriesPoint(
        ts = ts,
        epochMs = epoch,
        numericValue = numeric,
        rawValue = rawText
    )
}

fun TelemetryHistoryResponseDto.toDomain(): DeviceTelemetryHistory = DeviceTelemetryHistory(
    deviceId = deviceId,
    tbDeviceId = tbDeviceId,
    startTs = startTs,
    endTs = endTs,
    agg = agg,
    intervalMs = intervalMs,
    series = series.mapValues { (_, points) ->
        points.map { it.toDomain() }.sortedBy { it.epochMs }
    }
)

fun DeviceLatestTelemetryResponseDto.toDomain(): DeviceLatestTelemetry {
    val obj = values
    val env = obj?.takeIf { it.hasAnyEnvironmentKeys() }?.let {
        EnvironmentTelemetry(
            temperatureC = it.optFiniteDouble("temperature_c"),
            humidityPct = it.optFiniteDouble("humidity_pct"),
            lightLux = it.optFiniteDouble("light_lux"),
            lightRaw = it.optInt("light_raw"),
            lampOn = it.optBoolean("lamp_on"),
            fanOn = it.optBoolean("fan_on"),
            mode = it.optString("mode") ?: it.optString("device_mode"),
            sensorHealth = parseSensorHealth(it.optString("sensor_health")),
            uptimeMs = it.optLong("uptime_ms")
        )
    }
    val sec = obj?.takeIf { it.hasAnySecurityKeys() }?.let {
        SecurityTelemetry(
            securityMode = it.optString("security_mode"),
            motionDetected = it.optBoolean("motion_detected"),
            alarmOn = it.optBoolean("alarm_on"),
            servoAngle = it.optInt("servo_angle"),
            eventType = it.optString("event_type"),
            triggerSource = it.optString("trigger_source"),
            uptimeMs = it.optLong("uptime_ms")
        )
    }
    return DeviceLatestTelemetry(
        deviceId = deviceId,
        source = source,
        lastTelemetryTs = lastTelemetryTs,
        rawValues = obj.toDisplayMap(),
        environmentTelemetry = env,
        securityTelemetry = sec
    )
}

fun DeviceAttributesResponseDto.toDomain(): DeviceScopeAttributes = DeviceScopeAttributes(
    deviceId = deviceId,
    scope = scope,
    attributes = attributes.toDisplayMap()
)

fun JsonObject.toEnvironmentTelemetry(existing: EnvironmentTelemetry? = null): EnvironmentTelemetry =
    EnvironmentTelemetry(
        temperatureC = optFiniteDouble("temperature_c") ?: existing?.temperatureC,
        humidityPct = optFiniteDouble("humidity_pct") ?: existing?.humidityPct,
        lightLux = optFiniteDouble("light_lux") ?: existing?.lightLux,
        lightRaw = optInt("light_raw") ?: existing?.lightRaw,
        lampOn = optBoolean("lamp_on") ?: existing?.lampOn,
        fanOn = optBoolean("fan_on") ?: existing?.fanOn,
        mode = optString("mode") ?: optString("device_mode") ?: existing?.mode,
        sensorHealth = optString("sensor_health")?.let(::parseSensorHealth)
            ?: existing?.sensorHealth
            ?: SensorHealth.UNKNOWN,
        uptimeMs = optLong("uptime_ms") ?: existing?.uptimeMs
    )

fun JsonObject.toSecurityTelemetry(existing: SecurityTelemetry? = null): SecurityTelemetry =
    SecurityTelemetry(
        securityMode = optString("security_mode") ?: existing?.securityMode,
        motionDetected = optBoolean("motion_detected") ?: existing?.motionDetected,
        alarmOn = optBoolean("alarm_on") ?: existing?.alarmOn,
        servoAngle = optInt("servo_angle") ?: existing?.servoAngle,
        eventType = optString("event_type") ?: existing?.eventType,
        triggerSource = optString("trigger_source") ?: existing?.triggerSource,
        uptimeMs = optLong("uptime_ms") ?: existing?.uptimeMs
    )

fun JsonObject.toTelemetryDisplayMap(): Map<String, String> = toDisplayMap()

fun JsonObject.hasEnvironmentKeys(): Boolean = hasAnyEnvironmentKeys()
fun JsonObject.hasSecurityKeys(): Boolean = hasAnySecurityKeys()

fun RotateDeviceTokenResponseDto.toDomain(): RotatedDeviceToken = RotatedDeviceToken(
    deviceId = deviceId,
    tbDeviceId = tbDeviceId,
    mqttHost = mqttHost,
    mqttPort = mqttPort,
    accessToken = accessToken,
    rotatedAt = rotatedAt
)

fun <T, R> PageResponseDto<T>.toDomain(itemMapper: (T) -> R): PagedResult<R> = PagedResult(
    items = items.map(itemMapper),
    page = page,
    size = size,
    totalElements = totalElements,
    totalPages = totalPages,
    hasNext = hasNext
)

fun DeviceResponseDto.toDomain(now: Instant = Instant.now()): SmartDevice {
    val parsedType = parseDeviceType(deviceType)
    val parsedStatus = when (connectionStatus.uppercase()) {
        "ONLINE" -> ConnectionStatus.ONLINE
        "OFFLINE" -> ConnectionStatus.OFFLINE
        else -> ConnectionStatus.UNKNOWN
    }

    val attrsObj = clientAttributes
    val telemetryObj = latestTelemetry

    val attributes = DeviceAttributes(
        nodeId = attrsObj.optString("node_id"),
        role = attrsObj.optString("role"),
        env = attrsObj.optString("env"),
        tempSensor = attrsObj.optString("temp_sensor"),
        lightSensor = attrsObj.optString("light_sensor"),
        firmwareVersion = attrsObj.optString("firmware_version"),
        tbDeviceName = attrsObj.optString("tb_device_name") ?: tbDeviceName.takeIf { it.isNotBlank() },
        tlsEnabled = attrsObj.optBoolean("tls_enabled"),
        rawAttributes = attrsObj.toDisplayMap()
    )

    val envTelemetry = if (parsedType == DeviceType.ENVIRONMENT || telemetryObj.hasAnyEnvironmentKeys()) {
        EnvironmentTelemetry(
            temperatureC = telemetryObj.optFiniteDouble("temperature_c"),
            humidityPct = telemetryObj.optFiniteDouble("humidity_pct"),
            lightLux = telemetryObj.optFiniteDouble("light_lux"),
            lightRaw = telemetryObj.optInt("light_raw"),
            lampOn = telemetryObj.optBoolean("lamp_on"),
            fanOn = telemetryObj.optBoolean("fan_on"),
            mode = telemetryObj.optString("mode")
                ?: telemetryObj.optString("device_mode")
                ?: attrsObj.optString("mode")
                ?: attrsObj.optString("device_mode"),
            sensorHealth = parseSensorHealth(
                telemetryObj.optString("sensor_health") ?: attrsObj.optString("sensor_health")
            ),
            uptimeMs = telemetryObj.optLong("uptime_ms")
        )
    } else {
        null
    }

    val secTelemetry = if (parsedType == DeviceType.SECURITY || telemetryObj.hasAnySecurityKeys() || attrsObj.hasAnySecurityKeys()) {
        SecurityTelemetry(
            securityMode = telemetryObj.optString("security_mode") ?: attrsObj.optString("security_mode"),
            motionDetected = telemetryObj.optBoolean("motion_detected") ?: attrsObj.optBoolean("motion_detected"),
            alarmOn = telemetryObj.optBoolean("alarm_on") ?: attrsObj.optBoolean("alarm_on"),
            servoAngle = telemetryObj.optInt("servo_angle") ?: attrsObj.optInt("servo_angle"),
            eventType = telemetryObj.optString("event_type") ?: attrsObj.optString("event_type"),
            triggerSource = telemetryObj.optString("trigger_source") ?: attrsObj.optString("trigger_source"),
            uptimeMs = telemetryObj.optLong("uptime_ms") ?: attrsObj.optLong("uptime_ms")
        )
    } else {
        null
    }

    val referenceTimestamp = parseIsoInstantOrNull(lastTelemetryTs) ?: parseIsoInstantOrNull(lastSeenAt)
    val isStale = when {
        referenceTimestamp == null -> telemetryObj.isNullOrEmpty()
        else -> Duration.between(referenceTimestamp, now).seconds > STALE_TELEMETRY_SECONDS
    }

    return SmartDevice(
        id = id,
        homeId = homeId,
        roomId = roomId,
        roomName = roomName,
        name = name,
        tbDeviceId = tbDeviceId,
        tbDeviceName = tbDeviceName,
        deviceType = parsedType,
        connectionStatus = parsedStatus,
        attributes = attributes,
        environmentTelemetry = envTelemetry,
        securityTelemetry = secTelemetry,
        rawTelemetry = telemetryObj.toDisplayMap(),
        lastTelemetryTs = lastTelemetryTs,
        lastSeenAt = lastSeenAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        isTelemetryStale = isStale,
        serialNumber = serialNumber,
        modelCode = modelCode,
        certSerialNumber = certSerialNumber,
        provisionedAt = provisionedAt
    )
}

fun UpdateDeviceInput.toRequestDto(): UpdateDeviceRequestDto = UpdateDeviceRequestDto(
    name = name.trim(),
    roomId = roomId
)

fun PatchDeviceInput.toRequestDto(): PatchDeviceRequestDto = PatchDeviceRequestDto(
    roomId = roomId,
    clearRoom = clearRoom,
    name = name?.trim()?.takeIf { it.isNotEmpty() }
)

fun DeviceType.toWireString(): String = when (this) {
    DeviceType.ENVIRONMENT -> "ENVIRONMENT"
    DeviceType.SECURITY -> "SECURITY"
    DeviceType.OTHER -> "OTHER"
    DeviceType.UNKNOWN -> "OTHER"
}

fun ConnectionStatus.toWireQueryOrNull(): String? = when (this) {
    ConnectionStatus.ONLINE -> "ONLINE"
    ConnectionStatus.OFFLINE -> "OFFLINE"
    ConnectionStatus.UNKNOWN -> null
}

fun DeviceType.toWireQueryOrNull(): String? = when (this) {
    DeviceType.ENVIRONMENT -> "ENVIRONMENT"
    DeviceType.SECURITY -> "SECURITY"
    DeviceType.OTHER -> "OTHER"
    DeviceType.UNKNOWN -> null
}

fun parseIsoInstantOrNull(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw) }.getOrElse {
        runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull()
    }
}

private fun parseSensorHealth(raw: String?): SensorHealth = when (raw?.uppercase()) {
    "OK" -> SensorHealth.OK
    "DEGRADED" -> SensorHealth.DEGRADED
    "FAULT" -> SensorHealth.FAULT
    else -> SensorHealth.UNKNOWN
}

private fun JsonObject?.hasAnyEnvironmentKeys(): Boolean {
    if (this == null) return false
    val keys = setOf("temperature_c", "humidity_pct", "light_lux", "light_raw", "lamp_on", "fan_on", "sensor_health")
    return keys.any { containsKey(it) }
}

private fun JsonObject?.hasAnySecurityKeys(): Boolean {
    if (this == null) return false
    val keys = setOf("security_mode", "motion_detected", "alarm_on", "servo_angle", "event_type")
    return keys.any { containsKey(it) }
}

private fun JsonObject?.optPrimitive(key: String): JsonPrimitive? {
    val element: JsonElement = this?.get(key) ?: return null
    if (element is JsonNull) return null
    return element as? JsonPrimitive
}

/**
 * Strictly preserves null when a sensor reading is omitted or null on the wire.
 * Never coerces missing/faulty DHT/BH1750 values to 0.0.
 */
private fun JsonObject?.optFiniteDouble(key: String): Double? {
    val value = optPrimitive(key)?.doubleOrNull ?: return null
    return value.takeIf { it.isFinite() }
}

private fun JsonObject?.optInt(key: String): Int? = optPrimitive(key)?.intOrNull

private fun JsonObject?.optLong(key: String): Long? = optPrimitive(key)?.longOrNull

private fun JsonObject?.optBoolean(key: String): Boolean? {
    val prim = optPrimitive(key) ?: return null
    prim.booleanOrNull?.let { return it }
    return when (prim.content.lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }
}

private fun JsonObject?.optString(key: String): String? {
    val prim = optPrimitive(key) ?: return null
    return prim.content.takeIf { it.isNotBlank() && !(!prim.isString && it.equals("null", ignoreCase = true)) }
}

private fun JsonObject?.toDisplayMap(): Map<String, String> {
    if (this == null) return emptyMap()
    val result = LinkedHashMap<String, String>()
    for ((k, v) in entries) {
        if (v is JsonNull) continue
        result[k] = when (v) {
            is JsonPrimitive -> v.content
            else -> v.toString()
        }
    }
    return result
}
