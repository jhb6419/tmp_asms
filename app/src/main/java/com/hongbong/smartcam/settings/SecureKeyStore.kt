package com.hongbong.smartcam.settings

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API 키를 Android Keystore 의 AES-GCM 키로 암호화해 앱 전용 저장소에 보관한다.
 * 평문 키는 디스크·로그에 남기지 않는다. 복호화 실패(백업 복원·키 손상 등) 시 저장값을 지우고 null.
 */
class SecureKeyStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasKey(): Boolean = prefs.contains(K_CIPHER) && prefs.contains(K_IV)

    fun saveKey(apiKey: String): Boolean = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(K_IV, Base64.getEncoder().encodeToString(cipher.iv))
            .putString(K_CIPHER, Base64.getEncoder().encodeToString(encrypted))
            .apply()
        true
    } catch (e: Exception) {
        false
    }

    fun loadKey(): String? {
        val iv = prefs.getString(K_IV, null) ?: return null
        val data = prefs.getString(K_CIPHER, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.getDecoder().decode(iv)))
            String(cipher.doFinal(Base64.getDecoder().decode(data)), Charsets.UTF_8)
        } catch (e: Exception) {
            deleteKey()
            null
        }
    }

    fun deleteKey() {
        prefs.edit().remove(K_IV).remove(K_CIPHER).apply()
        try {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(ALIAS)
        } catch (e: Exception) {
            // 이미 없으면 무시
        }
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS = "smartcam_secure"
        const val K_IV = "key_iv"
        const val K_CIPHER = "key_cipher"
        const val ALIAS = "smartcam_api_key"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
