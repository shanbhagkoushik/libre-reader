package com.reader.app.core.database

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricPrompt.AuthenticationCallback
import androidx.biometric.BiometricPrompt.PromptInfo
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import net.sqlcipher.database.SupportOpenHelperFactory
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import java.util.concurrent.Executor
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.launch

/**
 * Provides encrypted database access with SQLCipher.
 * Handles key generation, storage in Android Keystore, and biometric authentication.
 */
class EncryptedDatabaseProvider private constructor(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val keystore: KeyStore,
    private val biometricExecutor: Executor,
) {

    companion object {
        private const val PREFS_NAME = "encryption_prefs"
        private const val KEY_ALIAS = "reader_db_encryption_key"
        private const val PREF_KEY_ENCRYPTION_ENABLED = "encryption_enabled"
        private const val PREF_KEY_HAS_MASTER_PASSWORD = "has_master_password"
        private const val PREF_KEY_SALT = "encryption_salt"
        private const val PREF_KEY_KEY_VERSION = "key_version"
        private const val MASTER_KEY_ALIAS = "master_key_alias"
        private const val DB_NAME = "reader_database"

        @Volatile
        private var INSTANCE: EncryptedDatabaseProvider? = null

        fun getInstance(context: Context): EncryptedDatabaseProvider {
            return INSTANCE ?: synchronized(this) {
                val instance = createInstance(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }

        private fun createInstance(context: Context): EncryptedDatabaseProvider {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val biometricExecutor = androidx.core.content.ContextCompat.getMainExecutor(context)
            return EncryptedDatabaseProvider(context, prefs, keystore, biometricExecutor)
        }

        fun clearInstance() {
            INSTANCE = null
        }
    }

    /**
     * Check if encryption is enabled
     */
    var isEncryptionEnabled: Boolean
        get() = prefs.getBoolean(PREF_KEY_ENCRYPTION_ENABLED, false)
        set(value) = prefs.edit().putBoolean(PREF_KEY_ENCRYPTION_ENABLED, value).apply()

    /**
     * Check if master password has been set up
     */
    var hasMasterPassword: Boolean
        get() = prefs.getBoolean(PREF_KEY_HAS_MASTER_PASSWORD, false)
        set(value) = prefs.edit().putBoolean(PREF_KEY_HAS_MASTER_PASSWORD, value).apply()

    /**
     * Initialize encryption on first launch - prompt for master password
     */
    suspend fun initializeEncryption(masterPassword: String): ByteArray {
        // Generate a random salt for key derivation
        val salt = generateSalt()
        prefs.edit().putString(PREF_KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP)).apply()

        // Derive encryption key from master password + salt
        val encryptionKey = deriveKey(masterPassword, salt)

        // Store the encryption key in Android Keystore
        storeKeyInKeystore(encryptionKey)

        // Mark that we have a master password
        hasMasterPassword = true
        isEncryptionEnabled = true
        prefs.edit().putInt(PREF_KEY_KEY_VERSION, 1).apply()

        return encryptionKey
    }

    /**
     * Unlock database using biometric authentication
     */
    suspend fun unlockWithBiometric(
        promptInfo: PromptInfo,
        onSuccess: (ByteArray) -> Unit,
        onError: (Int, String) -> Unit,
    ) {
        val biometricPrompt = BiometricPrompt(
            getFragmentActivity(context),
            biometricExecutor,
            object : AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    try {
                        val key = retrieveKeyFromKeystore()
                        onSuccess(key)
                    } catch (e: Exception) {
                        onError(0, "Failed to retrieve encryption key: ${e.message}")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errorCode, errString.toString())
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError(0, "Biometric authentication failed")
                }
            }
        )

        biometricPrompt.authenticate(promptInfo)
    }

    /**
     * Unlock database using master password (fallback)
     */
    suspend fun unlockWithMasterPassword(password: String): ByteArray? {
        val saltString = prefs.getString(PREF_KEY_SALT, null)
        if (saltString == null) return null

        val salt = Base64.decode(saltString, Base64.NO_WRAP)
        val derivedKey = deriveKey(password, salt)

        // Verify the derived key matches the stored key
        val storedKey = try {
            retrieveKeyFromKeystore()
        } catch (e: Exception) {
            return null
        }

        if (keysMatch(derivedKey, storedKey)) {
            return derivedKey
        }
        return null
    }

    /**
     * Change master password - re-encrypt database with new key
     */
    suspend fun changeMasterPassword(oldPassword: String, newPassword: String): Boolean {
        val currentKey = unlockWithMasterPassword(oldPassword)
        if (currentKey == null) return false

        // Generate new salt and derive new key
        val newSalt = generateSalt()
        val newKey = deriveKey(newPassword, newSalt)

        if (!rekeyDatabase(currentKey, newKey)) return false

        prefs.edit()
            .putString(PREF_KEY_SALT, Base64.encodeToString(newSalt, Base64.NO_WRAP))
            .apply()
        storeKeyInKeystore(newKey)

        // Increment key version
        val newVersion = prefs.getInt(PREF_KEY_KEY_VERSION, 1) + 1
        prefs.edit().putInt(PREF_KEY_KEY_VERSION, newVersion).apply()

        return true
    }

    /**
     * Disable encryption - delete encrypted database and revert to plain
     */
    fun disableEncryption(): Boolean {
        try {
            val key = retrieveKeyFromKeystore()
            AppDatabase.clearInstance()
            if (!rekeyDatabase(key, ByteArray(0))) return false

            // Delete the encryption key from keystore
            if (keystore.containsAlias(KEY_ALIAS)) {
                keystore.deleteEntry(KEY_ALIAS)
            }

            // Reset preferences
            prefs.edit()
                .putBoolean(PREF_KEY_ENCRYPTION_ENABLED, false)
                .putBoolean(PREF_KEY_HAS_MASTER_PASSWORD, false)
                .remove(PREF_KEY_SALT)
                .remove(PREF_KEY_KEY_VERSION)
                .apply()

            return true
        } catch (e: Exception) {
            return false
        }
    }

    private fun rekeyDatabase(currentKey: ByteArray, newKey: ByteArray): Boolean {
        val dbFile = File(context.getDatabasePath(DB_NAME).path)
        if (!dbFile.exists()) return true

        var db: SQLiteDatabase? = null
        return try {
            System.loadLibrary("sqlcipher")
            db = SQLiteDatabase.openOrCreateDatabase(
                dbFile.path,
                "",
                null,
                null,
                null,
            )
            db.execSQL("PRAGMA key = \"x'${Migrations.bytesToHex(currentKey)}'\"")
            if (newKey.isEmpty()) {
                db.execSQL("PRAGMA rekey = ''")
            } else {
                val newKeyHex = Migrations.bytesToHex(newKey)
                db.execSQL("PRAGMA rekey = \"x'$newKeyHex'\"")
            }
            db.close()
            true
        } catch (_: Exception) {
            db?.close()
            false
        }
    }

    /**
     * Get the encryption key for opening the database
     */
    fun getEncryptionKey(): ByteArray? {
        return if (isEncryptionEnabled) {
            try {
                retrieveKeyFromKeystore()
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }
    }

    /**
     * Get SupportOpenHelperFactory for Room database builder
     */
    fun getSafeHelperFactory(): SupportOpenHelperFactory? {
        val key = getEncryptionKey()
        return if (key != null) {
            SupportOpenHelperFactory(key)
        } else {
            null
        }
    }

    /**
     * Check if database needs migration to encryption
     */
    fun needsEncryptionMigration(): Boolean {
        return isEncryptionEnabled && !hasMasterPassword
    }

    /**
     * Get current key version for migration tracking
     */
    fun getKeyVersion(): Int {
        return prefs.getInt(PREF_KEY_KEY_VERSION, 1)
    }

    /**
     * Delete all data (for "Forgot Password" scenario)
     */
    fun deleteAllData() {
        disableEncryption()
        // Also delete any backup files
        context.deleteDatabase(DB_NAME)
    }

    // Private helper methods

    private fun generateSalt(): ByteArray {
        val salt = ByteArray(32)
        SecureRandom().nextBytes(salt)
        return salt
    }

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        // Use PBKDF2 with HMAC-SHA256 for key derivation
        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = javax.crypto.spec.PBEKeySpec(
            password.toCharArray(),
            salt,
            100000, // iterations
            256 // key length in bits
        )
        val secretKey = factory.generateSecret(spec)
        return secretKey.encoded
    }

    private fun storeKeyInKeystore(key: ByteArray) {
        try {
            // Delete existing key if present
            if (keystore.containsAlias(KEY_ALIAS)) {
                keystore.deleteEntry(KEY_ALIAS)
            }

            // Generate a new AES key in the keystore
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )

            val keyGenParameterSpec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
                .build()

            keyGenerator.init(keyGenParameterSpec)
            val secretKey = keyGenerator.generateKey()

            // Encrypt our derived key with the keystore key and store it
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val encryptedKey = cipher.doFinal(key)
            val iv = cipher.iv

            // Store encrypted key and IV in EncryptedSharedPreferences
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            val encryptedPrefs = EncryptedSharedPreferences.create(
                "encrypted_keys",
                masterKeyAlias,
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )

            encryptedPrefs.edit()
                .putString("encrypted_db_key", Base64.encodeToString(encryptedKey, Base64.NO_WRAP))
                .putString("encrypted_db_key_iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()

        } catch (e: Exception) {
            throw RuntimeException("Failed to store encryption key in Keystore", e)
        }
    }

    private fun retrieveKeyFromKeystore(): ByteArray {
        try {
            // Get the keystore key
            val secretKey = keystore.getKey(KEY_ALIAS, null) as SecretKey

            // Get encrypted key from EncryptedSharedPreferences
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            val encryptedPrefs = EncryptedSharedPreferences.create(
                "encrypted_keys",
                masterKeyAlias,
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )

            val encryptedKeyString = encryptedPrefs.getString("encrypted_db_key", null)
            val ivString = encryptedPrefs.getString("encrypted_db_key_iv", null)

            if (encryptedKeyString == null || ivString == null) {
                throw IllegalStateException("Encrypted key not found")
            }

            val encryptedKey = Base64.decode(encryptedKeyString, Base64.NO_WRAP)
            val iv = Base64.decode(ivString, Base64.NO_WRAP)

            // Decrypt the key
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val gcmSpec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)
            return cipher.doFinal(encryptedKey)

        } catch (e: Exception) {
            throw RuntimeException("Failed to retrieve encryption key from Keystore", e)
        }
    }

    private fun keysMatch(key1: ByteArray, key2: ByteArray): Boolean {
        if (key1.size != key2.size) return false
        var result = 0
        for (i in key1.indices) {
            result = result or (key1[i].toInt() xor key2[i].toInt())
        }
        return result == 0
    }

    @SuppressLint("RestrictedApi")
    private fun getFragmentActivity(context: Context): androidx.fragment.app.FragmentActivity {
        var currentContext = context
        while (currentContext is android.content.ContextWrapper) {
            if (currentContext is androidx.fragment.app.FragmentActivity) {
                return currentContext
            }
            currentContext = currentContext.baseContext
        }
        throw IllegalStateException("Context is not a FragmentActivity")
    }
}

/**
 * Extension function to get database encryption key for Room builder
 */
fun Context.getDatabaseEncryptionKey(): ByteArray? {
    return EncryptedDatabaseProvider.getInstance(this).getEncryptionKey()
}

/**
 * Extension function to get SupportOpenHelperFactory for Room builder
 */
fun Context.getSafeHelperFactory(): SupportOpenHelperFactory? {
    return EncryptedDatabaseProvider.getInstance(this).getSafeHelperFactory()
}
