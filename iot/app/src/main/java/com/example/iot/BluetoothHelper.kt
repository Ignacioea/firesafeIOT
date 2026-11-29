package com.example.iot

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

object BluetoothHelper {

    // UUID estándar SPP (Serial Port Profile) del HC-05
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var inputStream: InputStream? = null
    private var lecturaJob: Job? = null
    private var reconexionJob: Job? = null

    //datos para la reconexión automática
    private var appContext: Context? = null
    private var ultimaMacConectada: String? = null
    private var ultimoNombreConectado: String? = null
    private var desconexionManual = false
    // Estados observables en tiempo real para las 3 pantallas
    var conectado by mutableStateOf(false)
    var reconectando by mutableStateOf(false)
    var nombreDispositivo by mutableStateOf("")
    var temperaturaRecibida by mutableStateOf("28,4")
    var alertaFuegoActiva by mutableStateOf(false)
    var ultimoLogRaw by mutableStateOf("Esperando conexión con HC-05...")

    // estado del hardware
    var estadoBuzzer by mutableStateOf(EstadoBuzzer.REPOSO)
    var estadoCompuertas by mutableStateOf(EstadoCompuertas.CERRADAS)
    @SuppressLint("MissingPermission")
    fun conectar(
        context: Context,
        mac: String,
        nombre: String,
        onResultado: (Boolean, String) -> Unit
    ) {
        desconexionManual = false
        reconexionJob?.cancel()
        appContext = context.applicationContext
        ultimaMacConectada = mac
        ultimoNombreConectado = nombre
        CoroutineScope(Dispatchers.IO).launch {
            try {
                cerrarStreamsYSocket()
                val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                val adapter = btManager?.adapter
                val device = adapter?.getRemoteDevice(mac)

                val nuevoSocket = device?.createRfcommSocketToServiceRecord(SPP_UUID)
                nuevoSocket?.connect()

                socket = nuevoSocket
                outputStream = nuevoSocket?.outputStream
                inputStream = nuevoSocket?.inputStream

                withContext(Dispatchers.Main) {
                    conectado = true
                    reconectando = false
                    nombreDispositivo = nombre
                    ultimoLogRaw = "Conectado a $nombre ($mac)"
                    onResultado(true, "Conectado a $nombre")
                }

                iniciarEscucha()
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    conectado = false
                    nombreDispositivo = ""
                    ultimoLogRaw = "Error: ${t.message}"
                    onResultado(false, "No se pudo conectar: ${t.message}")
                }
            }
        }
    }

    private fun iniciarEscucha() {
        lecturaJob?.cancel()
        lecturaJob = CoroutineScope(Dispatchers.IO).launch {
            launch {
                while (isActive && conectado) {
                    enviarComando("H")
                    delay(2000L)
                }
            }

            val buffer = ByteArray(1024)
            var acumulado = ""

            while (isActive && conectado) {
                try {
                    val bytes = inputStream?.read(buffer) ?: break
                    if (bytes > 0) {
                        acumulado += String(buffer, 0, bytes)
                        while (acumulado.contains("\n")) {
                            val linea = acumulado.substringBefore("\n").trim()
                            acumulado = acumulado.substringAfter("\n")
                            if (linea.isNotEmpty()) {
                                procesarLineaArduino(linea)
                            }
                        }
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) {
                        conectado = false
                        nombreDispositivo = ""
                        ultimoLogRaw = "Conexión Bluetooth perdida"
                    }
                    // si la caida no fue porque el usuario presionó "desconectar"
                    if (!desconexionManual){
                        iniciarReconexionAutomatica()
                    }
                    break
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun iniciarReconexionAutomatica() {
        val mac = ultimaMacConectada ?: return
        val nombre = ultimoNombreConectado ?: "HC-05"
        val ctx = appContext ?: return

        reconexionJob?.cancel()
        reconexionJob = CoroutineScope(Dispatchers.IO).launch {
            withContext(Dispatchers.Main) {
                reconectando = true
                ultimoLogRaw = "Señal perdida. Reintentando conexión con $nombre..."
            }

            while (isActive && !conectado && !desconexionManual) {
                delay(4000L) // Espera 4 segundos entre cada intento
                if (desconexionManual || conectado) break

                try {
                    cerrarStreamsYSocket()
                    val btManager = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                    val adapter = btManager?.adapter
                    val device = adapter?.getRemoteDevice(mac)

                    val nuevoSocket = device?.createRfcommSocketToServiceRecord(SPP_UUID)
                    nuevoSocket?.connect()

                    socket = nuevoSocket
                    outputStream = nuevoSocket?.outputStream
                    inputStream = nuevoSocket?.inputStream

                    withContext(Dispatchers.Main) {
                        conectado = true
                        reconectando = false
                        nombreDispositivo = nombre
                        ultimoLogRaw = "Reconectado automáticamente a $nombre"
                    }

                    iniciarEscucha()
                    break
                } catch (_: Throwable) {
                    withContext(Dispatchers.Main) {
                        ultimoLogRaw = "Buscando módulo $nombre..."
                    }
                }
            }

            withContext(Dispatchers.Main) {
                reconectando = false
            }
        }
    }

    private suspend fun procesarLineaArduino(linea: String) {
        withContext(Dispatchers.Main) {
            ultimoLogRaw = linea

            // Valida la trama estructurada con checksum <TEMP:28.4|EST:0|CHK:112>
            if (linea.startsWith("<") && linea.endsWith(">")) {
                val contenido = linea.removePrefix("<").removeSuffix(">")
                val partes = contenido.split("|CHK:")
                if (partes.size == 2) {
                    val cuerpo = partes[0]
                    val chkRecibido = partes[1].toIntOrNull()
                    val chkCalculado = cuerpo.sumOf { it.code }

                    if (chkRecibido != null && chkRecibido == chkCalculado) {
                        val matchTemp = Regex("""TEMP:(\d+[.,]\d+)""").find(cuerpo)
                        if (matchTemp != null) {
                            temperaturaRecibida = matchTemp.groupValues[1].replace('.', ',')
                        }
                    }
                }
                return@withContext
            }

            // Extrae el número de temperatura de mensajes de texto libres (como ALERTA_OFFLINE o 'S')
            val matchTemp = Regex("""(\d+[.,]\d+)""").find(linea)
            if (matchTemp != null) {
                temperaturaRecibida = matchTemp.value.replace('.', ',')
            }

            // Detecta alertas guardadas en la EEPROM mientras no había conexión
            if (linea.contains("ALERTA_OFFLINE", ignoreCase = true)) {
                val tempOffline = matchTemp?.value?.replace(',', '.')?.toDoubleOrNull() ?: 36.0
                FirebaseHelper.registrarEventoSiCambio(
                    descripcion = "Alerta recuperada desde memoria EEPROM (ocurrida sin conexión)",
                    temperatura = tempOffline,
                    nuevoEstadoAlarma = "Alerta Offline ($tempOffline °C)",
                    nuevoEstadoCompuerta = estadoCompuertas.etiqueta
                )
                return@withContext
            }

            // Detecta si el Arduino disparó la alerta de incendio en vivo
            if (linea.contains("ALERTA", ignoreCase = true) || linea.contains("INCENDIO", ignoreCase = true)) {
                alertaFuegoActiva = true
                estadoBuzzer = EstadoBuzzer.ACTIVO_ALERTA
                estadoCompuertas = EstadoCompuertas.ABIERTAS_TOTAL

                val tempNumerica = temperaturaRecibida.replace(',', '.').toDoubleOrNull() ?: 36.0
                FirebaseHelper.registrarEventoSiCambio(
                    descripcion = "Alerta automática por alta temperatura (Umbral superado)",
                    temperatura = tempNumerica,
                    nuevoEstadoAlarma = EstadoBuzzer.ACTIVO_ALERTA.etiqueta,
                    nuevoEstadoCompuerta = EstadoCompuertas.ABIERTAS_TOTAL.etiqueta
                )
            } else if (linea.contains("NORMAL", ignoreCase = true) || linea.contains("RESET", ignoreCase = true)) {
                alertaFuegoActiva = false
                estadoBuzzer = EstadoBuzzer.REPOSO
            }
        }
    }

    fun enviarComando(comando: String) {
        if (!conectado) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                outputStream?.write(comando.toByteArray())
                outputStream?.flush()
            } catch (_: Exception) { }
        }
    }

    private fun cerrarStreamsYSocket() {
        lecturaJob?.cancel()
        try {
            inputStream?.close()
            outputStream?.close()
            socket?.close()
        } catch (_: Exception) { }
        socket = null
    }
    fun desconectar(){
        desconexionManual = true
        reconexionJob?.cancel()
        reconectando = false
        cerrarStreamsYSocket()
        conectado = false
        nombreDispositivo = ""
        ultimoLogRaw = "Desconectado manualmente"

    }
}