package com.mediacompact.app

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal sealed interface UnlockResult {
    data object Success : UnlockResult
    data object Wrong : UnlockResult
    data class Wait(val seconds: Int) : UnlockResult
}

/**
 * Privacy lock. While locked the app shows only an empty home page; a hidden gesture there opens the PIN pad.
 * The PIN is kept as a salted PBKDF2 hash, and every fifth wrong attempt adds a growing wait.
 */
internal class PrivacyLock(context: Context) {
    private val resolver = context.contentResolver
    private val preferences = context.getSharedPreferences("media_compact_lock", Context.MODE_PRIVATE)
    private val mutableLocked = MutableStateFlow(preferences.getBoolean(KEY_LOCKED, false) || autoLock)
    val locked = mutableLocked.asStateFlow()

    val autoLock: Boolean get() = preferences.getBoolean(KEY_AUTO, false)
    val biometricUnlock: Boolean get() = preferences.getBoolean(KEY_BIOMETRIC, false)
    val pinLength: Int get() = preferences.getInt(KEY_LENGTH, DEFAULT_PIN.length)
    val usingDefaultPin: Boolean get() = preferences.getString(KEY_HASH, null) == null

    fun setAutoLock(enabled: Boolean) = preferences.edit().putBoolean(KEY_AUTO, enabled).apply()

    fun setBiometricUnlock(enabled: Boolean) = preferences.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()

    fun canUseBiometric(context: Context): Boolean = runCatching {
        when {
            Build.VERSION.SDK_INT >= 30 -> {
                val manager = context.getSystemService(BiometricManager::class.java)
                val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
                manager?.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
            }
            Build.VERSION.SDK_INT == 29 -> {
                @Suppress("DEPRECATION")
                context.getSystemService(BiometricManager::class.java)?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            }
            else -> context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        }
    }.getOrDefault(false)

    /** Unlocks after OS biometric verification succeeds, respecting any active brute-force cooldown wait. */
    fun unlockByBiometric(): UnlockResult {
        waitSeconds().takeIf { it > 0 }?.let { return UnlockResult.Wait(it) }
        preferences.edit().putBoolean(KEY_LOCKED, false).putInt(KEY_FAILS, 0).putLong(KEY_WAIT, 0).apply()
        mutableLocked.value = false
        return UnlockResult.Success
    }

    fun lock() {
        preferences.edit().putBoolean(KEY_LOCKED, true).apply()
        mutableLocked.value = true
    }

    /**
     * Seconds until another attempt is allowed; 0 when attempts are open. Measured on the monotonic clock so
     * changing the system time neither skips nor stretches the wait; after a reboot the full wait starts again.
     */
    fun waitSeconds(): Int {
        val duration = preferences.getLong(KEY_WAIT, 0)
        if (duration <= 0) return 0
        val boot = bootCount()
        var until = preferences.getLong(KEY_UNTIL, 0)
        if (preferences.getInt(KEY_BOOT, -1) != boot) {
            until = SystemClock.elapsedRealtime() + duration
            preferences.edit().putLong(KEY_UNTIL, until).putInt(KEY_BOOT, boot).apply()
        }
        val remaining = (until - SystemClock.elapsedRealtime()).coerceIn(0, duration)
        if (remaining == 0L) preferences.edit().putLong(KEY_WAIT, 0).apply()
        return ((remaining + 999) / 1000).toInt()
    }

