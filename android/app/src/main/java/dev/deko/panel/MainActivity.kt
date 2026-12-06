package dev.deko.panel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

// Identidad visual de Deko (ver Figma).
private val DekoBg = Color(0xFF0A0B0E)
private val DekoText = Color(0xFFF4F3EF)
private val DekoLime = Color(0xFFD2F55A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ocultarBarrasDelSistema()
        setContent { HolaMundo() }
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
private fun HolaMundo() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DekoBg),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Hola desde MOBILE",
                color = DekoLime,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
