# ValidacionDocumentos

Aplicacion Android para escanear codigos QR y validar documentos registrados en blockchain. La app lee el QR con la camara, extrae la informacion del documento, consulta un contrato inteligente y muestra si el documento es valido, quien lo emitio y la fecha asociada.

## Finalidad del proyecto

El proyecto esta orientado a la validacion rapida de documentos digitales desde un dispositivo Android. El flujo principal es:

1. Escanear un codigo QR.
2. Obtener del QR el hash del documento y los datos necesarios para consultar blockchain.
3. Consultar un contrato inteligente mediante RPC.
4. Mostrar el resultado de validacion en pantalla.

## Tecnologias utilizadas

- Kotlin como lenguaje principal.
- Java para el wrapper generado del contrato inteligente.
- Android Studio y Gradle Kotlin DSL.
- Jetpack Compose para la interfaz de usuario.
- Navigation Compose para la navegacion entre pantallas.
- CameraX para la vista previa y captura desde camara.
- Google ML Kit Barcode Scanning para leer codigos QR.
- Web3j para la integracion con blockchain y contratos inteligentes.
- Bouncy Castle para soporte criptografico.

## Estructura principal

- `app/src/main/java/com/jmcenram/validaciondocumentos/MainActivity.kt`: UI, escaneo QR, navegacion y presentacion del resultado.
- `app/src/main/java/com/jmcenram/validaciondocumentos/blockchain/service/BlockchainService.kt`: acceso de solo lectura al contrato inteligente.
- `app/src/main/java/com/jmcenram/validaciondocumentos/blockchain/contract/RegistroDocumentos.java`: wrapper generado del contrato.
- `app/src/main/java/com/jmcenram/validaciondocumentos/blockchain/util/CryptoUtil.kt`: utilidades criptograficas.

## Requisitos

- Android Studio reciente con soporte para Kotlin y Compose.
- JDK 11.
- SDK de Android con `compileSdk 35`.
- Dispositivo fisico o emulador Android con camara o una fuente de imagen compatible para pruebas.
- Conexion a internet para consultar el nodo RPC configurado en el contenido del QR.

## Como compilar

### Desde Android Studio

1. Abrir la carpeta del proyecto en Android Studio.
2. Esperar la sincronizacion de Gradle.
3. Seleccionar un dispositivo o emulador.
4. Ejecutar la configuracion `app`.

### Desde linea de comandos

En Windows:

```powershell
.\gradlew.bat assembleDebug
```

En macOS o Linux:

```bash
./gradlew assembleDebug
```

El APK de depuracion se genera en:

`app/build/outputs/apk/debug/app-debug.apk`

## Permisos usados

- `CAMERA`: para escanear codigos QR.
- `INTERNET`: para consultar la red blockchain.
- `VIBRATE`: para dar feedback al usuario al detectar un QR.

## Notas

- El proyecto utiliza `minSdk 26`, `targetSdk 35` y `compileSdk 35`.
- La validacion depende de que el QR contenga datos validos como hash, direccion del contrato y URL RPC.
- La compilacion de verificacion con `assembleDebug` se ejecuto correctamente en este entorno.
