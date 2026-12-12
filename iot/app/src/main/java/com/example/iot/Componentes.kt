package com.example.iot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ColorFilter
import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.core.content.ContextCompat
import androidx.compose.material3.Button
import androidx.compose.ui.draw.alpha

//colores
val colorBordeSuave = Color(0xFFE2E8F0)
val colorOscuro = Color(0xFF152530)
val colorTextoGris = Color(0xFF8A949E)
val colorVerdeTexto = Color(0xFFC8E6C9)

val colorNaranja = Color(0xFFE8632B)

//estado del hardware (buzzer y servomotor)
enum class EstadoBuzzer(val etiqueta: String, val colorFondo: Color, val colorTexto: Color) {
    REPOSO("Inactivo (Reposo)", Color(0xFFE3F2EA), Color(0xFF1E7E48)),
    ACTIVO_MANUAL("Activo (Prueba Manual)", Color(0xFFFFE0D3), Color(0xFFE8632B)),
    ACTIVO_ALERTA("Activo (Alerta Térmica)", Color(0xFFFFEBEE), Color(0xFFD32F2F)),
    SILENCIADO("Silenciado por operador", Color(0xFFFFF8E1), Color(0xFFF57F17))
}
enum class EstadoCompuertas(val etiqueta: String, val grados: Int, val colorFondo: Color, val colorTexto: Color) {
    CERRADAS("Cerradas (0°)", 0, Color(0xFFE3F2EA), Color(0xFF1E7E48)),
    ABIERTAS_PARCIAL("Ventilación Parcial (45°)", 45, Color(0xFFFFF8E1), Color(0xFFF57F17)),
    ABIERTAS_TOTAL("Abiertas Evacuación (90°)", 90, Color(0xFFE3F2FD), Color(0xFF1976D2))
}




