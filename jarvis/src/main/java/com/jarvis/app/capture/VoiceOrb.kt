package com.jarvis.app.capture

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.Warning
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Que esta haciendo JARVIS: cambia como se mueve el orbe. */
enum class OrbMode { IDLE, LISTENING, THINKING, SPEAKING, ERROR }

/**
 * Lo que mueve el orbe. Se escribe desde el microfono y la voz (otros hilos)
 * y se lee en cada cuadro de la animacion.
 */
class VoiceLevels {
    /** Volumen del microfono, de 0 (silencio) a 1 (voz fuerte). */
    @Volatile
    var mic = 0f

    /** Cuando empezo la ultima palabra que dijo JARVIS (System.nanoTime), o 0. */
    @Volatile
    var lastWordAt = 0L
}

/** Un cuadro fijo (para las capturas de pantalla de las pruebas). */
data class OrbFrame(val time: Float, val level: Float)

/** Las cuentas del orbe, aparte para poder probarlas. */
object OrbMath {

    /** Android da el volumen del microfono en dB: ~ -2 en silencio, ~10 gritando. */
    fun micLevel(rmsDb: Float): Float = ((rmsDb + 2f) / 12f).coerceIn(0f, 1f)

    /** El "golpe" de cada palabra: 1 al empezarla y se apaga en un cuarto de segundo. */
    fun wordPulse(msSinceWord: Float): Float = if (msSinceWord < 0f) 0f else exp(-msSinceWord / 220f)

    /** Hacia donde va la energia del orbe (0..1) en cada momento. */
    fun target(mode: OrbMode, mic: Float, msSinceWord: Float, time: Float): Float = when (mode) {
        OrbMode.LISTENING -> 0.12f + 0.88f * mic.coerceIn(0f, 1f)
        OrbMode.SPEAKING -> 0.28f + 0.6f * wordPulse(msSinceWord) + 0.06f * sin(time * 7f)
        OrbMode.THINKING -> 0.2f + 0.08f * sin(time * 3f)
        OrbMode.IDLE -> 0.1f + 0.04f * sin(time * 1.5f)
        OrbMode.ERROR -> 0.05f
    }.coerceIn(0f, 1f)

    /** Sube rapido y baja despacio, para que se vea fluido y no tiemble. */
    fun smooth(current: Float, target: Float, dtSeconds: Float): Float {
        val speed = if (target > current) 18f else 5f
        val k = 1f - exp(-speed * dtSeconds.coerceIn(0f, 0.1f))
        return current + (target - current) * k
    }

    /** Cuanto se sale la onda numero [seed] en el angulo [angle] (radianes): -1..1 por [level]. */
    fun wave(angle: Float, time: Float, level: Float, seed: Int): Float =
        level * (
            0.55f * sin(3 * angle + time * (1.3f + seed * 0.4f) + seed) +
                0.3f * sin(5 * angle - time * (2.1f + seed * 0.3f) + seed * 2f) +
                0.15f * sin(8 * angle + time * 3.7f + seed * 1.7f)
            )

