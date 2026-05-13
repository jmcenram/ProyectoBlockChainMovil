package com.jmcenram.validaciondocumentos.blockchain.util

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtil {

    private const val ALGORITHM = "AES/CBC/PKCS5Padding"

    fun decrypt(encryptedData: String, secretKey: ByteArray): String {

        val decoded = Base64.decode(encryptedData, Base64.DEFAULT)

        // Extrae el IV desde los primeros 16 bytes del payload cifrado.
        val iv = decoded.copyOfRange(0, 16)
        val cipherText = decoded.copyOfRange(16, decoded.size)

        val cipher = Cipher.getInstance(ALGORITHM)
        val keySpec = SecretKeySpec(secretKey, "AES")
        val ivSpec = IvParameterSpec(iv)

        cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)

        val decrypted = cipher.doFinal(cipherText)

        return String(decrypted, Charsets.UTF_8)
    }
}
