package vn.edu.hust.smarthome.data.remote.mapper

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.dto.DeviceRpcSupportResponseDto
import vn.edu.hust.smarthome.data.remote.dto.RpcCommandResponseDto
import vn.edu.hust.smarthome.domain.model.DeviceRpcManifest
import vn.edu.hust.smarthome.domain.model.DeviceRpcSupport
import vn.edu.hust.smarthome.domain.model.RpcCommandResult
import vn.edu.hust.smarthome.domain.model.RpcCommandStatus
import vn.edu.hust.smarthome.domain.model.RpcCrossFieldRule
import vn.edu.hust.smarthome.domain.model.RpcMethodSpec
import vn.edu.hust.smarthome.domain.model.RpcMinRole
import vn.edu.hust.smarthome.domain.model.RpcParamSpec
import vn.edu.hust.smarthome.domain.model.SduiComponent
import vn.edu.hust.smarthome.domain.model.SduiComponentType
import vn.edu.hust.smarthome.domain.model.SduiFormField
import vn.edu.hust.smarthome.domain.model.SduiOption
import vn.edu.hust.smarthome.domain.model.SduiSection

/** Keys inside an RPC response that are envelope metadata rather than reported device state. */
private val RPC_RESPONSE_META_KEYS = setOf("success", "reason", "method", "status", "command_id", "error")

/**
 * Normalizes `rpc_schema` which Backend may deliver as a JSON object or a JSON-encoded string.
 */
fun normalizeRpcSchema(raw: JsonElement?): JsonObject? = when (raw) {
    null, JsonNull -> null
    is JsonObject -> raw.takeIf { it.isNotEmpty() }
    is JsonPrimitive -> if (raw.isString && raw.content.isNotBlank()) {
        runCatching { SmartHomeJson.parseToJsonElement(raw.content) as? JsonObject }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
    } else {
        null
    }
    is JsonArray -> null
}

fun DeviceRpcSupportResponseDto.toDomainOrNull(): DeviceRpcSupport? {
    val schemaObj = normalizeRpcSchema(rpcSchema) ?: return null
    val manifest = parseRpcManifest(schemaObj)
    return DeviceRpcSupport(
        deviceId = deviceId,
        modelCode = modelCode,
        otaPackageId = otaPackageId,
        firmwareTitle = firmwareTitle ?: manifest.firmwareTitle,
        firmwareVersion = firmwareVersion ?: manifest.firmwareVersion,
        manifestHash = manifestHash,
        manifest = manifest
    )
}

fun parseRpcManifest(root: JsonObject): DeviceRpcManifest {
    val identity = root.obj("identity")
    val methods = root.arr("rpc_methods").mapNotNull { (it as? JsonObject)?.toMethodSpec() }
    val sections = root.obj("sdui")?.arr("sections").orEmpty()
        .mapNotNull { (it as? JsonObject)?.toSection() }
    return DeviceRpcManifest(
        schemaVersion = root.str("schema_version"),
        modelCode = identity?.str("model_code"),
        firmwareTitle = identity?.str("firmware_title"),
        firmwareVersion = identity?.str("firmware_version"),
        methods = methods,
        sections = sections
    )
}

private fun JsonObject.toMethodSpec(): RpcMethodSpec? {
    val name = str("method") ?: return null
    val paramsSchema = obj("params_schema")
    val props = paramsSchema?.obj("properties")?.mapNotNull { (key, value) ->
        val p = value as? JsonObject ?: return@mapNotNull null
        key to RpcParamSpec(
            type = p.str("type"),
            minimum = p.num("minimum"),
            maximum = p.num("maximum"),
            enumValues = p.arr("enum").mapNotNull { (it as? JsonPrimitive)?.content }
        )
    }?.toMap().orEmpty()
    return RpcMethodSpec(
        method = name,
        aliases = arr("aliases").mapNotNull { (it as? JsonPrimitive)?.content },
        isInternal = str("visibility").equals("internal", ignoreCase = true),
        minRole = parseMinRole(str("min_role")),
        description = str("description"),
        required = paramsSchema?.arr("required").orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
        params = props,
        crossFieldRules = arr("cross_field_rules").mapNotNull { el ->
            val r = el as? JsonObject ?: return@mapNotNull null
            val left = r.str("left_field") ?: return@mapNotNull null
            val right = r.str("right_field") ?: return@mapNotNull null
            val op = r.str("op") ?: return@mapNotNull null
            RpcCrossFieldRule(r.str("rule_id"), left, op, right, r.str("message"))
        }
    )
}

private fun JsonObject.toSection(): SduiSection? {
    val id = str("id") ?: return null
    return SduiSection(
        id = id,
        title = str("title") ?: id,
        minRole = parseMinRole(str("min_role")),
        components = arr("components").mapNotNull { (it as? JsonObject)?.toComponent() }
    )
}

