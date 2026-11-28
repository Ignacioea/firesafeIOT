package com.example.iot

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EventoNube(
    val id: String = "",
    val usuario:String = "",
    val descripcion: String = "",
    val temperatura: Double = 0.0,
    val estadoAlarma: String = "",
    val estadoCompuerta: String = "",
    val fechaHora: String = ""
)

object FirebaseHelper {
    private val db = FirebaseFirestore.getInstance()
    private val coleccion = db.collection("telemetria_arduino")

    // Variables para evitar guardar eventos repetidos
    private var ultimoEstadoAlarma = "Apagada"
    private var ultimoEstadoCompuerta = "Cerradas"

    fun registrarEventoSiCambio(
        descripcion: String,
        temperatura: Double,
        nuevoEstadoAlarma: String,
        nuevoEstadoCompuerta: String
    ) {
        val cambioAlarma = nuevoEstadoAlarma != ultimoEstadoAlarma
        val cambioCompuerta = nuevoEstadoCompuerta != ultimoEstadoCompuerta

        if (cambioAlarma || cambioCompuerta) {
            val fechaActual = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(
                Date()
            )
            val usuarioActual = FirebaseAuth.getInstance().currentUser?.email ?: "Sistema/Arduino"

            val evento = hashMapOf(
                "usuario" to usuarioActual,
                "descripcion" to descripcion,
                "temperatura" to temperatura,
                "estado_alarma" to nuevoEstadoAlarma,
                "estado_compuerta" to nuevoEstadoCompuerta,
                "fecha_hora" to fechaActual,
                "timestamp" to System.currentTimeMillis()
            )

            coleccion.add(evento)
            ultimoEstadoAlarma = nuevoEstadoAlarma
            ultimoEstadoCompuerta = nuevoEstadoCompuerta
        }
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

    fun guardarRolUsuario(correo: String, rol: String, onCompletado: () -> Unit) {
        val datos = hashMapOf(
            "correo" to correo.trim().lowercase(),
            "rol" to rol
        )
        db.collection("usuarios_roles")
            .document(correo.trim().lowercase())
            .set(datos)
            .addOnSuccessListener { onCompletado() }
    }

    fun obtenerRolUsuario(correo: String, onResultado: (String) -> Unit) {
        val correoLimpio = correo.trim().lowercase()
        db.collection("usuarios_roles")
            .document(correoLimpio)
            .get()
            .addOnSuccessListener { doc ->
                val rolGuardado = doc.getString("rol")
                if (rolGuardado != null) {
                    onResultado(rolGuardado)
                } else {
                    // Respaldo para tus 3 cuentas base si aún no están en la colección
                    val rolPorDefecto = when (correoLimpio) {
                        "admin@firesafe.com" -> "ADMINISTRADOR"
                        "system@firesafe.com" -> "SISTEMA"
                        else -> "USUARIO"
                    }
                    onResultado(rolPorDefecto)
                }
            }
            .addOnFailureListener {
                onResultado("USUARIO")
            }
    }

    data class UsuarioRol(
        val correo: String = "",
        val rol: String = "USUARIO"
    )

    fun obtenerUsuariosRoles(onResultado: (List<UsuarioRol>) -> Unit) {
        val cuentasBase = listOf(
            UsuarioRol("user@firesafe.com", "USUARIO"),
            UsuarioRol("admin@firesafe.com", "ADMINISTRADOR"),
            UsuarioRol("system@firesafe.com", "SISTEMA")
        )

        db.collection("usuarios_roles")
            .get()
            .addOnSuccessListener { snapshot ->
                val existentes = snapshot.documents.map { doc ->
                    UsuarioRol(
                        correo = doc.getString("correo") ?: doc.id,
                        rol = doc.getString("rol") ?: "USUARIO"
                    )
                }

                // Verifica cuáles de las 3 cuentas base aún no están en Firestore y las registra
                val faltantes = cuentasBase.filter { base ->
                    existentes.none { it.correo == base.correo }
                }

                if (faltantes.isNotEmpty()) {
                    faltantes.forEach { cuenta ->
                        val datos = hashMapOf(
                            "correo" to cuenta.correo,
                            "rol" to cuenta.rol
                        )
                        db.collection("usuarios_roles")
                            .document(cuenta.correo)
                            .set(datos)
                    }
                    onResultado(faltantes + existentes)
                } else {
                    onResultado(existentes)
                }
            }
    }
}