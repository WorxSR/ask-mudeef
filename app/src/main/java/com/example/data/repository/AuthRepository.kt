package com.example.data.repository

import com.example.data.local.AuthSessionStore
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import com.example.data.remote.AuthConfig
import com.example.data.remote.SupabaseAuthParser
import com.example.data.remote.SupabaseAuthService
import com.example.data.remote.SupabaseAuthServiceFactory
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseCredentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class AuthRepository(
    private val store: AuthSessionStore,
    private val scope: CoroutineScope,
    private val credentialsProvider: () -> SupabaseCredentials = { SupabaseConfig.current() },
    private val authServiceFactory: (SupabaseCredentials) -> SupabaseAuthService = {
        SupabaseAuthServiceFactory.create(it)
    },
) {
    private val _currentUser = MutableStateFlow<UserSession?>(null)
    val currentUser: StateFlow<UserSession?> = _currentUser.asStateFlow()

    private val _savedAddresses = MutableStateFlow<List<SavedAddress>>(emptyList())
    val savedAddresses: StateFlow<List<SavedAddress>> = _savedAddresses.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _authNotice = MutableStateFlow<String?>(null)
    val authNotice: StateFlow<String?> = _authNotice.asStateFlow()

    init {
        scope.launch {
            restoreSession()
        }
    }

    fun clearMessages() {
        _authError.value = null
        _authNotice.value = null
    }

    fun setLoading(loading: Boolean) {
        _isLoading.value = loading
    }

    fun reportError(message: String) {
        _authError.value = message
    }

    fun reportNotice(message: String) {
        _authNotice.value = message
    }

    suspend fun restoreSession() {
        val restored = store.loadSession() ?: return
        _currentUser.value = restored
        _savedAddresses.value = store.loadSavedAddresses(restored.userId)

        val creds = credentialsProvider()
        if (!creds.isConfigured) return

        val nowSec = System.currentTimeMillis() / 1000L
        if (restored.expiresAtEpochSec in 1..(nowSec + 60L) && restored.refreshToken.isNotBlank()) {
            refreshSession(restored.refreshToken)
        } else {
            syncUserFromServer(restored)
        }
    }

    private suspend fun refreshSession(refreshToken: String) {
        val creds = credentialsProvider()
        if (!creds.isConfigured) return
        runCatching {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                val res = api.token(
                    grantType = "refresh_token",
                    payload = mapOf("refresh_token" to refreshToken),
                )
                if (res.isSuccessful) {
                    val body = res.body().orEmpty()
                    val parsed = SupabaseAuthParser.parseAuthPayload(body)
                    parsed.session?.let { applyAuthenticatedSession(it, parsed.addresses) }
                }
            }
        }
    }

    private suspend fun syncUserFromServer(session: UserSession) {
        val creds = credentialsProvider()
        if (!creds.isConfigured) return
        runCatching {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                val res = api.getUser("Bearer ${session.accessToken}")
                if (res.isSuccessful) {
                    val parsed = SupabaseAuthParser.parseAuthPayload(
                        body = res.body().orEmpty(),
                        fallbackAccessToken = session.accessToken,
                        fallbackRefreshToken = session.refreshToken,
                    )
                    parsed.session?.let { updated ->
                        applyAuthenticatedSession(
                            updated.copy(expiresAtEpochSec = session.expiresAtEpochSec),
                            parsed.addresses,
                        )
                    }
                } else if (res.code() == 401 && session.refreshToken.isNotBlank()) {
                    refreshSession(session.refreshToken)
                }
            }
        }
    }

    suspend fun signInWithEmail(
        email: String,
        password: String,
        preferArabic: Boolean,
    ): Boolean {
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail)) {
            _authError.value = if (preferArabic) {
                "يرجى إدخال بريد إلكتروني صحيح."
            } else {
                "Please enter a valid email address."
            }
            return false
        }
        if (password.length < 6) {
            _authError.value = if (preferArabic) {
                "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
            } else {
                "Password must be at least 6 characters."
            }
            return false
        }

        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            _authError.value = if (preferArabic) {
                "الخدمة غير متاحة حالياً، يرجى المحاولة لاحقاً."
            } else {
                "Service is temporarily unavailable. Please try again later."
            }
            return false
        }

        clearMessages()
        _isLoading.value = true
        return try {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                val res = api.token(
                    grantType = "password",
                    payload = mapOf(
                        "email" to cleanEmail,
                        "password" to password,
                    ),
                )
                if (res.isSuccessful) {
                    val parsed = SupabaseAuthParser.parseAuthPayload(res.body().orEmpty())
                    val session = parsed.session
                    if (session != null) {
                        applyAuthenticatedSession(session, parsed.addresses)
                        true
                    } else {
                        _authError.value = if (preferArabic) {
                            "تعذر قراءة جلسة الحساب."
                        } else {
                            "Could not read user session."
                        }
                        false
                    }
                } else {
                    val err = res.errorBody()?.string()
                    _authError.value = SupabaseAuthParser.parseErrorMessage(err, preferArabic)
                    false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _authError.value = e.message ?: if (preferArabic) "خطأ في الاتصال" else "Network error"
            false
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun signUpWithEmail(
        fullName: String,
        phone: String,
        email: String,
        password: String,
        preferArabic: Boolean,
    ): Boolean {
        val cleanName = fullName.trim()
        val cleanPhone = phone.trim()
        val cleanEmail = email.trim()

        if (cleanName.length < 2) {
            _authError.value = if (preferArabic) {
                "يرجى إدخال الاسم الكامل."
            } else {
                "Please enter your full name."
            }
            return false
        }
        if (cleanPhone.length < 6) {
            _authError.value = if (preferArabic) {
                "يرجى إدخال رقم هاتف للتواصل عند التوصيل."
            } else {
                "Please enter a contact phone number."
            }
            return false
        }
        if (!isValidEmail(cleanEmail)) {
            _authError.value = if (preferArabic) {
                "يرجى إدخال بريد إلكتروني صحيح."
            } else {
                "Please enter a valid email address."
            }
            return false
        }
        if (password.length < 6) {
            _authError.value = if (preferArabic) {
                "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
            } else {
                "Password must be at least 6 characters."
            }
            return false
        }

        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            _authError.value = if (preferArabic) {
                "الخدمة غير متاحة حالياً، يرجى المحاولة لاحقاً."
            } else {
                "Service is temporarily unavailable. Please try again later."
            }
            return false
        }

        clearMessages()
        _isLoading.value = true
        return try {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                val res = api.signUp(
                    payload = mapOf(
                        "email" to cleanEmail,
                        "password" to password,
                        "data" to mapOf(
                            "full_name" to cleanName,
                            "phone" to cleanPhone,
                        ),
                    ),
                )
                if (res.isSuccessful) {
                    val parsed = SupabaseAuthParser.parseAuthPayload(res.body().orEmpty())
                    val session = parsed.session
                    if (session != null) {
                        applyAuthenticatedSession(
                            session.copy(
                                fullName = session.fullName.ifBlank { cleanName },
                                phone = session.phone.ifBlank { cleanPhone },
                            ),
                            parsed.addresses,
                        )
                        true
                    } else if (parsed.needsEmailConfirmation) {
                        _authNotice.value = if (preferArabic) {
                            "تم إنشاء الحساب! يرجى تأكيد بريدك الإلكتروني ثم تسجيل الدخول."
                        } else {
                            "Account created! Please verify your email inbox, then sign in."
                        }
                        false
                    } else {
                        _authError.value = if (preferArabic) {
                            "تعذر إتمام التسجيل."
                        } else {
                            "Could not complete registration."
                        }
                        false
                    }
                } else {
                    val err = res.errorBody()?.string()
                    _authError.value = SupabaseAuthParser.parseErrorMessage(err, preferArabic)
                    false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _authError.value = e.message ?: if (preferArabic) "خطأ في الاتصال" else "Network error"
            false
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String,
        fallbackName: String?,
        preferArabic: Boolean,
    ): Boolean {
        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            _authError.value = if (preferArabic) {
                "الخدمة غير متاحة حالياً، يرجى المحاولة لاحقاً."
            } else {
                "Service is temporarily unavailable. Please try again later."
            }
            return false
        }

        clearMessages()
        _isLoading.value = true
        return try {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                val res = api.token(
                    grantType = "id_token",
                    payload = mapOf(
                        "provider" to "google",
                        "id_token" to idToken,
                        "nonce" to rawNonce,
                    ),
                )
                if (res.isSuccessful) {
                    val parsed = SupabaseAuthParser.parseAuthPayload(res.body().orEmpty())
                    val session = parsed.session
                    if (session != null) {
                        applyAuthenticatedSession(
                            session.copy(
                                provider = "google",
                                fullName = session.fullName.ifBlank { fallbackName.orEmpty() },
                            ),
                            parsed.addresses,
                        )
                        true
                    } else {
                        _authError.value = if (preferArabic) {
                            "تعذر قراءة بيانات جلسة جوجل من الخادم. حاول مرة أخرى أو استخدم المتصفح."
                        } else {
                            "Could not parse Google session from server. Please retry or use Browser sign-in."
                        }
                        false
                    }
                } else {
                    _authError.value = SupabaseAuthParser.parseErrorMessage(res.errorBody()?.string(), preferArabic)
                    false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _authError.value = e.message ?: if (preferArabic) "تعذر الدخول بحساب جوجل" else "Google sign-in failed"
            false
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun prepareGoogleOAuthUrl(preferArabic: Boolean): String? {
        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            _authError.value = if (preferArabic) {
                "الخدمة غير متاحة حالياً، يرجى المحاولة لاحقاً."
            } else {
                "Service is temporarily unavailable. Please try again later."
            }
            return null
        }
        clearMessages()
        val verifier = SupabaseAuthParser.generateCodeVerifier()
        val challenge = SupabaseAuthParser.computeS256Challenge(verifier)
        store.savePkceVerifier(verifier)
        return SupabaseAuthParser.buildGoogleOAuthUrl(
            credentials = creds,
            redirectTo = AuthConfig.OAUTH_REDIRECT_URI,
            codeChallenge = challenge,
        )
    }

    suspend fun handleOAuthCallbackUri(uriString: String, preferArabic: Boolean): Boolean {
        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            _authError.value = if (preferArabic) {
                "الخدمة غير متاحة حالياً، يرجى المحاولة لاحقاً."
            } else {
                "Service is temporarily unavailable. Please try again later."
            }
            return false
        }
        val params = SupabaseAuthParser.extractCallbackParams(uriString)
        if (!params.error.isNullOrBlank()) {
            _authError.value = SupabaseAuthParser.parseErrorMessage(params.error, preferArabic)
            return false
        }

        clearMessages()
        _isLoading.value = true
        return try {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                val code = params.code
                val tokenFromFragment = params.accessToken
                if (!code.isNullOrBlank()) {
                    val verifier = store.peekPkceVerifier()
                    if (verifier.isNullOrBlank()) {
                        _authError.value = if (preferArabic) {
                            "انتهت جلسة التحقق، حاول تسجيل الدخول مرة أخرى."
                        } else {
                            "Verification session expired. Please try again."
                        }
                        return@withContext false
                    }
                    val res = api.token(
                        grantType = "pkce",
                        payload = mapOf(
                            "auth_code" to code,
                            "code_verifier" to verifier,
                        ),
                    )
                    if (res.isSuccessful) {
                        store.clearPkceVerifier()
                        val body = res.body().orEmpty()
                        var parsed = SupabaseAuthParser.parseAuthPayload(body)
                        if (parsed.session == null) {
                            val rawToken = (body["access_token"] as? String)?.trim().orEmpty()
                            val rawRefresh = (body["refresh_token"] as? String)?.trim().orEmpty()
                            if (rawToken.isNotBlank()) {
                                val userRes = api.getUser("Bearer $rawToken")
                                if (userRes.isSuccessful) {
                                    parsed = SupabaseAuthParser.parseAuthPayload(
                                        body = userRes.body().orEmpty(),
                                        fallbackAccessToken = rawToken,
                                        fallbackRefreshToken = rawRefresh,
                                    )
                                }
                            }
                        }
                        val session = parsed.session
                        if (session != null) {
                            applyAuthenticatedSession(session.copy(provider = "google"), parsed.addresses)
                            return@withContext true
                        }
                        _authError.value = if (preferArabic) {
                            "تعذر قراءة بيانات الحساب بعد المصادقة."
                        } else {
                            "Could not read user profile after Google authentication."
                        }
                    } else {
                        if (res.code() in 400..499) {
                            store.clearPkceVerifier()
                        }
                        _authError.value = SupabaseAuthParser.parseErrorMessage(res.errorBody()?.string(), preferArabic)
                    }
                    false
                } else if (!tokenFromFragment.isNullOrBlank()) {
                    store.clearPkceVerifier()
                    val res = api.getUser("Bearer $tokenFromFragment")
                    if (res.isSuccessful) {
                        val parsed = SupabaseAuthParser.parseAuthPayload(
                            body = res.body().orEmpty(),
                            fallbackAccessToken = tokenFromFragment,
                            fallbackRefreshToken = params.refreshToken.orEmpty(),
                        )
                        val session = parsed.session
                        if (session != null) {
                            applyAuthenticatedSession(session.copy(provider = "google"), parsed.addresses)
                            return@withContext true
                        }
                    } else {
                        _authError.value = SupabaseAuthParser.parseErrorMessage(res.errorBody()?.string(), preferArabic)
                    }
                    false
                } else {
                    _authError.value = if (preferArabic) {
                        "لم يكتمل التحقق من حساب جوجل، يرجى المحاولة مرة أخرى."
                    } else {
                        "Google verification was not completed. Please try again."
                    }
                    false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _authError.value = e.message ?: if (preferArabic) "فشل الدخول عبر جوجل" else "Google sign-in failed"
            false
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun updateContactInfo(
        fullName: String,
        phone: String,
        walletPhone: String? = null,
    ) {
        val current = _currentUser.value ?: return
        val updated = current.copy(
            fullName = fullName.trim().ifBlank { current.fullName },
            phone = phone.trim(),
            walletPhone = walletPhone?.trim() ?: current.walletPhone,
        )
        _currentUser.value = updated
        store.saveSession(updated)
        syncMetadataToSupabase(updated, _savedAddresses.value)
    }

    suspend fun addSavedAddress(
        label: String,
        area: String,
        block: String,
        street: String,
        house: String,
        phone: String,
        makeDefault: Boolean = true,
    ): SavedAddress? {
        val user = _currentUser.value ?: return null
        val cleanArea = area.trim()
        if (cleanArea.isEmpty()) return null

        val newAddress = SavedAddress(
            id = UUID.randomUUID().toString(),
            userId = user.userId,
            label = label.trim().ifBlank { cleanArea },
            area = cleanArea,
            block = block.trim(),
            street = street.trim(),
            house = house.trim(),
            phone = phone.trim().ifBlank { user.phone },
            isDefault = makeDefault,
            createdAt = System.currentTimeMillis(),
        )

        val currentList = _savedAddresses.value
        val normalized = if (makeDefault) {
            currentList.map { it.copy(isDefault = false) }
        } else {
            currentList
        }
        val nextList = listOf(newAddress) + normalized
        _savedAddresses.value = nextList
        store.saveSavedAddresses(user.userId, nextList)
        syncMetadataToSupabase(user, nextList)
        return newAddress
    }

    suspend fun selectDefaultAddress(addressId: String) {
        val user = _currentUser.value ?: return
        val nextList = _savedAddresses.value.map {
            it.copy(isDefault = it.id == addressId)
        }
        _savedAddresses.value = nextList
        store.saveSavedAddresses(user.userId, nextList)
        syncMetadataToSupabase(user, nextList)
    }

    suspend fun deleteSavedAddress(addressId: String) {
        val user = _currentUser.value ?: return
        var nextList = _savedAddresses.value.filterNot { it.id == addressId }
        if (nextList.isNotEmpty() && nextList.none { it.isDefault }) {
            nextList = nextList.mapIndexed { idx, addr -> addr.copy(isDefault = idx == 0) }
        }
        _savedAddresses.value = nextList
        store.saveSavedAddresses(user.userId, nextList)
        syncMetadataToSupabase(user, nextList)
    }

    suspend fun signOut() {
        val current = _currentUser.value
        _currentUser.value = null
        _savedAddresses.value = emptyList()
        clearMessages()
        store.clearSession()

        val creds = credentialsProvider()
        if (current != null && creds.isConfigured) {
            runCatching {
                withContext(Dispatchers.IO) {
                    authServiceFactory(creds).logout("Bearer ${current.accessToken}")
                }
            }
        }
    }

    private suspend fun applyAuthenticatedSession(
        session: UserSession,
        remoteAddresses: List<SavedAddress>,
    ) {
        val localAddresses = store.loadSavedAddresses(session.userId)
        val profileData = fetchUserProfileRow(session)

        val resolvedSession = if (profileData != null) {
            val profName = (profileData["full_name"] as? String)?.trim().orEmpty()
            val profPhone = (profileData["phone"] as? String)?.trim().orEmpty()
            val profAvatar = (profileData["avatar_url"] as? String)?.trim().orEmpty()
            val profId = profileData["id"]
                ?.toString()
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val profRole = listOf("role", "user_role", "account_role", "account_type", "user_type", "type")
                .firstNotNullOfOrNull { key ->
                    (profileData[key] as? String)
                        ?.trim()
                        ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                }.orEmpty()
            val profWalletBalance = listOf("wallet_balance", "balance", "wallet", "credit_balance")
                .firstNotNullOfOrNull { key ->
                    val raw = profileData[key]
                    when (raw) {
                        is Number -> raw.toDouble()
                        is String -> raw.trim().toDoubleOrNull()
                        else -> null
                    }
                }
            val profWalletPhone = listOf(
                "wallet_phone",
                "mobile_wallet_phone",
                "bank_wallet_phone",
                "instapay_phone",
                "ewallet_phone",
                "wallet_mobile",
            ).firstNotNullOfOrNull { key ->
                (profileData[key] as? String)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            }.orEmpty()

            session.copy(
                fullName = session.fullName.ifBlank { profName },
                phone = session.phone.ifBlank { profPhone },
                avatarUrl = session.avatarUrl ?: profAvatar.takeIf { it.isNotBlank() },
                role = profRole.ifBlank { session.role },
                profileId = profId.ifBlank { session.profileId.ifBlank { session.userId } },
                walletBalance = profWalletBalance ?: session.walletBalance,
                walletPhone = profWalletPhone.ifBlank { session.walletPhone },
            )
        } else {
            session.copy(
                profileId = session.profileId.ifBlank { session.userId },
            )
        }

        val profileAddress = (profileData?.get("address") as? String)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { rawAddr ->
                SupabaseAuthParser.profileAddressToSavedAddress(
                    userId = resolvedSession.userId,
                    rawAddress = rawAddr,
                    phone = resolvedSession.phone,
                    isDefault = remoteAddresses.none { it.isDefault } && localAddresses.none { it.isDefault },
                )
            }

        val combined = buildList {
            addAll(remoteAddresses)
            addAll(localAddresses)
            if (profileAddress != null) add(profileAddress)
        }
            .distinctBy { it.id }
            .distinctBy { it.summary().trim().lowercase() }

        val mergedAddresses = if (combined.isNotEmpty() && combined.none { it.isDefault }) {
            combined.mapIndexed { idx, addr -> addr.copy(isDefault = idx == 0) }
        } else {
            combined
        }

        _currentUser.value = resolvedSession
        _savedAddresses.value = mergedAddresses
        store.saveSession(resolvedSession)
        store.saveSavedAddresses(resolvedSession.userId, mergedAddresses)
    }

    private suspend fun fetchUserProfileRow(session: UserSession): Map<String, Any?>? {
        val creds = credentialsProvider()
        if (!creds.isConfigured || session.accessToken.isBlank() || session.userId.isBlank()) return null
        return runCatching {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                val authHeader = "Bearer ${session.accessToken}"

                val byIdRes = runCatching {
                    api.fetchUserProfile(
                        authorization = authHeader,
                        idFilter = "eq.${session.userId}",
                    )
                }.getOrNull()
                if (byIdRes != null && byIdRes.isSuccessful) {
                    val row = byIdRes.body()?.firstOrNull()
                    if (row != null) return@withContext row
                }

                for (idCol in listOf("user_id", "auth_id")) {
                    val byUidRes = runCatching {
                        api.queryUserProfiles(
                            authorization = authHeader,
                            filters = mapOf(idCol to "eq.${session.userId}"),
                        )
                    }.getOrNull()
                    if (byUidRes != null && byUidRes.isSuccessful) {
                        val row = byUidRes.body()?.firstOrNull()
                        if (row != null) return@withContext row
                    }
                }

                val cleanEmail = session.email.trim()
                if (cleanEmail.isNotBlank()) {
                    for (op in listOf("eq.", "ilike.")) {
                        val byEmailRes = runCatching {
                            api.queryUserProfiles(
                                authorization = authHeader,
                                filters = mapOf("email" to "$op$cleanEmail"),
                            )
                        }.getOrNull()
                        if (byEmailRes != null && byEmailRes.isSuccessful) {
                            val row = byEmailRes.body()?.firstOrNull()
                            if (row != null) return@withContext row
                        }
                    }
                }

                null
            }
        }.getOrNull()
    }

    private suspend fun syncMetadataToSupabase(
        session: UserSession,
        addresses: List<SavedAddress>,
    ) {
        val creds = credentialsProvider()
        if (!creds.isConfigured || session.accessToken.isBlank()) return
        val defaultAddressSummary = (addresses.firstOrNull { it.isDefault } ?: addresses.firstOrNull())
            ?.summary()
            .orEmpty()
        runCatching {
            withContext(Dispatchers.IO) {
                val api = authServiceFactory(creds)
                api.updateUser(
                    authorization = "Bearer ${session.accessToken}",
                    payload = mapOf(
                        "data" to buildMap<String, Any?> {
                            put("full_name", session.fullName)
                            put("phone", session.phone)
                            put("wallet_phone", session.walletPhone)
                            if (defaultAddressSummary.isNotBlank()) {
                                put("address", defaultAddressSummary)
                            }
                            put("saved_addresses", SupabaseAuthParser.serializeAddressesForMetadata(addresses))
                        },
                    ),
                )
                if (session.effectiveProfileId.isNotBlank()) {
                    val baseProfilePayload = buildMap<String, Any?> {
                        put("id", session.effectiveProfileId)
                        put("full_name", session.fullName)
                        put("email", session.email)
                        put("phone", session.phone)
                        if (defaultAddressSummary.isNotBlank()) {
                            put("address", defaultAddressSummary)
                        }
                        session.avatarUrl?.takeIf { it.isNotBlank() }?.let {
                            put("avatar_url", it)
                        }
                    }
                    val withWalletPayload = if (session.walletPhone.isNotBlank()) {
                        baseProfilePayload + ("wallet_phone" to session.walletPhone)
                    } else {
                        baseProfilePayload
                    }
                    val upsertRes = api.upsertUserProfile(
                        authorization = "Bearer ${session.accessToken}",
                        payload = withWalletPayload,
                    )
                    if (!upsertRes.isSuccessful && upsertRes.code() == 400 && withWalletPayload.size > baseProfilePayload.size) {
                        api.upsertUserProfile(
                            authorization = "Bearer ${session.accessToken}",
                            payload = baseProfilePayload,
                        )
                    }
                }
            }
        }
    }

    private fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.contains("@") &&
            trimmed.substringAfter("@").contains(".") &&
            !trimmed.contains(" ")
    }
}
