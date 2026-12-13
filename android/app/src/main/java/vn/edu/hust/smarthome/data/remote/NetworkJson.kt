package vn.edu.hust.smarthome.data.remote

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
val SmartHomeJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = false
    explicitNulls = false
    encodeDefaults = false
}
