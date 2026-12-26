package dev.subpulse.app.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Hardware-backed encrypted storage for server URL, Sync Token, pairing metadata,
 * theme/display preferences, sidebar customization, privacy lock settings, and widget masking.
 */
class SecureStore(context: Context) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "subpulse_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    val serverUrl: String?
        get() = prefs.getString(KEY_SERVER_URL, null)

    val syncToken: String?
        get() = prefs.getString(KEY_SYNC_TOKEN, null)

    var installId: String
        get() = prefs.getString(KEY_INSTALL_ID, null) ?: ("and_" + UUID.randomUUID().toString().replace("-", "").take(16))
            .also { prefs.edit().putString(KEY_INSTALL_ID, it).apply() }
        set(value) = prefs.edit().putString(KEY_INSTALL_ID, value).apply()

    var ledgerId: String?
        get() = prefs.getString(KEY_LEDGER_ID, null)
        set(value) = prefs.edit().putString(KEY_LEDGER_ID, value).apply()

    var drEpoch: String?
        get() = prefs.getString(KEY_DR_EPOCH, null)
        set(value) = prefs.edit().putString(KEY_DR_EPOCH, value).apply()

    var cookieGen: String?
        get() = prefs.getString(KEY_COOKIE_GEN, null)
        set(value) = prefs.edit().putString(KEY_COOKIE_GEN, value).apply()

    var cookieSeq: Long
        get() = prefs.getLong(KEY_COOKIE_SEQ, 0L)
        set(value) = prefs.edit().putLong(KEY_COOKIE_SEQ, value).apply()

    var ackedMid: Long
        get() = prefs.getLong(KEY_ACKED_MID, 0L)
        set(value) = prefs.edit().putLong(KEY_ACKED_MID, value).apply()

    var lastSyncedAtMs: Long
        get() = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC_MS, value).apply()

    var biometricLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, value).apply()

    // A Glance session can outlive a widget update. Notify open sessions as well as the activity.
    private val amountMask by lazy { MutableStateFlow(prefs.getBoolean(KEY_WIDGET_HIDE_AMOUNTS, false)) }
    val amountMaskFlow: StateFlow<Boolean> get() = amountMask
    var widgetHideAmounts: Boolean
        get() = amountMask.value
        set(value) {
            prefs.edit().putBoolean(KEY_WIDGET_HIDE_AMOUNTS, value).apply()
            amountMask.value = value
        }

    /** "system" | "light" | "dark" */
    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, "system") ?: "system"
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value).apply()

    var showOriginalCurrency: Boolean
        get() = prefs.getBoolean(KEY_ORIG_CURRENCY, false)
        set(value) = prefs.edit().putBoolean(KEY_ORIG_CURRENCY, value).apply()

    var subsGridMode: Boolean
        get() = prefs.getBoolean(KEY_SUBS_GRID_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_SUBS_GRID_MODE, value).apply()

    val subsSortKey: String
        get() = prefs.getString(KEY_SUBS_SORT_KEY, "NEXT") ?: "NEXT"

    val subsSortAscending: Boolean
        get() = prefs.getBoolean(KEY_SUBS_SORT_ASC, true)

    fun setSubscriptionSort(key: String, ascending: Boolean) {
        prefs.edit()
            .putString(KEY_SUBS_SORT_KEY, key)
            .putBoolean(KEY_SUBS_SORT_ASC, ascending)
            .apply()
    }

    /** Default landing route id ("OVERVIEW", "SUBSCRIPTIONS", "CALENDAR", "REPORT", "WALLET", "FAMILY", "ASSISTANT") */
    var startPage: String
        get() = prefs.getString(KEY_START_PAGE, "OVERVIEW") ?: "OVERVIEW"
        set(value) = prefs.edit().putString(KEY_START_PAGE, value).apply()

    var hiddenNavIds: Set<String>
        get() = prefs.getString(KEY_HIDDEN_NAV, "").orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        set(value) = prefs.edit().putString(KEY_HIDDEN_NAV, value.joinToString(",")).apply()

    var navOrderIds: List<String>
        get() = prefs.getString(KEY_NAV_ORDER, "").orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        set(value) = prefs.edit().putString(KEY_NAV_ORDER, value.joinToString(",")).apply()

    var assistantConfigured: Boolean
        get() = prefs.getBoolean(KEY_ASSISTANT_CONFIGURED, false)
        set(value) = prefs.edit().putBoolean(KEY_ASSISTANT_CONFIGURED, value).apply()

    var assistantModel: String?
        get() = prefs.getString(KEY_ASSISTANT_MODEL, null)
        set(value) = prefs.edit().putString(KEY_ASSISTANT_MODEL, value).apply()

    var lastUpdateCheckMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply()

    var skippedUpdateTag: String?
        get() = prefs.getString(KEY_SKIPPED_UPDATE_TAG, null)
        set(value) = prefs.edit().putString(KEY_SKIPPED_UPDATE_TAG, value).apply()

    val isPaired: Boolean
        get() = !serverUrl.isNullOrBlank() && !syncToken.isNullOrBlank()

    fun recordSync(ledger: String, epoch: String, ack: Long, generation: String, seq: Long) {
        prefs.edit()
            .putString(KEY_LEDGER_ID, ledger)
            .putString(KEY_DR_EPOCH, epoch)
            .putLong(KEY_ACKED_MID, ack)
            .putString(KEY_COOKIE_GEN, generation)
            .putLong(KEY_COOKIE_SEQ, seq)
            .apply()
    }

    @Synchronized
    fun bind(base: String, token: String) {
        check(!isPaired)
        require(token.isNotBlank() && token.all { it.code in 33..126 })
        prefs.edit()
            .putString(KEY_SERVER_URL, base)
            .putString(KEY_SYNC_TOKEN, token)
            .resetSyncMetadata()
            .apply()
    }

    fun resetInstallation() = prefs.edit().remove(KEY_INSTALL_ID).resetSyncMetadata().apply()

    fun clearSyncState() = prefs.edit().resetSyncMetadata().apply()

    private fun SharedPreferences.Editor.resetSyncMetadata() =
        this
            .remove(KEY_LEDGER_ID)
            .remove(KEY_DR_EPOCH)
            .remove(KEY_COOKIE_GEN)
            .remove(KEY_COOKIE_SEQ)
            .remove(KEY_ACKED_MID)
            .remove(KEY_NEXT_MID)
            .remove(KEY_LAST_SYNC_MS)

    @Synchronized
    fun disconnect() {
        prefs.edit()
            .remove(KEY_SERVER_URL)
            .remove(KEY_SYNC_TOKEN)
            .remove(KEY_ASSISTANT_CONFIGURED)
            .remove(KEY_ASSISTANT_MODEL)
            .resetSyncMetadata()
            .apply()
    }

    companion object {
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_SYNC_TOKEN = "sync_token"
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_LEDGER_ID = "ledger_id"
        private const val KEY_DR_EPOCH = "dr_epoch"
        private const val KEY_COOKIE_GEN = "cookie_gen"
        private const val KEY_COOKIE_SEQ = "cookie_seq"
        private const val KEY_ACKED_MID = "acked_mid"
        private const val KEY_NEXT_MID = "next_mid"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_WIDGET_HIDE_AMOUNTS = "widget_hide_amounts"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ORIG_CURRENCY = "orig_currency"
        private const val KEY_SUBS_GRID_MODE = "subs_grid_mode"
        private const val KEY_SUBS_SORT_KEY = "subs_sort_key"
        private const val KEY_SUBS_SORT_ASC = "subs_sort_asc"
        private const val KEY_START_PAGE = "start_page"
        private const val KEY_HIDDEN_NAV = "hidden_nav"
        private const val KEY_NAV_ORDER = "nav_order"
        private const val KEY_ASSISTANT_CONFIGURED = "assistant_configured"
        private const val KEY_ASSISTANT_MODEL = "assistant_model"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
        private const val KEY_SKIPPED_UPDATE_TAG = "skipped_update_tag"
    }
}