    private fun bootCount() = runCatching { Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, 0) }.getOrDefault(0)

    /** Checks the PIN; slow on purpose, so call it off the main thread. Clears [pin] afterwards. */
    fun attempt(pin: CharArray): UnlockResult {
        try {
            waitSeconds().takeIf { it > 0 }?.let { return UnlockResult.Wait(it) }
            if (matches(pin)) {
                preferences.edit().putBoolean(KEY_LOCKED, false).putInt(KEY_FAILS, 0).putLong(KEY_WAIT, 0).apply()
                mutableLocked.value = false
                return UnlockResult.Success
            }
            val fails = preferences.getInt(KEY_FAILS, 0) + 1
            val wait = if (fails % 5 == 0) 30_000L * (fails / 5) else 0L
            preferences.edit()
                .putInt(KEY_FAILS, fails)
                .putLong(KEY_WAIT, wait)
                .putLong(KEY_UNTIL, SystemClock.elapsedRealtime() + wait)
                .putInt(KEY_BOOT, bootCount())
                .apply()
            return if (wait > 0) UnlockResult.Wait((wait / 1000).toInt()) else UnlockResult.Wrong
        } finally {
            pin.fill('\u0000')
        }
    }

    /** Replaces the PIN when [current] is right. Clears both arrays. */
    fun change(current: CharArray, next: CharArray): Boolean {
        try {
            if (!matches(current)) return false
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val hash = derive(next, salt)
            preferences.edit()
                .putString(KEY_HASH, encode(salt) + ":" + encode(hash))
                .putInt(KEY_LENGTH, next.size)
                .apply()
            return true
        } finally {
            current.fill('\u0000')
            next.fill('\u0000')
        }
    }

    /** The PIN as stored (salted hash and length) for a backup; null while the default PIN is in use. */
    fun exportPin(): Pair<String, Int>? = preferences.getString(KEY_HASH, null)?.let { it to pinLength }

    /** Whether a stored PIN from a backup has the shape this version writes: a 16-byte salt and a 32-byte hash. */
    fun validStoredPin(stored: String, length: Int): Boolean {
        if (length !in 4..8) return false
        val parts = stored.split(':')
        if (parts.size != 2) return false
        val salt = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull()
        val hash = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull()
        return salt?.size == 16 && hash?.size == 32
    }

    /**
     * Takes over the PIN of a backup once the user has typed it ([pin], checked against [stored]), and only while
     * this phone still uses the default PIN: nobody can end up locked out by a PIN they do not know. Slow on
     * purpose, so call it off the main thread. Clears [pin].
     */
    fun importPin(stored: String, length: Int, pin: CharArray): Boolean {
        try {
            if (!usingDefaultPin || !validStoredPin(stored, length) || pin.size != length) return false
            val parts = stored.split(':')
            val salt = Base64.decode(parts[0], Base64.NO_WRAP)
            val expected = Base64.decode(parts[1], Base64.NO_WRAP)
            if (!MessageDigest.isEqual(derive(pin, salt), expected)) return false
            preferences.edit().putString(KEY_HASH, stored).putInt(KEY_LENGTH, length).apply()
            return true
        } finally {
            pin.fill('\u0000')
        }
    }

    private fun matches(pin: CharArray): Boolean {
        val stored = preferences.getString(KEY_HASH, null) ?: return pin.contentEquals(DEFAULT_PIN.toCharArray())
        val parts = stored.split(':')
        if (parts.size != 2) return false
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val expected = Base64.decode(parts[1], Base64.NO_WRAP)
        return MessageDigest.isEqual(derive(pin, salt), expected)
    }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    companion object {
        const val DEFAULT_PIN = "0000"
        private const val ITERATIONS = 120_000
        private const val KEY_LOCKED = "locked"
        private const val KEY_AUTO = "auto_lock"
        private const val KEY_BIOMETRIC = "biometric_unlock"
        private const val KEY_HASH = "pin_hash"
        private const val KEY_LENGTH = "pin_length"
        private const val KEY_FAILS = "failed_attempts"
        private const val KEY_UNTIL = "wait_until_elapsed"
        private const val KEY_WAIT = "wait_duration"
        private const val KEY_BOOT = "wait_boot"

        fun promptBiometric(
            activity: Activity,
            signal: CancellationSignal,
            onAuthenticated: () -> Unit,
            onFailed: () -> Unit = {},
        ) {
            runCatching {
                val prompt = BiometricPrompt.Builder(activity)
                    .setTitle("验证身份以解锁")
                    .setNegativeButton("使用数字密码", activity.mainExecutor) { _, _ -> }
                    .build()
                prompt.authenticate(
                    signal,
                    activity.mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            onAuthenticated()
                        }

                        override fun onAuthenticationFailed() {
                            onFailed()
                        }
                    },
                )
            }
        }
    }
}
