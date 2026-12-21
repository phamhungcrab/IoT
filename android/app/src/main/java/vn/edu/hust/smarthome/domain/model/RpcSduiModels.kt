package vn.edu.hust.smarthome.domain.model

/**
 * Domain model of `rpc-manifest.json` (schema_version 1.0) served by
 * `GET /devices/rpc/support`. Only the parts the mobile app needs are modeled:
 * `identity`, `rpc_methods` and the minimal Server-Driven UI (`sdui.sections`).
 */
enum class RpcMinRole { MEMBER, ADMIN }

enum class SduiComponentType { DISPLAY, SWITCH, SELECT, SLIDER, BUTTON, FORM, UNKNOWN }

data class SduiOption(
    val value: String,
    val label: String
)

data class SduiFormField(
    val paramKey: String,
    val inputType: String,
    val label: String,
    val binding: String?,
    val min: Double?,
    val max: Double?,
    val step: Double?,
    val unit: String?
)

data class SduiComponent(
    val id: String,
    val type: SduiComponentType,
    val label: String,
    val description: String? = null,
    val icon: String? = null,
    val unit: String? = null,
    val binding: String? = null,
    val fallbackBinding: String? = null,
    val nullText: String? = null,
    val rpcMethod: String? = null,
    val paramKey: String? = null,
    val options: List<SduiOption> = emptyList(),
    val min: Double? = null,
    val max: Double? = null,
    val step: Double? = null,
    val presets: List<Double> = emptyList(),
    val confirmMessage: String? = null,
    val submitLabel: String? = null,
    val fields: List<SduiFormField> = emptyList()
) {
    val isInteractive: Boolean
        get() = type != SduiComponentType.DISPLAY && type != SduiComponentType.UNKNOWN && !rpcMethod.isNullOrBlank()
}

data class SduiSection(
    val id: String,
    val title: String,
    val minRole: RpcMinRole,
    val components: List<SduiComponent>
)

data class RpcParamSpec(
    val type: String?,
    val minimum: Double?,
    val maximum: Double?,
    val enumValues: List<String>
)

data class RpcCrossFieldRule(
    val ruleId: String?,
    val leftField: String,
    val op: String,
    val rightField: String,
    val message: String?
)

data class RpcMethodSpec(
    val method: String,
    val aliases: List<String>,
    val isInternal: Boolean,
    val minRole: RpcMinRole,
    val description: String?,
    val required: List<String>,
    val params: Map<String, RpcParamSpec>,
    val crossFieldRules: List<RpcCrossFieldRule>
) {
    fun matches(name: String): Boolean = method == name || aliases.contains(name)
}

data class DeviceRpcManifest(
    val schemaVersion: String?,
    val modelCode: String?,
    val firmwareTitle: String?,
    val firmwareVersion: String?,
    val methods: List<RpcMethodSpec>,
    val sections: List<SduiSection>
) {
    fun findMethod(name: String?): RpcMethodSpec? {
        val target = name?.trim().orEmpty()
        if (target.isEmpty()) return null
        return methods.firstOrNull { it.matches(target) }
    }

    /** Sections visible for the role; internal-method components are dropped. */
    fun visibleSections(isHomeAdmin: Boolean): List<SduiSection> = sections
        .filter { it.minRole == RpcMinRole.MEMBER || isHomeAdmin }
        .map { section ->
            section.copy(
                components = section.components.filter { comp ->
                    comp.type != SduiComponentType.UNKNOWN &&
                        (comp.rpcMethod.isNullOrBlank() || findMethod(comp.rpcMethod)?.isInternal != true)
                }
            )
        }
        .filter { it.components.isNotEmpty() }

    fun canInvoke(methodName: String?, isHomeAdmin: Boolean): Boolean {
        val spec = findMethod(methodName) ?: return false
        if (spec.isInternal) return false
        return spec.minRole == RpcMinRole.MEMBER || isHomeAdmin
    }
}

data class DeviceRpcSupport(
    val deviceId: String,
    val modelCode: String?,
    val otaPackageId: String?,
    val firmwareTitle: String?,
    val firmwareVersion: String?,
    val manifestHash: String?,
    val manifest: DeviceRpcManifest
)

enum class RpcCommandStatus { PENDING, APPLIED, REJECTED, TIMEOUT, ERROR, UNKNOWN }

data class RpcCommandResult(
    val controlLogId: Long?,
    val deviceId: String,
    val method: String,
    val status: RpcCommandStatus,
    val responsePayload: Map<String, String>,
    val reportedEnvironment: EnvironmentTelemetry?,
    val reportedSecurity: SecurityTelemetry?,
    val latencyMs: Int?,
    val executedAt: String?
) {
    val rejectReason: String?
        get() = responsePayload["reason"]?.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) }
}

/**
 * Pure client-side pre-validation that mirrors Backend `RpcCommandValidator`
 * (required, enum, numeric bounds, integer type and `cross_field_rules`).
 * Returns a Vietnamese error message, or null when params look valid.
 */
object RpcParamValidator {
    fun validate(spec: RpcMethodSpec, params: Map<String, Any?>): String? {
        spec.required.forEach { key ->
            if (params[key] == null) return "Thiếu giá trị bắt buộc: $key"
        }
        params.forEach { (key, value) ->
            val prop = spec.params[key] ?: return@forEach
            if (value == null) return "Giá trị $key không được để trống"
            when (prop.type) {
                "boolean" -> if (value !is Boolean) return "$key phải là Bật/Tắt"
                "integer" -> {
                    val n = (value as? Number)?.toDouble() ?: return "$key phải là số nguyên"
                    if (n != Math.floor(n)) return "$key phải là số nguyên"
                    boundsError(key, prop, n)?.let { return it }
                }
                "number" -> {
                    val n = (value as? Number)?.toDouble() ?: return "$key phải là số"
                    if (!n.isFinite()) return "$key phải là số hợp lệ"
                    boundsError(key, prop, n)?.let { return it }
                }
                "string" -> if (value !is String) return "$key phải là chuỗi"
            }
            if (prop.enumValues.isNotEmpty() && value.toString() !in prop.enumValues) {
                return "$key chỉ nhận: ${prop.enumValues.joinToString(", ")}"
            }
        }
        spec.crossFieldRules.forEach { rule ->
            val left = (params[rule.leftField] as? Number)?.toDouble() ?: return@forEach
            val right = (params[rule.rightField] as? Number)?.toDouble() ?: return@forEach
            val ok = when (rule.op.trim().lowercase()) {
                "lt", "<" -> left < right
                "lte", "<=" -> left <= right
                "gt", ">" -> left > right
                "gte", ">=" -> left >= right
                "eq", "==" -> left == right
                "neq", "!=" -> left != right
                else -> true
            }
            if (!ok) return rule.message ?: "${rule.leftField} ${rule.op} ${rule.rightField}"
        }
        return null
    }

    private fun boundsError(key: String, prop: RpcParamSpec, n: Double): String? {
        prop.minimum?.let { if (n < it) return "$key phải ≥ ${trimNumber(it)}" }
        prop.maximum?.let { if (n > it) return "$key phải ≤ ${trimNumber(it)}" }
        return null
    }

    private fun trimNumber(d: Double): String =
        if (d == Math.floor(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString()
}
