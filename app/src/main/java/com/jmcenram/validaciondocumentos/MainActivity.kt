package com.jmcenram.validaciondocumentos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.*
import android.util.Base64
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.compose.*
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.jmcenram.validaciondocumentos.blockchain.service.BlockchainService
import com.jmcenram.validaciondocumentos.ui.theme.ValidacionDocumentosTheme
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.zip.Inflater

class MainActivity : ComponentActivity() {

    private lateinit var cameraExecutor: ExecutorService
    private lateinit var cameraProvider: ProcessCameraProvider
    private lateinit var previewView: PreviewView

    private val scanner by lazy { BarcodeScanning.getClient() }
    private val toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 100)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    /**
     * Inicializa la actividad, solicita permiso de camara si es necesario y monta la UI principal.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }

        cameraExecutor = Executors.newSingleThreadExecutor()

        setContent {
            ValidacionDocumentosTheme {
                AppNavigation()
            }
        }
    }

    /**
     * Libera los recursos asociados al escaner cuando la actividad se destruye.
     */
    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        toneGenerator.release()
    }

    // ================= NAV =================

    /**
     * Define la navegacion entre la pantalla de escaneo y la pantalla de resultado.
     */
    @Composable
    fun AppNavigation() {
        val navController = rememberNavController()

        NavHost(navController, startDestination = "scanner") {

            composable("scanner") {
                ScannerScreen { data ->
                    val encoded = URLEncoder.encode(data, "UTF-8")
                    navController.navigate("result/$encoded")
                }
            }

            composable("result/{data}") { backStackEntry ->
                val rawData = backStackEntry.arguments?.getString("data") ?: ""
                val data = try {
                    URLDecoder.decode(rawData, "UTF-8")
                } catch (e: Exception) {
                    rawData
                }
                ResultScreen(data, navController)
            }
        }
    }

    // ================= SCANNER =================

    /**
     * Muestra la previsualizacion de camara e inicia el analisis del QR.
     *
     * @param onResult callback que recibe el resultado procesado del QR.
     */
    @Composable
    fun ScannerScreen(onResult: (String) -> Unit) {

        var started by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            val future = ProcessCameraProvider.getInstance(this@MainActivity)

            future.addListener({
                cameraProvider = future.get()

                if (!started) {
                    startCamera(onResult)
                    started = true
                }

            }, ContextCompat.getMainExecutor(this@MainActivity))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0F172A), Color(0xFF1E293B))
                    )
                )
        ) {

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    previewView = PreviewView(it)
                    previewView
                }
            )

            Box(
                modifier = Modifier
                    .size(250.dp)
                    .align(Alignment.Center)
                    .border(3.dp, Color(0xFF22C55E), RoundedCornerShape(20.dp))
            )

            Text(
                text = stringResource(R.string.scan_qr),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(40.dp)
            )
        }
    }

    // ================= FEEDBACK =================

    /**
     * Reproduce vibracion y sonido para confirmar la deteccion de un QR.
     */
    @RequiresPermission(Manifest.permission.VIBRATE)
    private fun feedbackScan() {
        try {
            val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        120,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                vibrator.vibrate(120)
            }

            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 150)

        } catch (e: Exception) {
            Log.e("FEEDBACK", "Error vibración/sonido", e)
        }
    }

    // ================= CAMERA =================

    private var qrProcesado = false

    /**
     * Configura CameraX y analiza cada frame hasta detectar un codigo QR.
     *
     * @param onResult callback que recibe el resultado procesado del QR.
     */
    private fun startCamera(onResult: (String) -> Unit) {

        qrProcesado = false

        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }

        val analyzer = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        analyzer.setAnalyzer(cameraExecutor) { imageProxy ->

            try {

                val mediaImage = imageProxy.image ?: run {
                    imageProxy.close()
                    return@setAnalyzer
                }

                if (qrProcesado) {
                    imageProxy.close()
                    return@setAnalyzer
                }

                val image = InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.imageInfo.rotationDegrees
                )

                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val value = barcodes.firstOrNull()?.rawValue

                        if (value != null && !qrProcesado) {
                            qrProcesado = true

                            runOnUiThread {
                                feedbackScan()
                                cameraProvider.unbindAll()
                                procesarQR(value, onResult)
                            }
                        }
                    }
                    .addOnFailureListener {
                        Log.e("SCAN", "Error escaneo", it)
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }

            } catch (e: Exception) {
                Log.e("CAMERA", "Error analyzer", e)
                imageProxy.close()
            }
        }

        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(
            this,
            CameraSelector.DEFAULT_BACK_CAMERA,
            preview,
            analyzer
        )
    }

    // ================= PROCESAR QR =================

    /**
     * Extrae los datos del QR, consulta blockchain y construye la respuesta para la UI.
     *
     * @param qr contenido bruto leido desde el codigo QR.
     * @param onResult callback que recibe el resultado final serializado en JSON.
     */
    private fun procesarQR(qr: String, onResult: (String) -> Unit) {

        try {
            val jsonString = try {
                decompress(qr)
            } catch (e: Exception) {
                qr
            }

            val json = try {
                JSONObject(jsonString)
            } catch (e: Exception) {
                JSONObject()
            }

            val hash = json.optString("h")
            val contract = json.optString("c")
            val rpc = json.optString("r")
            val chainId = json.optLong("cid")
            val entidadesRaw = json.optString("e")

            // Construye el mapa de entidades usando la direccion como clave.
            val entidadesMap = mutableMapOf<String, String>()

            if (entidadesRaw.isNotEmpty()) {
                val entidadesSplit = entidadesRaw.split(";")

                for (entidad in entidadesSplit) {
                    val parts = entidad.split("\\|".toRegex())
                    if (parts.size == 2) {
                        val nombre = parts[0]
                        val address = parts[1].lowercase()
                        entidadesMap[address] = nombre
                    }
                }
            }

            val datosValidos = hash.isNotEmpty() &&
                    contract.isNotEmpty() &&
                    rpc.isNotEmpty()

            if (!datosValidos) {
                val result = JSONObject().apply {
                    put("hash", hash.ifEmpty { "N/A" })
                    put("valido", false)
                    put("estado", -1)
                    put("emisor", "QR inválido")
                    put("fecha", "-")
                    put("chainId", chainId)
                }

                onResult(result.toString())
                return
            }

            // Ejecuta la consulta blockchain fuera del hilo principal.
            Thread {
                try {
                    val service = BlockchainService()

                    val doc = service.obtenerDocumentoCompleto(hash, contract, rpc)

                    val estadoInt = doc?.estado?.toInt() ?: -1
                    val esValido = estadoInt == 1

                    val address = doc?.emisor?.lowercase() ?: ""
                    val nombreEmisor = entidadesMap[address] ?: "Desconocido"

                    val fechaFormateada = try {
                        val timestamp = doc?.fecha?.toLongOrNull() ?: 0
                        val date = Date(timestamp * 1000)
                        java.text.SimpleDateFormat(
                            "dd/MM/yyyy HH:mm",
                            Locale.getDefault()
                        ).format(date)
                    } catch (e: Exception) {
                        "Fecha inválida"
                    }

                    val result = JSONObject().apply {
                        put("hash", doc?.hash ?: hash)
                        put("valido", esValido)
                        put("estado", estadoInt)
                        put("emisor", nombreEmisor)
                        put("fecha", fechaFormateada)
                        put("chainId", chainId)
                    }

                    runOnUiThread {
                        onResult(result.toString())
                    }

                } catch (e: Exception) {
                    Log.e("BLOCKCHAIN", "Error blockchain", e)

                    val fallback = JSONObject().apply {
                        put("hash", hash)
                        put("valido", false)
                        put("estado", -1)
                        put("emisor", "Error conexión")
                        put("fecha", "-")
                        put("chainId", chainId)
                    }

                    runOnUiThread {
                        onResult(fallback.toString())
                    }
                }
            }.start()

        } catch (e: Exception) {
            Log.e("QR", "Error procesando QR", e)

            val fallback = JSONObject().apply {
                put("hash", "")
                put("valido", false)
                put("estado", -1)
                put("emisor", "Error")
                put("fecha", "Error")
                put("chainId", -1)
            }

            onResult(fallback.toString())
        }
    }

    // ================= DECOMPRESS =================

    /**
     * Intenta descomprimir una cadena codificada en Base64 usando inflater.
     *
     * @param data contenido de entrada posiblemente comprimido.
     * @return el contenido descomprimido o la cadena original si no puede descomprimirse.
     */
    fun decompress(data: String): String {
        return try {

            val decoded = Base64.decode(data, Base64.DEFAULT)
            val inflater = Inflater()
            inflater.setInput(decoded)

            val outputStream = ByteArrayOutputStream()
            val buffer = ByteArray(256)

            var loops = 0

            while (!inflater.finished() && loops < 100) {
                val count = inflater.inflate(buffer)
                if (count <= 0) break
                outputStream.write(buffer, 0, count)
                loops++
            }

            inflater.end()

            if (outputStream.size() == 0) data
            else outputStream.toString("UTF-8")

        } catch (e: Exception) {
            data
        }
    }

    // ================= RESULT =================

    /**
     * Muestra el resultado de validacion y vuelve automaticamente a la pantalla de escaneo.
     *
     * @param data resultado serializado en JSON.
     * @param navController controlador de navegacion usado para volver al escaner.
     */
    @Composable
    fun ResultScreen(data: String, navController: NavController) {

        val json = remember(data) {
            try {
                JSONObject(data)
            } catch (e: Exception) {
                JSONObject()
            }
        }

        val valido = json.optBoolean("valido")
        val emisor = json.optString("emisor")
        val fecha = json.optString("fecha")

        LaunchedEffect(Unit) {
            delay(2000)
            navController.navigate("scanner") {
                popUpTo("scanner") { inclusive = true }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (valido) Color(0xFF064E3B) else Color(0xFF7F1D1D),
                            Color(0xFF1E293B)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {

            Card(
                modifier = Modifier.padding(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF1E293B)
                )
            ) {

                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text(
                        text = if (valido)
                            stringResource(R.string.valid)
                        else
                            stringResource(R.string.invalid),
                        color = if (valido) Color(0xFF22C55E) else Color.Red,
                        style = MaterialTheme.typography.headlineMedium
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(stringResource(R.string.issuer), color = Color.Gray)
                    Text(emisor, color = Color.White)

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(stringResource(R.string.date), color = Color.Gray)
                    Text(fecha, color = Color.White)
                }
            }
        }
    }
}