private fun JsonObject.toComponent(): SduiComponent? {
    val id = str("id") ?: return null
    val type = when (str("type")?.lowercase()) {
        "display" -> SduiComponentType.DISPLAY
        "switch" -> SduiComponentType.SWITCH
        "select" -> SduiComponentType.SELECT
        "slider" -> SduiComponentType.SLIDER
        "button" -> SduiComponentType.BUTTON
        "form" -> SduiComponentType.FORM
        else -> SduiComponentType.UNKNOWN
    }
    return SduiComponent(
        id = id,
        type = type,
        label = str("label") ?: id,
        description = str("description"),
        icon = str("icon"),
        unit = str("unit"),
        binding = str("binding"),
        fallbackBinding = str("fallback_binding"),
        nullText = str("null_text"),
        rpcMethod = str("rpc_method"),
        paramKey = str("param_key"),
        options = arr("options").mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val value = o.str("value") ?: return@mapNotNull null
            SduiOption(value = value, label = o.str("label") ?: value)
        },
        min = num("min"),
        max = num("max"),
        step = num("step"),
        presets = arr("presets").mapNotNull { (it as? JsonPrimitive)?.doubleOrNull },
        confirmMessage = str("confirm_message"),
        submitLabel = str("submit_label"),
        fields = arr("fields").mapNotNull { el ->
            val f = el as? JsonObject ?: return@mapNotNull null
            val key = f.str("param_key") ?: return@mapNotNull null
            SduiFormField(
                paramKey = key,
                inputType = f.str("input_type") ?: "number",
                label = f.str("label") ?: key,
                binding = f.str("binding"),
                min = f.num("min"),
                max = f.num("max"),
                step = f.num("step"),
                unit = f.str("unit")
            )
        }
    )
}

fun RpcCommandResponseDto.toDomain(): RpcCommandResult {
    val payload = responsePayload ?: JsonObject(emptyMap())
    val reported = JsonObject(payload.filterKeys { it !in RPC_RESPONSE_META_KEYS })
    return RpcCommandResult(
        controlLogId = controlLogId,
        deviceId = deviceId,
        method = method,
        status = parseRpcStatus(status),
        responsePayload = payload.toTelemetryDisplayMap(),
        reportedEnvironment = reported.takeIf { it.hasEnvironmentKeys() }?.toEnvironmentTelemetry(),
        reportedSecurity = reported.takeIf { it.hasSecurityKeys() }?.toSecurityTelemetry(),
        latencyMs = latencyMs,
        executedAt = executedAt
    )
}

fun parseRpcStatus(raw: String?): RpcCommandStatus = when (raw?.trim()?.uppercase()) {
    "PENDING" -> RpcCommandStatus.PENDING
    "APPLIED", "SUCCESS" -> RpcCommandStatus.APPLIED
    "REJECTED" -> RpcCommandStatus.REJECTED
    "TIMEOUT" -> RpcCommandStatus.TIMEOUT
    "ERROR", "FAILED" -> RpcCommandStatus.ERROR
    else -> RpcCommandStatus.UNKNOWN
}

/**
 * Converts UI-typed params into a JSON object respecting `params_schema` types:
 * integer params are always emitted as whole numbers (Backend rejects `45.0` for `integer`).
 */
fun buildRpcParamsJson(spec: RpcMethodSpec?, params: Map<String, Any?>): JsonObject {
    val content = LinkedHashMap<String, JsonElement>()
    params.forEach { (key, value) ->
        val declaredType = spec?.params?.get(key)?.type
        content[key] = when (value) {
            null -> JsonNull
            is Boolean -> JsonPrimitive(value)
            is Number -> {
                val d = value.toDouble()
                if (declaredType == "integer" || (declaredType == null && value !is Double && value !is Float)) {
                    JsonPrimitive(Math.round(d))
                } else {
                    JsonPrimitive(d)
                }
            }
            else -> JsonPrimitive(value.toString())
        }
    }
    return JsonObject(content)
}

private fun parseMinRole(raw: String?): RpcMinRole =
    if (raw.equals("ADMIN", ignoreCase = true)) RpcMinRole.ADMIN else RpcMinRole.MEMBER

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

private fun JsonObject.arr(key: String): JsonArray = (this[key] as? JsonArray) ?: JsonArray(emptyList())

private fun JsonObject.str(key: String): String? {
    val p = this[key] as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.content.takeIf { it.isNotBlank() }
}

private fun JsonObject.num(key: String): Double? {
    val p = this[key] as? JsonPrimitive ?: return null
    if (p is JsonNull || p.booleanOrNull != null) return null
    return p.doubleOrNull
}