@Composable
fun Encabezado(titulo: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Panel de "+ titulo,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF152530)
        )
    }
}
@SuppressLint("MissingPermission")
@Composable
fun TarjetaBluetooth() {
    val context = LocalContext.current

    var mostrarListaDispositivos by remember { mutableStateOf(false) }
    var dispositivoSeleccionado by remember { mutableStateOf<Pair<String, String>?>(null) }

    var pinIngresado by remember { mutableStateOf("") }
    var errorPin by remember { mutableStateOf(false) }
    var conectando by remember { mutableStateOf(false) }
    var mensajeErrorConexion by remember { mutableStateOf<String?>(null) }
    var listaDispositivos by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    val conectado = BluetoothHelper.conectado
    val nombreDispositivoConectado = BluetoothHelper.nombreDispositivo

    fun cargarDispositivos() {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        val encontrados = mutableListOf<Pair<String, String>>()

        try {
            adapter?.bondedDevices?.forEach { device ->
                encontrados.add((device.name ?: "Dispositivo sin nombre") to device.address)
            }
        } catch (_: Exception) { }

        if (encontrados.isEmpty()) {
            encontrados.add("HC-05 (Alarma FireSafe)" to "00:21:13:04:82:1A")
            encontrados.add("Alarma_Incendio" to "98:D3:31:F5:2B:10")
        }
        listaDispositivos = encontrados
        mostrarListaDispositivos = true
    }

    val launcherPermiso = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { concedido ->
        if (concedido) cargarDispositivos()
    }

    // TARJETA VISUAL
    Surface(
        onClick = {
            if (conectado) {
                BluetoothHelper.desconectar()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                ) {
                    launcherPermiso.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    cargarDispositivos()
                }
            }
        },
        color = if (conectado) Color.White else Color(0xFFFFF5F0),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (conectado) 1.dp else 1.5.dp,
            color = if (conectado) Color(0xFF2E7D32) else colorNaranja
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.bluetooth),
                contentDescription = "Bluetooth",
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (conectado) "Bluetooth conectado" else "Conectar por Bluetooth",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (conectado) colorOscuro else colorNaranja
                )
                Text(
                    text = when {
                        conectado -> "Enlazado a $nombreDispositivoConectado (toca para desconectar)"
                        BluetoothHelper.reconectando -> "Conexión perdida, reconectando automáticamente..."
                        else -> "Toca aquí para vincular el Arduino y activar los controles"
                    },
                    fontSize = 12.sp,
                    color = if (conectado) Color(0xFF1E7E48) else colorOscuro
                )
            }
            Image(
                painter = painterResource(id = R.drawable.flecha),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    }

    // VENTANA 1: LISTA DE DISPOSITIVOS
    if (mostrarListaDispositivos) {
        AlertDialog(
            onDismissRequest = { mostrarListaDispositivos = false },
            title = {
                Text(
                    text = "Dispositivos Bluetooth",
                    fontWeight = FontWeight.Bold,
                    color = colorOscuro
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Selecciona el módulo del circuito Arduino:",
                        fontSize = 13.sp,
                        color = colorTextoGris
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    listaDispositivos.forEach { (nombre, mac) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colorBordeSuave),
                            color = Color(0xFFF8FAFC),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    dispositivoSeleccionado = nombre to mac
                                    pinIngresado = ""
                                    errorPin = false
                                    mensajeErrorConexion = null
                                    mostrarListaDispositivos = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = nombre,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = colorOscuro
                                )
                                Text(
                                    text = "MAC: $mac",
                                    fontSize = 11.sp,
                                    color = colorTextoGris
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mostrarListaDispositivos = false }) {
                    Text("Cancelar", color = colorTextoGris)
                }
            }
        )
    }

    // VENTANA 2: SOLICITAR CONTRASEÑA / PIN Y CONECTAR SOCKET REAL
    dispositivoSeleccionado?.let { (nombre, mac) ->
        AlertDialog(
            onDismissRequest = { if (!conectando) dispositivoSeleccionado = null },
            title = {
                Text(
                    text = "Vincular con $nombre",
                    fontWeight = FontWeight.Bold,
                    color = colorOscuro
                )
            },
            text = {
                Column {
                    Text(
                        text = "Ingresa la contraseña (PIN) del módulo Bluetooth:",
                        fontSize = 13.sp,
                        color = colorTextoGris
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pinIngresado,
                        onValueChange = {
                            pinIngresado = it
                            errorPin = false
                            mensajeErrorConexion = null
                        },
                        label = { Text("Contraseña (ej. 1234)") },
                        singleLine = true,
                        enabled = !conectando,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = errorPin || mensajeErrorConexion != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorPin) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Contraseña incorrecta. Prueba con 1234 o 0000.",
                            color = Color(0xFFD32F2F),
                            fontSize = 12.sp
                        )
                    }
                    mensajeErrorConexion?.let { errorMsg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = errorMsg,
                            color = Color(0xFFD32F2F),
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!conectando) {
                            if (pinIngresado == "1234" || pinIngresado == "0000") {
                                conectando = true
                                BluetoothHelper.conectar(context, mac, nombre) { exito, mensaje ->
                                    conectando = false
                                    if (exito) {
                                        dispositivoSeleccionado = null
                                    } else {
                                        mensajeErrorConexion = mensaje
                                    }
                                }
                            } else {
                                errorPin = true
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorNaranja)
                ) {
                    Text(if (conectando) "Conectando..." else "Conectar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !conectando,
                    onClick = { dispositivoSeleccionado = null }
                ) {
                    Text("Cancelar", color = colorTextoGris)
                }
            }
        )
    }
}



