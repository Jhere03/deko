package dev.deko.panel

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

// Identidad visual de Deko (ver Figma).
private val DekoBg = Color(0xFF0A0B0E)
private val DekoText = Color(0xFFF4F3EF)
private val DekoLime = Color(0xFFD2F55A)
private val DekoMuted = Color(0xFF6B6D73)

class MainActivity : ComponentActivity() {
    private val client = DekoClient()
    private val scope = MainScope()
    private var connection: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ocultarBarrasDelSistema()

        // Pantalla siempre encendida SOLO mientras hay conexión con la PC.
        // Desconectado, el celular puede apagar la pantalla como siempre.
        scope.launch {
            client.state.collect { state ->
                if (state == ConnectionState.Connected) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        setContent {
            val state by client.state.collectAsState()
            PantallaConexion(state)
        }
    }

    // La conexión vive mientras la app está a la vista.
    override fun onStart() {
        super.onStart()
        connection = scope.launch { client.run() }
    }

    override fun onStop() {
        connection?.cancel()
        connection = null
        super.onStop()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // Pantalla completa: oculta la barra de estado y la de navegación.
    // Si el usuario desliza desde un borde, aparecen un momento y se vuelven a ocultar.
    private fun ocultarBarrasDelSistema() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

@Composable
private fun PantallaConexion(state: ConnectionState) {
    // Desconectado: todo atenuado.
    val dim by animateFloatAsState(
        targetValue = if (state == ConnectionState.Disconnected) 0.4f else 1f,
        animationSpec = tween(400),
        label = "dim",
    )
    val accent by animateColorAsState(
        targetValue = when (state) {
            ConnectionState.Connected -> DekoLime
            ConnectionState.Connecting -> DekoText
            ConnectionState.Disconnected -> DekoMuted
        },
        animationSpec = tween(400),
        label = "accent",
    )
    // El punto de estado late mientras se está conectando.
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DekoBg),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.alpha(dim),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(18.dp)
                        .background(DekoLime, CircleShape)
                )
                Text(
                    text = "deko",
                    color = DekoText,
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-2).sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .alpha(if (state == ConnectionState.Connecting) pulse else 1f)
                        .background(accent, CircleShape)
                )
                Text(
                    text = when (state) {
                        ConnectionState.Connected -> "Conectado"
                        ConnectionState.Connecting -> "Conectando…"
                        ConnectionState.Disconnected -> "Esperando a la PC"
                    },
                    color = accent,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

// Vistas previas para Android Studio (modo Split/Design), al tamaño del A13 en horizontal.
@Preview(name = "Esperando a la PC", widthDp = 916, heightDp = 412)
@Composable
private fun PreviewDesconectado() = PantallaConexion(ConnectionState.Disconnected)

@Preview(name = "Conectando…", widthDp = 916, heightDp = 412)
@Composable
private fun PreviewConectando() = PantallaConexion(ConnectionState.Connecting)

@Preview(name = "Conectado", widthDp = 916, heightDp = 412)
@Composable
private fun PreviewConectado() = PantallaConexion(ConnectionState.Connected)
