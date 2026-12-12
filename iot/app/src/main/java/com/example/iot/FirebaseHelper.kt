package com.example.iot

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EventoNube(
    val id: String = "",
    val usuario: String = "",
    val descripcion: String = "",
    val temperatura: Double = 0.0,
    val estadoAlarma: String = "",
    val estadoCompuerta: String = "",
    val fechaHora: String = ""
)

object FirebaseHelper {
    private val db = FirebaseFirestore.getInstance()
    private val coleccion = db.collection("telemetria_arduino")
    private val coleccionUsuarios = db.collection("usuarios_roles")

    private var ultimoEstadoAlarma = "Apagada"
    private var ultimoEstadoCompuerta = "Cerradas"

    private var appContext: Context? = null
    private var callbackRegistrado = false

    // Estados observables en Jetpack Compose para mostrar en pantalla
    var sinInternet by mutableStateOf(false)
    var eventosPendientesSync by mutableIntStateOf(0)
    var ordenPendienteTexto by mutableStateOf("")
    var mensajeSyncConfirmacion by mutableStateOf("")

    data class UsuarioRol(
        val correo: String = "",
        val rol: String = ""
    )

    // Inicializa el monitoreo de red y carga lo que haya quedado guardado localmente
    fun inicializar(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
        actualizarContadoresLocales()
        sinInternet = !hayInternet()

        if (!callbackRegistrado) {
            callbackRegistrado = true
            val cm = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            cm?.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    sinInternet = false
                    sincronizarPendientesAlVolverRed()
                }

                override fun onLost(network: Network) {
                    sinInternet = !hayInternet()
                }
            })
        }
    }

    fun hayInternet(): Boolean {
        val ctx = appContext ?: return true
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun getPrefs() =
        appContext?.getSharedPreferences("FireSafe_OfflineQueue", Context.MODE_PRIVATE)

    private fun actualizarContadoresLocales() {
        val prefs = getPrefs() ?: return
        val arrayEventos = JSONArray(prefs.getString("cola_eventos", "[]"))
        eventosPendientesSync = arrayEventos.length()
        val ordenGuardada = prefs.getString("orden_pendiente", "") ?: ""
        ordenPendienteTexto = when (ordenGuardada) {
            "A" -> "Abrir compuertas (90°)"
            "C" -> "Cerrar compuertas (0°)"
            else -> ""
        }
    }

    // Guarda o encola una orden de compuerta cuando el operador la solicita sin Internet
    fun encolarOrdenCompuertaOffline(comando: String) {
        val prefs = getPrefs() ?: return
        prefs.edit().putString("orden_pendiente", comando).apply()
        actualizarContadoresLocales()

        // También deja constancia en la cola de eventos
        val desc = if (comando == "A") {
            "Orden diferida sin red: Abrir compuertas (90°)"
        } else {
            "Orden diferida sin red: Cerrar compuertas (0°)"
        }
        val tempActual = BluetoothHelper.temperaturaRecibida.replace(',', '.').toDoubleOrNull() ?: 28.4
        guardarEventoEnColaLocal(
            descripcion = desc,
            temperatura = tempActual,
            estadoAlarma = BluetoothHelper.estadoBuzzer.etiqueta,
            estadoCompuerta = BluetoothHelper.estadoCompuertas.etiqueta
        )
    }

    fun registrarEventoSiCambio(
        descripcion: String,
        temperatura: Double,
        nuevoEstadoAlarma: String,
        nuevoEstadoCompuerta: String
    ) {
        val cambioAlarma = nuevoEstadoAlarma != ultimoEstadoAlarma
        val cambioCompuerta = nuevoEstadoCompuerta != ultimoEstadoCompuerta

        if (cambioAlarma || cambioCompuerta) {
            ultimoEstadoAlarma = nuevoEstadoAlarma
            ultimoEstadoCompuerta = nuevoEstadoCompuerta

            if (hayInternet()) {
                subirEventoDirectoAFirestore(
                    usuario = FirebaseAuth.getInstance().currentUser?.email ?: "Sistema / Arduino",
                    descripcion = descripcion,
                    temperatura = temperatura,
                    estadoAlarma = nuevoEstadoAlarma,
                    estadoCompuerta = nuevoEstadoCompuerta,
                    fechaHora = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date()),
                    timestamp = System.currentTimeMillis()
                )
            } else {
                guardarEventoEnColaLocal(
                    descripcion = "$descripcion [Guardado Offline]",
                    temperatura = temperatura,
                    estadoAlarma = nuevoEstadoAlarma,
                    estadoCompuerta = nuevoEstadoCompuerta
                )
            }
        }
    }

    private fun guardarEventoEnColaLocal(
        descripcion: String,
        temperatura: Double,
        estadoAlarma: String,
        estadoCompuerta: String
    ) {
        val prefs = getPrefs() ?: return
        val array = JSONArray(prefs.getString("cola_eventos", "[]"))
        val fechaActual = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val usuarioActual = FirebaseAuth.getInstance().currentUser?.email ?: "Sistema / Arduino"

        val obj = JSONObject().apply {
            put("usuario", usuarioActual)
            put("descripcion", descripcion)
            put("temperatura", temperatura)
            put("estado_alarma", estadoAlarma)
            put("estado_compuerta", estadoCompuerta)
            put("fecha_hora", fechaActual)
            put("timestamp", System.currentTimeMillis())
        }
        array.put(obj)
        prefs.edit().putString("cola_eventos", array.toString()).apply()
        actualizarContadoresLocales()
    }

    private fun subirEventoDirectoAFirestore(
        usuario: String,
        descripcion: String,
        temperatura: Double,
        estadoAlarma: String,
        estadoCompuerta: String,
        fechaHora: String,
        timestamp: Long
    ) {
        val evento = hashMapOf(
            "usuario" to usuario,
            "descripcion" to descripcion,
            "temperatura" to temperatura,
            "estado_alarma" to estadoAlarma,
            "estado_compuerta" to estadoCompuerta,
            "fecha_hora" to fechaHora,
            "timestamp" to timestamp
        )
        coleccion.add(evento)
    }

    // Ejecuta la sincronización al recuperar Internet (o al tocar "Sincronizar ahora")
    fun sincronizarPendientesAlVolverRed() {
        val prefs = getPrefs() ?: return
        val array = JSONArray(prefs.getString("cola_eventos", "[]"))
        val ordenPendiente = prefs.getString("orden_pendiente", "") ?: ""

        if (array.length() == 0 && ordenPendiente.isEmpty()) return

        // 1. Volcar todos los eventos pendientes a Cloud Firestore
        val cantidadSubida = array.length()
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            subirEventoDirectoAFirestore(
                usuario = item.optString("usuario", "Sistema / Arduino"),
                descripcion = item.optString("descripcion", "Evento sincronizado"),
                temperatura = item.optDouble("temperatura", 0.0),
                estadoAlarma = item.optString("estado_alarma", ""),
                estadoCompuerta = item.optString("estado_compuerta", ""),
                fechaHora = item.optString("fecha_hora", ""),
                timestamp = item.optLong("timestamp", System.currentTimeMillis())
            )
        }

        // 2. Evaluar orden diferida de compuertas según la temperatura actual de la sucursal
        var detalleOrden = ""
        if (ordenPendiente.isNotEmpty()) {
            val tempActual = BluetoothHelper.temperaturaRecibida.replace(',', '.').toDoubleOrNull() ?: 28.4
            if (ordenPendiente == "C") {
                if (tempActual < 36.0) {
                    BluetoothHelper.enviarComando("C")
                    BluetoothHelper.estadoCompuertas = EstadoCompuertas.CERRADAS
                    detalleOrden = " · Compuertas cerradas automáticamente ($tempActual °C seguros)."
                } else {
                    detalleOrden = " · Cierre cancelado por seguridad: temperatura alta ($tempActual °C)."
                }
            } else if (ordenPendiente == "A") {
                if (tempActual >= 36.0) {
                    BluetoothHelper.enviarComando("A")
                    BluetoothHelper.estadoCompuertas = EstadoCompuertas.ABIERTAS_TOTAL
                    detalleOrden = " · Compuertas abiertas automáticamente por alta temp ($tempActual °C)."
                } else {
                    detalleOrden = " · Apertura omitida: temperatura ya volvió a rango seguro ($tempActual °C)."
                }
            }
        }

        // 3. Limpiar cola local y mostrar confirmación en pantalla
        prefs.edit()
            .putString("cola_eventos", "[]")
            .putString("orden_pendiente", "")
            .apply()

        actualizarContadoresLocales()
        mensajeSyncConfirmacion =
            "Sincronización completada ($cantidadSubida registro(s) subidos)$detalleOrden"
    }

    fun obtenerHistorial(onResultado: (List<EventoNube>) -> Unit) {
        coleccion
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(20)
            .get()
            .addOnSuccessListener { snapshot ->
                val lista = snapshot.documents.map { doc ->
                    EventoNube(
                        id = doc.id,
                        usuario = doc.getString("usuario") ?: "Desconocido",
                        descripcion = doc.getString("descripcion") ?: "Evento registrado",
                        temperatura = doc.getDouble("temperatura") ?: 0.0,
                        estadoAlarma = doc.getString("estado_alarma") ?: "",
                        estadoCompuerta = doc.getString("estado_compuerta") ?: "",
                        fechaHora = doc.getString("fecha_hora") ?: ""
                    )
                }
                onResultado(lista)
            }
    }

    fun limpiarHistorial(onCompletado: () -> Unit) {
        coleccion.get().addOnSuccessListener { snapshot ->
            val batch = db.batch()
            for (doc in snapshot.documents) {
                batch.delete(doc.reference)
            }
            batch.commit().addOnSuccessListener {
                onCompletado()
            }
        }
    }

    fun obtenerRolUsuario(correo: String, onResultado: (String) -> Unit) {
        coleccionUsuarios.document(correo.trim().lowercase())
            .get()
            .addOnSuccessListener { doc ->
                val rol = doc.getString("rol") ?: when (correo.trim().lowercase()) {
                    "admin@firesafe.com" -> "ADMINISTRADOR"
                    "system@firesafe.com" -> "SISTEMA"
                    else -> "USUARIO"
                }
                onResultado(rol)
            }
            .addOnFailureListener {
                onResultado("USUARIO")
            }
    }

    fun guardarRolUsuario(correo: String, rol: String, onCompletado: () -> Unit) {
        val datos = hashMapOf(
            "correo" to correo.trim().lowercase(),
            "rol" to rol
        )
        coleccionUsuarios.document(correo.trim().lowercase())
            .set(datos)
            .addOnSuccessListener { onCompletado() }
    }

    fun obtenerUsuariosRoles(onResultado: (List<UsuarioRol>) -> Unit) {
        coleccionUsuarios.get()
            .addOnSuccessListener { snapshot ->
                val lista = snapshot.documents.map { doc ->
                    UsuarioRol(
                        correo = doc.getString("correo") ?: doc.id,
                        rol = doc.getString("rol") ?: "USUARIO"
                    )
                }
                onResultado(lista)
            }
    }
}