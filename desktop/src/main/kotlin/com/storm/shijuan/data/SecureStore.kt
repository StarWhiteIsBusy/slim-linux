package com.storm.shijuan.data

import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object SecureStore {
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH = 128
    private const val PREFIX = "enc_v1:"

    private val DESKTOP_KEY = byteArrayOf(
        0x53, 0x6c, 0x69, 0x6d, 0x53, 0x65, 0x63, 0x75,
        0x72, 0x65, 0x43, 0x6f, 0x6f, 0x6b, 0x69, 0x65,
        0x4b, 0x65, 0x79, 0x32, 0x30, 0x32, 0x36, 0x21,
        0x4b, 0x65, 0x79, 0x53, 0x74, 0x6f, 0x72, 0x65
    )

    private fun getSecretKey(): SecretKey = SecretKeySpec(DESKTOP_KEY, "AES")

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            PREFIX + Base64.getEncoder().encodeToString(combined)
        }.getOrElse { plainText }
    }

    fun decrypt(cipherText: String): String {
        if (!cipherText.startsWith(PREFIX)) return cipherText
        val base64Data = cipherText.removePrefix(PREFIX)
        return runCatching {
            val combined = Base64.getDecoder().decode(base64Data)
            if (combined.size <= GCM_IV_LENGTH) return ""
            val iv = ByteArray(GCM_IV_LENGTH)
            val encryptedBytes = ByteArray(combined.size - GCM_IV_LENGTH)
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
            System.arraycopy(combined, GCM_IV_LENGTH, encryptedBytes, 0, encryptedBytes.size)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(encryptedBytes), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }
}