@Composable
fun TarjetaTemperatura() {
    val conectado = BluetoothHelper.conectado
    val temperatura = BluetoothHelper.temperaturaRecibida
    val alertaActiva = BluetoothHelper.alertaFuegoActiva

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (alertaActiva) Color(0xFF4A1414) else colorOscuro
        ),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TEMPERATURA ACTUAL",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFB0BEC5),
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (alertaActiva) "🔥" else "🌡️",
                    fontSize = 20.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = if (conectado) temperatura else "--,-",
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (conectado) Color.White else Color(0xFF78909C),
                    lineHeight = 54.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "°C",
                    fontSize = 24.sp,
                    color = Color(0xFFB0BEC5),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                color = if (alertaActiva) Color(0xFFD32F2F) else Color(0xFF233B42),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Image(
                        painter = painterResource(
                            id = if (alertaActiva) R.drawable.alerta else R.drawable.check
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (alertaActiva) "¡ALERTA DE INCENDIO!" else "Rango seguro",
                        color = if (alertaActiva) Color.White else colorVerdeTexto,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun ControlRapido() {
    val conectado = BluetoothHelper.conectado
    val estadoBuzzer = BluetoothHelper.estadoBuzzer
    val estadoCompuertas = BluetoothHelper.estadoCompuertas

    val alarmaActiva = estadoBuzzer == EstadoBuzzer.ACTIVO_MANUAL || estadoBuzzer == EstadoBuzzer.ACTIVO_ALERTA
    val compuertasAbiertas = estadoCompuertas != EstadoCompuertas.CERRADAS
    val tempNumerica = BluetoothHelper.temperaturaRecibida.replace(',', '.').toDoubleOrNull() ?: 28.4

    Text(
        text = "Control rápido",
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = colorOscuro
    )

    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Botón Alarma (Solo clicable para apagar/silenciar cuando está activa)
        Surface(
            onClick = {
                if (alarmaActiva) {
                    BluetoothHelper.estadoBuzzer = EstadoBuzzer.SILENCIADO
                    BluetoothHelper.enviarComando("X")

                    FirebaseHelper.registrarEventoSiCambio(
                        descripcion = "Alarma silenciada/apagada por operador",
                        temperatura = tempNumerica,
                        nuevoEstadoAlarma = EstadoBuzzer.SILENCIADO.etiqueta,
                        nuevoEstadoCompuerta = BluetoothHelper.estadoCompuertas.etiqueta
                    )
                }
            },
            enabled = alarmaActiva,
            color = if (alarmaActiva) colorNaranja else Color.White,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, if (alarmaActiva) colorNaranja else colorBordeSuave),
            modifier = Modifier.weight(1f)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.alerta),
                    contentDescription = "Alarma",
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Alarma",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (alarmaActiva) Color.White else colorOscuro
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (alarmaActiva) "Encendida, presione para apagar" else "En espera (automática)",
                    fontSize = 12.sp,
                    color = if (alarmaActiva) Color(0xFFFFE0D3) else colorTextoGris
                )
            }
        }

        // Botón Compuertas (Solo clicable si hay BT)
        Surface(

            onClick = {
                if (!BluetoothHelper.conectado) return@Surface

                val nuevoEstado = if (compuertasAbiertas) {
                    EstadoCompuertas.CERRADAS
                } else {
                    EstadoCompuertas.ABIERTAS_TOTAL
                }
                val comando = if (nuevoEstado == EstadoCompuertas.ABIERTAS_TOTAL) "A" else "C"

                // Mueve el servomotor por Bluetooth de inmediato
                BluetoothHelper.enviarComando(comando)
                BluetoothHelper.estadoCompuertas = nuevoEstado

                // Guarda en Firestore si hay red, o encola localmente si no hay Internet
                FirebaseHelper.registrarEventoSiCambio(
                    descripcion = "Compuertas: ${nuevoEstado.etiqueta}",
                    temperatura = tempNumerica,
                    nuevoEstadoAlarma = estadoBuzzer.etiqueta,
                    nuevoEstadoCompuerta = nuevoEstado.etiqueta
                )
            },
            enabled = conectado,
            color = if (compuertasAbiertas && conectado) colorNaranja else Color.White,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, if (compuertasAbiertas && conectado) colorNaranja else colorBordeSuave),
            modifier = Modifier
                .weight(1f)
                .alpha(if (conectado) 1f else 0.45f)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.ventilacion),
                    contentDescription = "Compuertas",
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "compuertas",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (compuertasAbiertas && conectado) Color.White else colorOscuro
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        !conectado -> "Requiere conexión BT"
                        compuertasAbiertas -> "Abiertas, presione para cerrar"
                        else -> "Cerradas"
                    },
                    fontSize = 12.sp,
                    color = if (compuertasAbiertas && conectado) Color(0xFFFFE0D3) else colorTextoGris
                )
            }
        }
    }
}
@Composable
fun EstadoSistema() {
    val estadoBuzzer = BluetoothHelper.estadoBuzzer
    val estadoCompuertas = BluetoothHelper.estadoCompuertas

    Text(
        text = "Estado del sistema",
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = colorOscuro
    )

    Spacer(modifier = Modifier.height(12.dp))

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colorBordeSuave),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.escudo),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (estadoBuzzer == EstadoBuzzer.ACTIVO_ALERTA) "¡Alerta activa!" else "Todo bajo control",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorOscuro
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = colorBordeSuave)
            Spacer(modifier = Modifier.height(14.dp))

            // Fila 1: Estado específico del Buzzer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Buzzer (Alarma)", fontSize = 13.sp, color = colorTextoGris)
                Surface(
                    color = estadoBuzzer.colorFondo,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = estadoBuzzer.etiqueta,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = estadoBuzzer.colorTexto,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Fila 2: Estado específico de las Compuertas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Compuertas (SG90)", fontSize = 13.sp, color = colorTextoGris)
                Surface(
                    color = estadoCompuertas.colorFondo,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = estadoCompuertas.etiqueta,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = estadoCompuertas.colorTexto,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Aviso por alta temperatura a partir de 45 °C.",
                fontSize = 11.sp,
                color = colorTextoGris
            )
        }
    }
}
//CERRAR SESIÓN
@Composable
fun CerrarSesion(onClick: () -> Unit){
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFFD32F2F)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = Color(0xFFD32F2F)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Text(
            text = "Cerrar sesión",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
//función para ingresar una contraseña segura desde el login
fun validarPasswordSegura(password: String): String? {
    if (password.length < 8) return "La contraseña debe tener al menos 8 caracteres."
    if (!password.any { it.isUpperCase() }) return "Debe incluir al menos una letra mayúscula."
    if (!password.any { it.isLowerCase() }) return "Debe incluir al menos una letra minúscula."
    if (!password.any { it.isDigit() }) return "Debe incluir al menos un número."
    if (!password.any { !it.isLetterOrDigit() }) return "Debe incluir al menos un símbolo (ej. #, !, @)."
    return null
}
// banner de sincronización offline
@Composable
fun BannerSincronizacionOffline() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        FirebaseHelper.inicializar(context)
    }

    val pendientes = FirebaseHelper.eventosPendientesSync
    val ordenPendiente = FirebaseHelper.ordenPendienteTexto
    val confirmacion = FirebaseHelper.mensajeSyncConfirmacion
    val sinRed = FirebaseHelper.sinInternet

    // Banner de cuando hay datos u órdenes retenidas sin Internet
    if (sinRed || pendientes > 0 || ordenPendiente.isNotEmpty()) {
        Surface(
            color = Color(0xFFFFF8E1),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFFFB300)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (sinRed) "Modo Offline (Sin conexión a Internet)" else "Datos locales listos para sincronizar",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFE65100)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append("• $pendientes evento(s) almacenado(s) localmente en el dispositivo.")
                        if (ordenPendiente.isNotEmpty()) {
                            append("\n• Orden diferida en cola: $ordenPendiente (se evaluará al volver la red).")
                        }
                    },
                    fontSize = 12.sp,
                    color = Color(0xFF4E342E)
                )
                if (!sinRed && (pendientes > 0 || ordenPendiente.isNotEmpty())) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = { FirebaseHelper.sincronizarPendientesAlVolverRed() },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Sincronizar ahora", color = Color(0xFFE8632B), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Banner verde de confirmación cuando se completa la sincronización
    if (confirmacion.isNotEmpty()) {
        Surface(
            color = Color(0xFFE8F5E9),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFF43A047)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "✅ $confirmacion",
                    fontSize = 12.sp,
                    color = Color(0xFF1B5E20),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { FirebaseHelper.mensajeSyncConfirmacion = "" }) {
                    Text("OK", color = Color(0xFF1B5E20), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun BannerContingenciaBluetooth() {
    if (BluetoothHelper.reconectando) {
        Surface(
            color = Color(0xFFFFEBEE),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.5.dp, Color(0xFFD32F2F)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Modo Contingencia Activo — Enlace Bluetooth perdido",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB71C1C)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "• Reconectando automáticamente cada 4s...\n" +
                            "• Arduino operando en modo autónomo y respaldo de la información en la memoria interna del arduino.\n" +
                            "• En sitio, use el pulsador físico para silenciar la alarma.",
                    fontSize = 12.sp,
                    color = Color(0xFF4E342E)
                )
            }
        }
    }
}