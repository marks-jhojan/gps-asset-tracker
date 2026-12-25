package com.example.assettracker.util

import android.content.Context
import android.content.RestrictionsManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import com.example.assettracker.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class PreferencesManager(private val context: Context) {
    private val prefs=context.getSharedPreferences("asset_tracker_prefs",Context.MODE_PRIVATE)
    private val managed get()=(context.getSystemService(Context.RESTRICTIONS_SERVICE) as RestrictionsManager).applicationRestrictions
    val managedConfiguration get()=listOf("server_url","device_token","tracking_enabled").any { managed.containsKey(it) }
    var isTrackingEnabled: Boolean
        get()=if(managed.containsKey("tracking_enabled")) managed.getBoolean("tracking_enabled") else prefs.getBoolean("key_tracking_enabled",false)
        set(value) { prefs.edit().putBoolean("key_tracking_enabled",value).apply() }
    var baseUrl: String
        get()=managed.getString("server_url")?.takeIf { it.isNotBlank() } ?: prefs.getString("key_base_url",DEFAULT_BASE_URL)!!
        set(value) { prefs.edit().putString("key_base_url",normalizeUrl(value)).apply() }
    var frequencyProfile: String
        get()=prefs.getString("key_frequency_profile","CAMINANDO")!!
        set(value) { prefs.edit().putString("key_frequency_profile",value).apply() }
    var lastSyncTimestamp: Long
        get()=prefs.getLong("key_last_sync_timestamp",0)
        set(value) { prefs.edit().putLong("key_last_sync_timestamp",value).apply() }
    var syncMessage: String
        get()=prefs.getString("sync_message","Pendiente de configurar servidor")!!
        set(value) { prefs.edit().putString("sync_message",value).apply() }
    var startError: String
        get()=prefs.getString("start_error","")!!
        set(value) { prefs.edit().putString("start_error",value).apply() }
    var deviceToken: String
        get()=if(managed.containsKey("device_token")) managed.getString("device_token").orEmpty() else runCatching {
            val raw=prefs.getString("token_encrypted",null) ?: return@runCatching ""
            val parts=raw.split(":")
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),Charsets.UTF_8)
        }.getOrDefault("")
        set(value) {
            val cipher=Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE,key())
            val encrypted=Base64.encodeToString(cipher.iv,Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(value.toByteArray()),Base64.NO_WRAP)
            prefs.edit().putString("token_encrypted",encrypted).apply()
        }
    private fun key(): SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("AssetTrackerToken",null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("AssetTrackerToken",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    val hasAdminPin get()=prefs.contains("pin_hash")
    private fun hash(pin:String,salt:ByteArray)=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(pin.toCharArray(),salt,120000,256)).encoded
    fun setAdminPin(pin:String) {
        require(pin.matches(Regex("[0-9]{6,12}"))) { "Use entre 6 y 12 dígitos" }
        val salt=ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("pin_salt",Base64.encodeToString(salt,Base64.NO_WRAP))
            .putString("pin_hash",Base64.encodeToString(hash(pin,salt),Base64.NO_WRAP)).remove("key_admin_pin").apply()
    }
    fun checkAdminPin(pin:String):Boolean {
        if(System.currentTimeMillis()<prefs.getLong("pin_lock_until",0)) return false
        if(!hasAdminPin) return false
        val salt=Base64.decode(prefs.getString("pin_salt","")!!,Base64.NO_WRAP)
        val valid=MessageDigest.isEqual(hash(pin,salt),Base64.decode(prefs.getString("pin_hash","")!!,Base64.NO_WRAP))
        val attempts=if(valid) 0 else prefs.getInt("pin_attempts",0)+1
        prefs.edit().putInt("pin_attempts",if(attempts>=5) 0 else attempts)
            .putLong("pin_lock_until",if(attempts>=5) System.currentTimeMillis()+60000 else 0).apply()
        return valid
    }
    companion object {
        const val DEFAULT_BASE_URL="http://10.0.2.2:8000/"
        fun normalizeUrl(raw:String):String {
            val url=raw.trim().toHttpUrlOrNull() ?: error("URL inválida")
            require(url.username.isEmpty() && url.password.isEmpty() && url.query==null && url.fragment==null) { "URL sin credenciales, consulta ni fragmento" }
            require(url.isHttps || BuildConfig.DEBUG) { "La versión de producción requiere HTTPS" }
            return url.toString().trimEnd('/')+"/"
        }
    }
}
