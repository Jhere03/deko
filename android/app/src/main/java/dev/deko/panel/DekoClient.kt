package dev.deko.panel

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Estados de la conexión con la PC (ver "Estados de conexión" en el plan). */
enum class ConnectionState { Disconnected, Connecting, Connected }

/**
 * Cliente WebSocket que habla con el programa de la PC.
 *
 * Por USB, `adb reverse tcp:8765 tcp:8765` hace que `localhost:8765` del celular
 * llegue al puerto 8765 de la PC a través del cable.
 *
 * [run] se queda conectando, atendiendo la sesión y reconectando hasta que
 * se cancela la corrutina que lo ejecuta.
 */
class DekoClient(
    private val url: String = "ws://localhost:8765",
    private val appVersion: String = BuildConfig.VERSION_NAME,
) {
    private val _state = MutableStateFlow(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // el latido propio detecta los cortes
        .build()

    /** Bucle principal: conecta, atiende la sesión y, si se cae, espera y reintenta. */
    suspend fun run() {
        var attempt = 0
        try {
            while (true) {
                _state.value = ConnectionState.Connecting
                val hadSession = runSession()
                _state.value = ConnectionState.Disconnected
                // Si hubo sesión, el siguiente intento vuelve a empezar desde 1 s.
                if (hadSession) attempt = 0
                val wait = RETRY_DELAYS_MS[attempt.coerceAtMost(RETRY_DELAYS_MS.lastIndex)]
                attempt++
                Log.i(TAG, "Reintento en ${wait / 1000} s")
                delay(wait)
            }
        } finally {
            _state.value = ConnectionState.Disconnected
        }
    }

    /**
     * Abre un WebSocket y lo atiende hasta que se cierra.
     * Devuelve `true` si la PC llegó a aceptar la sesión.
     */
    private suspend fun runSession(): Boolean {
        // OkHttp avisa desde sus propios hilos; pasamos todo por un canal
        // para procesarlo en orden dentro de esta corrutina.
        val events = Channel<Event>(Channel.UNLIMITED)
        Log.i(TAG, "Conectando a $url…")
        val ws = http.newWebSocket(
            Request.Builder().url(url).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    events.trySend(Event.Open)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    events.trySend(Event.Text(text))
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                    events.trySend(Event.Closed("la PC cerró ($code $reason)"))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    events.trySend(Event.Closed("fallo: ${t.message ?: t.javaClass.simpleName}"))
                }
            },
        )

        var accepted = false
        var waitingPong = false
        var missedPongs = 0
        val handshakeDeadline = now() + HANDSHAKE_TIMEOUT_MS
        var nextBeat = Long.MAX_VALUE

        try {
            while (true) {
                val deadline = if (accepted) nextBeat else handshakeDeadline
                val event = withTimeoutOrNull((deadline - now()).coerceAtLeast(1)) {
                    events.receive()
                }

                if (event == null) {
                    if (!accepted) {
                        Log.w(TAG, "La PC no respondió al hello a tiempo")
                        return false
                    }
                    // Toca latido. ¿Quedó sin respuesta el ping anterior?
                    if (waitingPong) missedPongs++
                    if (missedPongs >= MAX_MISSED_PONGS) {
                        Log.w(TAG, "Faltaron $missedPongs pong seguidos: conexión perdida")
                        return true
                    }
                    ws.send(envelope("ping"))
                    waitingPong = true
                    nextBeat = now() + HEARTBEAT_MS
                    continue
                }

                when (event) {
                    Event.Open -> {
                        Log.i(TAG, "WebSocket abierto; envío hello")
                        val payload = JSONObject()
                            .put("token", DEV_TOKEN)
                            .put("appVersion", appVersion)
                        ws.send(envelope("hello", payload))
                    }

                    is Event.Closed -> {
                        Log.i(TAG, "Conexión cerrada: ${event.reason}")
                        return accepted
                    }

                    is Event.Text -> {
                        val msg = parse(event.text) ?: continue
                        when (msg.getString("type")) {
                            "welcome" -> {
                                val payload = msg.optJSONObject("payload") ?: JSONObject()
                                if (payload.optBoolean("accepted")) {
                                    Log.i(TAG, "Sesión aceptada por la PC")
                                    accepted = true
                                    _state.value = ConnectionState.Connected
                                    nextBeat = now() + HEARTBEAT_MS
                                } else {
                                    Log.w(TAG, "La PC rechazó la sesión: ${payload.optString("reason")}")
                                    return false
                                }
                            }

                            "pong" -> {
                                waitingPong = false
                                missedPongs = 0
                            }

                            // Si algún día la PC nos manda ping, respondemos con el mismo id.
                            "ping" -> ws.send(envelope("pong", id = msg.getString("id")))

                            else -> Log.d(TAG, "Mensaje aún no soportado: ${msg.getString("type")}")
                        }
                    }
                }
            }
        } finally {
            ws.cancel()
            events.close()
        }
    }

    private sealed interface Event {
        data object Open : Event
        data class Text(val text: String) : Event
        data class Closed(val reason: String) : Event
    }

    companion object {
        private const val TAG = "Deko"

        // Token de PRUEBA de la fase 2; debe coincidir con DEV_TOKEN en pc/deko/protocol.py.
        // En la fase 4 se reemplaza por el token del QR (guardado con DataStore).
        private const val DEV_TOKEN = "deko-dev-fase2"

        private const val HEARTBEAT_MS = 5_000L
        private const val MAX_MISSED_PONGS = 3 // 3 × 5 s = 15 s
        private const val HANDSHAKE_TIMEOUT_MS = 10_000L
        private val RETRY_DELAYS_MS = longArrayOf(1_000, 2_000, 4_000, 8_000, 10_000)

        private fun now() = SystemClock.elapsedRealtime()

        /** Arma el sobre común `{ "type", "id", "payload" }`. */
        private fun envelope(
            type: String,
            payload: JSONObject = JSONObject(),
            id: String = newId(),
        ): String = JSONObject()
            .put("type", type)
            .put("id", id)
            .put("payload", payload)
            .toString()

        private fun newId(): String = "%08x".format(Random.nextInt())

        private fun parse(text: String): JSONObject? = try {
            JSONObject(text).also {
                it.getString("type")
                it.getString("id")
            }
        } catch (e: JSONException) {
            Log.w(TAG, "Mensaje inválido de la PC: ${e.message}")
            null
        }
    }
}
