package vn.edu.hust.smarthome.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import vn.edu.hust.smarthome.core.config.normalizeOriginUrl
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.dto.HomeMembershipDto
import vn.edu.hust.smarthome.data.remote.dto.UserProfileResponseDto
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.SystemRole
import vn.edu.hust.smarthome.domain.model.UserProfile

@Serializable
data class StoredSessionSnapshot(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
    val userDto: UserProfileResponseDto,
    val selectedHomeId: Long? = null,
    val originUrl: String = ""
) {
    fun toUserProfile(): UserProfile = userDto.toDomain()

    fun matchesOrigin(targetOriginUrl: String): Boolean {
        if (originUrl.isBlank() || targetOriginUrl.isBlank()) return false
        return normalizeOriginUrl(originUrl) == normalizeOriginUrl(targetOriginUrl)
    }
}

interface SessionTokenStore {
    fun readSession(): StoredSessionSnapshot?
    fun currentAccessToken(): String?
    fun currentRefreshToken(): String?
    fun saveTokensAndUser(
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
        user: UserProfile,
        selectedHomeId: Long? = null,
        originUrl: String = ""
    )
    fun updateUserAndSelectedHome(user: UserProfile, selectedHomeId: Long?)
    fun updateSelectedHome(selectedHomeId: Long?)
    fun clear()
}