    /**
     * Altura de las ondas a lo ancho en la posicion [u] (0 = borde izquierdo,
     * 1 = derecho): maxima junto al orbe ([edge] = su radio, de 0 a 0.5) y
     * cero en los bordes de la pantalla.
     */
    fun sideFade(u: Float, edge: Float): Float {
        val d = kotlin.math.abs(u - 0.5f)
        if (d <= edge) return 1f
        val x = ((0.5f - d) / (0.5f - edge).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        return x * x * (3 - 2 * x)
    }

    /** Vueltas por segundo (en grados) de los anillos: pensando giran mas rapido. */
    fun spin(mode: OrbMode): Float = when (mode) {
        OrbMode.THINKING -> 140f
        OrbMode.ERROR -> 0f
        else -> 22f
    }
}

/**
 * El orbe de JARVIS: un nucleo de luz con anillos que giran, una corona de
 * marcas que late y ondas que se mueven con tu voz (al escuchar) o con la
 * de JARVIS (al hablar). Diseno propio, solo con formas dibujadas.
 *
 * @param frozen un cuadro fijo, sin animacion (para las pruebas).
 */
@Composable
fun VoiceOrb(mode: OrbMode, levels: VoiceLevels, modifier: Modifier = Modifier, frozen: OrbFrame? = null) {
    var time by remember { mutableFloatStateOf(frozen?.time ?: 0f) }
    var level by remember { mutableFloatStateOf(frozen?.level ?: 0.1f) }
    val currentMode by rememberUpdatedState(mode)

    if (frozen == null) {
        LaunchedEffect(levels) {
            var last = withInfiniteAnimationFrameNanos { it }
            while (true) {
                withInfiniteAnimationFrameNanos { now ->
                    val dt = (now - last) / 1_000_000_000f
                    last = now
                    time += dt
                    val wordAt = levels.lastWordAt
                    val ms = if (wordAt == 0L) Float.MAX_VALUE else (System.nanoTime() - wordAt) / 1_000_000f
                    level = OrbMath.smooth(level, OrbMath.target(currentMode, levels.mic, ms, time), dt)
                }
            }
        }
    }

    // Cada cuadro reusa los mismos trazos (no crea basura que frene la animacion).
    val paths = remember { List(6) { Path() } }
    Canvas(modifier) { drawOrb(time, level, mode, paths) }
}

private val DeepBlue = Color(0xFF1E6BFF)
private val Ice = Color(0xFFBFF8FF)

private fun DrawScope.drawOrb(t: Float, level: Float, mode: OrbMode, paths: List<Path>) {
    val accent = if (mode == OrbMode.ERROR) Warning else Cyan
    val c = center
    val r = min(size.width, size.height) / 2f * 0.6f
    val px = density

    // 1. Resplandor de fondo.
    drawCircle(
        brush = Brush.radialGradient(
            listOf(accent.copy(alpha = 0.10f + 0.22f * level), Color.Transparent),
            center = c,
            radius = r * 2f
        ),
        radius = r * 2f,
        center = c
    )

    // 2. Ondas horizontales que "salen" del orbe hacia los lados.
    horizontalWaves(t, level, accent, paths)

    // 3. Disco oscuro: las ondas pasan por detras.
    drawCircle(Color.Black.copy(alpha = 0.88f), radius = r * 1.02f, center = c)

    // 4. Corona de marcas que late con el volumen.
    val ticks = 72
    rotate(t * 6f, c) {
        for (i in 0 until ticks) {
            val a = (i * 2 * PI / ticks).toFloat()
            val beat = 0.5f + 0.5f * sin(i * 0.7f + t * 6f)
            val len = 3f * px + 16f * px * level * beat
            val start = r * 1.3f
            val alpha = 0.25f + 0.6f * level * beat
            drawLine(
                accent.copy(alpha = alpha.coerceIn(0f, 1f)),
                Offset(c.x + cos(a) * start, c.y + sin(a) * start),
                Offset(c.x + cos(a) * (start + len), c.y + sin(a) * (start + len)),
                strokeWidth = 1.5f * px,
                cap = StrokeCap.Round
            )
        }
    }

    // 5. Anillos segmentados que giran en sentidos opuestos.
    val spin = OrbMath.spin(mode)
    val outer = r * 1.18f
    rotate(t * spin, c) {
        for (k in 0 until 3) {
            drawArc(
                accent.copy(alpha = 0.85f),
                startAngle = k * 120f,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = Offset(c.x - outer, c.y - outer),
                size = Size(outer * 2, outer * 2),
                style = Stroke(width = 3f * px, cap = StrokeCap.Round)
            )
        }
    }
    val middle = r * 1.08f
    rotate(-t * spin * 0.6f, c) {
        for (k in 0 until 12) {
            drawArc(
                DeepBlue.copy(alpha = 0.9f),
                startAngle = k * 30f,
                sweepAngle = 14f,
                useCenter = false,
                topLeft = Offset(c.x - middle, c.y - middle),
                size = Size(middle * 2, middle * 2),
                style = Stroke(width = 1.5f * px)
            )
        }
    }

    // 6. Pensando: un barrido que da vueltas.
    if (mode == OrbMode.THINKING) {
        val scan = r * 0.98f
        rotate(t * 260f, c) {
            drawArc(
                brush = Brush.sweepGradient(0f to Color.Transparent, 0.25f to accent.copy(alpha = 0.95f), 0.26f to Color.Transparent, center = c),
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(c.x - scan, c.y - scan),
                size = Size(scan * 2, scan * 2),
                style = Stroke(width = 2.5f * px, cap = StrokeCap.Round)
            )
        }
    }

    // 7. Ondas cerradas alrededor del nucleo (las que se mueven con la voz).
    val colors = listOf(accent, DeepBlue, Ice)
    val alphas = listOf(0.9f, 0.6f, 0.45f)
    for (seed in 0 until 3) {
        val path = paths[seed]
        path.reset()
        val steps = 120
        for (i in 0..steps) {
            val a = (i * 2 * PI / steps).toFloat()
            val radius = r * 0.82f + r * 0.2f * OrbMath.wave(a, t, 0.15f + level, seed)
            val x = c.x + cos(a) * radius
            val y = c.y + sin(a) * radius
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, colors[seed].copy(alpha = alphas[seed]), style = Stroke(width = (2f - seed * 0.4f) * px))
    }

    // 8. Nucleo de luz.
    val core = r * 0.5f * (0.85f + 0.35f * level)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Ice.copy(alpha = 0.95f), accent.copy(alpha = 0.75f), DeepBlue.copy(alpha = 0.25f), Color.Transparent),
            center = c,
            radius = core
        ),
        radius = core,
        center = c
    )
    drawCircle(accent.copy(alpha = 0.35f), radius = r * 0.66f, center = c, style = Stroke(width = 1f * px))
}

/** Tres ondas a lo ancho: salen del borde del orbe y se apagan hacia los lados. */
private fun DrawScope.horizontalWaves(t: Float, level: Float, accent: Color, paths: List<Path>) {
    val w = size.width
    val cy = center.y
    val edge = (min(size.width, size.height) / 2f * 0.6f * 1.05f) / w // borde del orbe (0..0.5)
    val amp = min(size.width, size.height) * 0.12f * (0.12f + level)
    val colors = listOf(accent, DeepBlue, Ice)
    for (i in 0 until 3) {
        val path = paths[3 + i]
        path.reset()
        val steps = 120
        for (s in 0..steps) {
            val x = w * s / steps
            val u = x / w
            val envelope = OrbMath.sideFade(u, edge)
            val y = cy + amp * (1f - i * 0.25f) * envelope *
                sin(u * (14f + i * 4f) * PI.toFloat() + t * (3f + i * 1.3f) + i * 1.9f)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, colors[i].copy(alpha = 0.7f - i * 0.15f), style = Stroke(width = (1.8f - i * 0.3f) * density))
    }
}
