package com.jmcenram.validaciondocumentos.blockchain.service

import android.util.Log
import com.jmcenram.validaciondocumentos.blockchain.contract.RegistroDocumentos
import org.bouncycastle.util.test.FixedSecureRandom
import org.web3j.protocol.Web3j
import org.web3j.protocol.http.HttpService
import org.web3j.tx.ReadonlyTransactionManager
import org.web3j.tx.gas.DefaultGasProvider
import org.web3j.utils.Numeric
import java.math.BigInteger

class BlockchainService {

    // ===============================
    // DTO
    // ===============================
    data class DocumentoDTO(
        val hash: String,
        val fecha: String,
        val emisor: String,
        val estado: BigInteger
    )

    // ===============================
    // VERIFICAR (simple)
    // ===============================
    fun verificarDocumento(
        hash: String,
        contractAddress: String,
        rpcUrl: String
    ): Boolean {

        Log.i("BLOCKCHAIN", "==== VERIFICAR DOCUMENTO ====")

        return try {

            val web3j = Web3j.build(HttpService(rpcUrl))
            val txManager = ReadonlyTransactionManager(web3j, contractAddress)

            val contrato = RegistroDocumentos.load(
                contractAddress,
                web3j,
                txManager,
                DefaultGasProvider()
            )

            val hashBytes = hexToBytes32(hash) ?: return false

            val resultado = contrato.verificarDocumento(hashBytes).send()

            Log.i("BLOCKCHAIN", "Resultado verificar: $resultado")

            resultado

        } catch (e: Exception) {
            Log.e("BLOCKCHAIN", "Error verificarDocumento", e)
            false
        }
    }

    // ===============================
    // OBTENER DOCUMENTO COMPLETO
    // ===============================
    fun obtenerDocumentoCompleto(
        hash: String,
        contractAddress: String,
        rpcUrl: String
    ): DocumentoDTO? {

        Log.i("BLOCKCHAIN", "==== OBTENER DOCUMENTO COMPLETO ====")

        try {

            // Validaciones de entrada.
            if (hash.isBlank() || contractAddress.isBlank() || rpcUrl.isBlank()) {
                Log.e("BLOCKCHAIN", "Parámetros inválidos")
                return null
            }

            Log.i("BLOCKCHAIN", "Hash: $hash")
            Log.i("BLOCKCHAIN", "Contrato: $contractAddress")
            Log.i("BLOCKCHAIN", "RPC: $rpcUrl")

            // Conexion al nodo RPC.
            val web3j = Web3j.build(HttpService(rpcUrl))
            val version = web3j.web3ClientVersion().send()

            Log.i("BLOCKCHAIN", "Conectado a: ${version.web3ClientVersion}")

            val txManager = ReadonlyTransactionManager(web3j, contractAddress)

            val contrato = RegistroDocumentos.load(
                contractAddress,
                web3j,
                txManager,
                DefaultGasProvider()
            )

            // Conversion del hash al formato bytes32.
            val hashBytes = hexToBytes32(hash) ?: return null

            Log.i("BLOCKCHAIN", "Llamando a obtenerDocumento...")

            val result = contrato.obtenerDocumento(hashBytes).send()

            val hashDevuelto = Numeric.toHexString(result.component1())
            val fecha = result.component2().toString()
            val emisor = result.component3()
            val estado = result.component4()

            Log.i("BLOCKCHAIN", "==== RESPUESTA ====")
            Log.i("BLOCKCHAIN", "Hash: $hashDevuelto")
            Log.i("BLOCKCHAIN", "Fecha: $fecha")
            Log.i("BLOCKCHAIN", "Emisor: $emisor")
            Log.i("BLOCKCHAIN", "Estado: $estado")

            return DocumentoDTO(
                hash = hashDevuelto,
                fecha = fecha,
                emisor = emisor,
                estado = estado
            )

        } catch (e: Exception) {
            Log.e("BLOCKCHAIN", "Error obtenerDocumentoCompleto", e)
            return null
        }
    }

    // ===============================
    // UTIL
    // ===============================
    private fun hexToBytes32(hash: String): ByteArray? {
        return try {

            val hashHex = if (hash.startsWith("0x")) hash else "0x$hash"

            val bytes = Numeric.hexStringToByteArray(hashHex)

            if (bytes.size != 32) {
                Log.e("BLOCKCHAIN", "Hash no es bytes32 (${bytes.size})")
                return null
            }

            bytes

        } catch (e: Exception) {
            Log.e("BLOCKCHAIN", "Error convirtiendo hash", e)
            null
        }
    }
}