@Suppress("DEPRECATION")
class EncryptedSessionTokenStore(
    private val context: Context
) : SessionTokenStore {

    private val lock = Any()

    @Volatile
    private var cachedPrefs: SharedPreferences? = null
    private var memoryCacheLoaded: Boolean = false
    private var memorySnapshot: StoredSessionSnapshot? = null

    private fun getOrCreateEncryptedPrefs(): SharedPreferences? {
        cachedPrefs?.let { return it }
        return try {
            createEncryptedPrefs().also { cachedPrefs = it }
        } catch (_: Throwable) {
            // Graceful recovery from Android Keystore invalidation or AEAD tag corruption
            runCatching { context.deleteSharedPreferences(PREFS_FILE_NAME) }
            runCatching { createEncryptedPrefs() }.getOrNull().also { cachedPrefs = it }
        }
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    override fun readSession(): StoredSessionSnapshot? = synchronized(lock) {
        if (memoryCacheLoaded) {
            return memorySnapshot
        }
        val prefs = getOrCreateEncryptedPrefs() ?: run {
            memoryCacheLoaded = true
            memorySnapshot = null
            return null
        }
        val raw = try {
            prefs.getString(KEY_SESSION_JSON, null)
        } catch (_: Throwable) {
            clearInternal()
            null
        } ?: run {
            memoryCacheLoaded = true
            memorySnapshot = null
            return null
        }

        return try {
            SmartHomeJson.decodeFromString(StoredSessionSnapshot.serializer(), raw).also {
                memorySnapshot = it
                memoryCacheLoaded = true
            }
        } catch (_: Throwable) {
            clearInternal()
            null
        }
    }

    override fun currentAccessToken(): String? = readSession()?.accessToken?.takeIf { it.isNotBlank() }

    override fun currentRefreshToken(): String? = readSession()?.refreshToken?.takeIf { it.isNotBlank() }

    override fun saveTokensAndUser(
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
        user: UserProfile,
        selectedHomeId: Long?,
        originUrl: String
    ) = synchronized(lock) {
        val existing = readSession()
        val resolvedHomeId = resolveSelectedHomeId(
            user = user,
            candidateHomeId = selectedHomeId ?: existing?.selectedHomeId,
            preserveAdminAllHomes = existing != null && selectedHomeId == null && existing.selectedHomeId == null
        )
        val resolvedOrigin = normalizeOriginUrl(originUrl).ifBlank { existing?.originUrl.orEmpty() }
        val expiresAt = (System.currentTimeMillis() / 1000L) + expiresInSeconds.coerceAtLeast(60L)
        val snapshot = StoredSessionSnapshot(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSeconds = expiresAt,
            userDto = user.toStorageDto(),
            selectedHomeId = resolvedHomeId,
            originUrl = resolvedOrigin
        )
        writeSnapshot(snapshot)
    }

    override fun updateUserAndSelectedHome(user: UserProfile, selectedHomeId: Long?) = synchronized(lock) {
        val existing = readSession() ?: return
        val resolvedHomeId = resolveSelectedHomeId(
            user = user,
            candidateHomeId = selectedHomeId,
            preserveAdminAllHomes = selectedHomeId == null
        )
        writeSnapshot(existing.copy(userDto = user.toStorageDto(), selectedHomeId = resolvedHomeId))
    }

    override fun updateSelectedHome(selectedHomeId: Long?) = synchronized(lock) {
        val existing = readSession() ?: return
        writeSnapshot(existing.copy(selectedHomeId = selectedHomeId))
    }

    override fun clear() = synchronized(lock) {
        clearInternal()
    }

    private fun writeSnapshot(snapshot: StoredSessionSnapshot) {
        memorySnapshot = snapshot
        memoryCacheLoaded = true
        val prefs = getOrCreateEncryptedPrefs() ?: return
        val encoded = SmartHomeJson.encodeToString(StoredSessionSnapshot.serializer(), snapshot)
        // Synchronous .commit() guarantees single-use rotated refresh tokens survive sudden process death
        prefs.edit().putString(KEY_SESSION_JSON, encoded).commit()
    }

    private fun clearInternal() {
        memorySnapshot = null
        memoryCacheLoaded = true
        runCatching {
            getOrCreateEncryptedPrefs()?.edit()?.clear()?.commit()
        }.onFailure {
            cachedPrefs = null
            runCatching { context.deleteSharedPreferences(PREFS_FILE_NAME) }
        }
    }

    companion object {
        private const val PREFS_FILE_NAME = "smarthome_keystore_session_v1"
        private const val KEY_SESSION_JSON = "encrypted_session_payload"
    }
}

class InMemorySessionTokenStore(
    initialSession: StoredSessionSnapshot? = null
) : SessionTokenStore {
    private val lock = Any()
    private var snapshot: StoredSessionSnapshot? = initialSession

    override fun readSession(): StoredSessionSnapshot? = synchronized(lock) { snapshot }
    override fun currentAccessToken(): String? = synchronized(lock) { snapshot?.accessToken }
    override fun currentRefreshToken(): String? = synchronized(lock) { snapshot?.refreshToken }

    override fun saveTokensAndUser(
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
        user: UserProfile,
        selectedHomeId: Long?,
        originUrl: String
    ) = synchronized(lock) {
        val existing = snapshot
        val resolvedHomeId = resolveSelectedHomeId(
            user = user,
            candidateHomeId = selectedHomeId ?: existing?.selectedHomeId,
            preserveAdminAllHomes = existing != null && selectedHomeId == null && existing.selectedHomeId == null
        )
        val resolvedOrigin = normalizeOriginUrl(originUrl).ifBlank { existing?.originUrl.orEmpty() }
        val expiresAt = (System.currentTimeMillis() / 1000L) + expiresInSeconds.coerceAtLeast(60L)
        snapshot = StoredSessionSnapshot(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSeconds = expiresAt,
            userDto = user.toStorageDto(),
            selectedHomeId = resolvedHomeId,
            originUrl = resolvedOrigin
        )
    }

    override fun updateUserAndSelectedHome(user: UserProfile, selectedHomeId: Long?) = synchronized(lock) {
        val current = snapshot ?: return
        val resolvedHomeId = resolveSelectedHomeId(
            user = user,
            candidateHomeId = selectedHomeId,
            preserveAdminAllHomes = selectedHomeId == null
        )
        snapshot = current.copy(userDto = user.toStorageDto(), selectedHomeId = resolvedHomeId)
    }

    override fun updateSelectedHome(selectedHomeId: Long?) = synchronized(lock) {
        val current = snapshot ?: return
        snapshot = current.copy(selectedHomeId = selectedHomeId)
    }

    override fun clear() = synchronized(lock) {
        snapshot = null
    }
}

internal fun resolveSelectedHomeId(
    user: UserProfile,
    candidateHomeId: Long?,
    preserveAdminAllHomes: Boolean = false
): Long? {
    if (candidateHomeId == null && preserveAdminAllHomes && user.isSystemAdmin) {
        return null
    }
    if (user.homes.isEmpty()) return null
    if (candidateHomeId != null && (user.isSystemAdmin || user.homes.any { it.homeId == candidateHomeId })) {
        return candidateHomeId
    }
    return if (user.isSystemAdmin && preserveAdminAllHomes) null else user.homes.first().homeId
}

internal fun UserProfile.toStorageDto(): UserProfileResponseDto = UserProfileResponseDto(
    id = id,
    username = username,
    email = email,
    fullName = fullName,
    systemRole = when (systemRole) {
        SystemRole.ROLE_ADMIN -> "ROLE_ADMIN"
        SystemRole.ROLE_USER -> "ROLE_USER"
        SystemRole.UNKNOWN -> "UNKNOWN"
    },
    isActive = isActive,
    createdAt = createdAt,
    homes = homes.map {
        HomeMembershipDto(
            homeId = it.homeId,
            homeName = it.homeName,
            homeRole = when (it.homeRole) {
                HomeRole.OWNER -> "OWNER"
                HomeRole.ADMIN -> "ADMIN"
                HomeRole.MEMBER -> "MEMBER"
                HomeRole.UNKNOWN -> "UNKNOWN"
            }
        )
    }
)
