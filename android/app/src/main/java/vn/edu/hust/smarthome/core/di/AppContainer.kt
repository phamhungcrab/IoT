package vn.edu.hust.smarthome.core.di

import android.content.Context
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.BuildConfig
import vn.edu.hust.smarthome.core.alert.IntrusionAlertCoordinator
import vn.edu.hust.smarthome.core.alert.IntrusionAlertPreferencesStore
import vn.edu.hust.smarthome.core.alert.IntrusionNotificationHelper
import vn.edu.hust.smarthome.core.alert.IntrusionSirenPlayer
import vn.edu.hust.smarthome.core.alert.SharedPrefsIntrusionAlertStore
import vn.edu.hust.smarthome.core.ble.BleProvisioningClient
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.data.local.EncryptedSessionTokenStore
import vn.edu.hust.smarthome.data.local.EnvironmentPreferencesStore
import vn.edu.hust.smarthome.data.local.FcmTokenLocalStore
import vn.edu.hust.smarthome.data.local.SessionTokenStore
import vn.edu.hust.smarthome.data.local.SharedPrefsEnvironmentStore
import vn.edu.hust.smarthome.data.local.SharedPrefsFcmTokenStore
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeFcmApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeHomeRoomApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeUserApi
import vn.edu.hust.smarthome.data.remote.auth.TokenAuthenticator
import vn.edu.hust.smarthome.data.remote.interceptor.AuthHeaderInterceptor
import vn.edu.hust.smarthome.data.remote.interceptor.DynamicBaseUrlInterceptor
import vn.edu.hust.smarthome.data.remote.interceptor.RedactingLoggingInterceptor
import vn.edu.hust.smarthome.data.remote.ws.SmartHomeStompClient
import vn.edu.hust.smarthome.data.repository.AuthRepositoryImpl
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.data.repository.EnvironmentRepositoryImpl
import vn.edu.hust.smarthome.data.repository.FcmRepositoryImpl
import vn.edu.hust.smarthome.data.repository.HomeRepositoryImpl
import vn.edu.hust.smarthome.data.repository.RealtimeRepositoryImpl
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository
import vn.edu.hust.smarthome.domain.repository.EnvironmentRepository
import vn.edu.hust.smarthome.domain.repository.FcmRepository
import vn.edu.hust.smarthome.domain.repository.HomeRepository
import vn.edu.hust.smarthome.domain.repository.RealtimeRepository

interface AppContainer {
    val authRepository: AuthRepository
    val deviceRepository: DeviceRepository
    val homeRepository: HomeRepository
    val environmentRepository: EnvironmentRepository
    val realtimeRepository: RealtimeRepository
    val fcmRepository: FcmRepository
    val bleProvisioningClient: BleProvisioningClient
    val intrusionAlertCoordinator: IntrusionAlertCoordinator
}

class DefaultAppContainer(
    context: Context,
    environmentStore: EnvironmentPreferencesStore = SharedPrefsEnvironmentStore(context.applicationContext),
    tokenStore: SessionTokenStore = EncryptedSessionTokenStore(context.applicationContext),
    intrusionAlertStore: IntrusionAlertPreferencesStore = SharedPrefsIntrusionAlertStore(context.applicationContext),
    fcmTokenStore: FcmTokenLocalStore = SharedPrefsFcmTokenStore(context.applicationContext),
    isDebugLoggingEnabled: Boolean = BuildConfig.DEBUG,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AppContainer {

    private val appContext: Context = context.applicationContext

    private val defaultEnvironment: AppEnvironment =
        AppEnvironment.entries.firstOrNull { it.name == BuildConfig.DEFAULT_ENVIRONMENT }
            ?: AppEnvironment.PRODUCTION

    private val loggingInterceptor = RedactingLoggingInterceptor(isEnabled = isDebugLoggingEnabled)

    private val healthClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .addInterceptor(loggingInterceptor)
        .build()

    private lateinit var authRepoInternal: AuthRepositoryImpl
    private lateinit var deviceRepoInternal: DeviceRepositoryImpl
    private lateinit var realtimeRepoInternal: RealtimeRepositoryImpl
    private lateinit var intrusionCoordinatorInternal: IntrusionAlertCoordinator

    override val bleProvisioningClient: BleProvisioningClient = BleProvisioningClient(context.applicationContext)

    override val environmentRepository: EnvironmentRepository = EnvironmentRepositoryImpl(
        store = environmentStore,
        defaultEnvironment = defaultEnvironment,
        healthHttpClient = healthClient,
        onOriginChanged = { _, _ ->
            if (::intrusionCoordinatorInternal.isInitialized) {
                intrusionCoordinatorInternal.stopAllAndReset()
            }
            if (::realtimeRepoInternal.isInitialized) {
                realtimeRepoInternal.disconnect()
            }
            if (::deviceRepoInternal.isInitialized) {
                deviceRepoInternal.clearSessionSamples()
            }
            if (::authRepoInternal.isInitialized) {
                authRepoInternal.handleOriginChanged()
            } else {
                tokenStore.clear()
            }
        },
        ioDispatcher = ioDispatcher
    )

    private val activeOriginProvider: () -> String = {
        environmentRepository.endpointSettings.value.activeOriginUrl
    }

    private val dynamicBaseUrlInterceptor = DynamicBaseUrlInterceptor(
        endpointSettingsProvider = { environmentRepository.endpointSettings.value }
    )

    private val converterFactory = SmartHomeJson.asConverterFactory(
        "application/json; charset=UTF-8".toMediaType()
    )

    // Dedicated client for POST /auth/refresh without AuthHeaderInterceptor or TokenAuthenticator
    private val refreshOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(dynamicBaseUrlInterceptor)
        .addInterceptor(loggingInterceptor)
        .build()

    private val refreshRetrofit: Retrofit = Retrofit.Builder()
        .baseUrl(AppEnvironment.PRODUCTION.defaultOriginUrl + "/smarthome/api/v1/")
        .client(refreshOkHttpClient)
        .addConverterFactory(converterFactory)
        .build()

    private val refreshOnlyAuthApi: SmartHomeAuthApi =
        refreshRetrofit.create(SmartHomeAuthApi::class.java)

    private val tokenAuthenticator = TokenAuthenticator(
        tokenStore = tokenStore,
        refreshAuthApiProvider = { refreshOnlyAuthApi },
        activeOriginProvider = activeOriginProvider,
        onTokensRotated = { updatedUser ->
            if (::authRepoInternal.isInitialized) {
                authRepoInternal.handleTokensRotated(updatedUser)
            }
        },
        onSessionExpired = { reason ->
            if (::realtimeRepoInternal.isInitialized) {
                realtimeRepoInternal.disconnect()
            }
            if (::authRepoInternal.isInitialized) {
                authRepoInternal.handleSessionExpired(reason)
            }
        }
    )

    private val wsOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val stompClient = SmartHomeStompClient(
        okHttpClient = wsOkHttpClient,
        wsUrlProvider = { environmentRepository.endpointSettings.value.wsUrl },
        accessTokenProvider = { forceRefresh ->
            tokenAuthenticator.getOrRefreshAccessToken(forceRefresh = forceRefresh)
        },
        isDebugLoggingEnabled = isDebugLoggingEnabled,
        ioDispatcher = ioDispatcher
    )

    override val realtimeRepository: RealtimeRepository = RealtimeRepositoryImpl(
        stompClient = stompClient,
        ioDispatcher = ioDispatcher
    ).also { realtimeRepoInternal = it }

    private val apiOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(dynamicBaseUrlInterceptor)
        .addInterceptor(
            AuthHeaderInterceptor(
                tokenStore = tokenStore,
                activeOriginProvider = activeOriginProvider
            )
        )
        .addInterceptor(loggingInterceptor)
        .addNetworkInterceptor(
            vn.edu.hust.smarthome.data.remote.interceptor.NoReplayOnRequestTimeoutInterceptor()
        )
        .authenticator(tokenAuthenticator)
        .build()

    private val apiRetrofit: Retrofit = Retrofit.Builder()
        .baseUrl(AppEnvironment.PRODUCTION.defaultOriginUrl + "/smarthome/api/v1/")
        .client(apiOkHttpClient)
        .addConverterFactory(converterFactory)
        .build()

    private val authApi: SmartHomeAuthApi = apiRetrofit.create(SmartHomeAuthApi::class.java)
    private val userApi: SmartHomeUserApi = apiRetrofit.create(SmartHomeUserApi::class.java)
    private val deviceApi: SmartHomeDeviceApi = apiRetrofit.create(SmartHomeDeviceApi::class.java)
    private val homeRoomApi: SmartHomeHomeRoomApi = apiRetrofit.create(SmartHomeHomeRoomApi::class.java)
    private val fcmApi: SmartHomeFcmApi = apiRetrofit.create(SmartHomeFcmApi::class.java)

    override val fcmRepository: FcmRepository = FcmRepositoryImpl(
        fcmApi = fcmApi,
        localStore = fcmTokenStore,
        onUnauthorizedSession = { reason ->
            if (::authRepoInternal.isInitialized) {
                authRepoInternal.handleSessionExpired(reason)
            }
        },
        tokenFetcher = FcmRepositoryImpl.createFirebaseTokenFetcher(appContext),
        ioDispatcher = ioDispatcher
    )

    override val deviceRepository: DeviceRepository = DeviceRepositoryImpl(
        deviceApi = deviceApi,
        onUnauthorizedSession = { reason ->
            if (::authRepoInternal.isInitialized) {
                authRepoInternal.handleSessionExpired(reason)
            }
        },
        ioDispatcher = ioDispatcher
    ).also { deviceRepoInternal = it }

    override val authRepository: AuthRepository = AuthRepositoryImpl(
        authApi = authApi,
        tokenStore = tokenStore,
        activeOriginProvider = activeOriginProvider,
        onClearSessionArtifacts = {
            if (::intrusionCoordinatorInternal.isInitialized) {
                intrusionCoordinatorInternal.stopAllAndReset()
            }
            if (::realtimeRepoInternal.isInitialized) {
                realtimeRepoInternal.disconnect()
            }
            if (::deviceRepoInternal.isInitialized) {
                deviceRepoInternal.clearSessionSamples()
            }
        },
        ioDispatcher = ioDispatcher,
        userApi = userApi,
        fcmTokenProvider = { fcmRepository.currentCachedToken() }
    ).also { authRepoInternal = it }

    override val intrusionAlertCoordinator: IntrusionAlertCoordinator = IntrusionAlertCoordinator(
        authRepository = authRepository,
        realtimeRepository = realtimeRepository,
        deviceRepository = deviceRepository,
        fcmRepository = fcmRepository,
        activeOriginProvider = activeOriginProvider,
        prefsStore = intrusionAlertStore,
        sirenPlayer = IntrusionSirenPlayer(appContext),
        notificationHelper = IntrusionNotificationHelper(appContext),
        ioDispatcher = ioDispatcher
    ).also { intrusionCoordinatorInternal = it }

    override val homeRepository: HomeRepository = HomeRepositoryImpl(
        homeRoomApi = homeRoomApi,
        userApi = userApi,
        onUnauthorizedSession = { reason ->
            if (::authRepoInternal.isInitialized) {
                authRepoInternal.handleSessionExpired(reason)
            }
        },
        onHomeMembershipChanged = {
            if (::authRepoInternal.isInitialized) {
                authRepoInternal.refreshProfile()
            }
        },
        ioDispatcher = ioDispatcher
    )
}
