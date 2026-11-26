package com.example.Zhuki

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@Composable
fun GameScreen(
    speedMultiplier: Float,
    maxRoaches: Int,
    roundDurationSec: Int,
    isActive: Boolean,
    viewModel: GameViewModel = koinViewModel()
) {
    val context = LocalContext.current
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var soundPool by remember { mutableStateOf<SoundPool?>(null) }
    var soundId by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.startGame(speedMultiplier, maxRoaches, roundDurationSec)
        try {
            val pool = SoundPool.Builder()
                .setMaxStreams(1)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                ).build()
            soundId = pool.load(context, R.raw.bug_scream, 1)
            soundPool = pool
        } catch (_: Exception) { }
    }

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent?) {
                e?.let { tiltX = it.values[0]; tiltY = it.values[1] }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        acc?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sm.unregisterListener(listener) }
    }

    LaunchedEffect(Unit) {
        viewModel.moveBugs(tiltX, tiltY)
    }

    LaunchedEffect(viewModel.isBonusActive) {
        if (viewModel.isBonusActive) soundPool?.play(soundId, 1f, 1f, 1, 0, 1f)
    }

    DisposableEffect(Unit) {
        onDispose { soundPool?.release(); soundPool = null }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { fieldSize = it }
            .pointerInput(viewModel.gameFinished) {
                if (viewModel.gameFinished) return@pointerInput
                detectTapGestures { offset ->
                    val hit = viewModel.bugs.firstOrNull { bug ->
                        val bx = bug.x * fieldSize.width
                        val by = bug.y * fieldSize.height
                        val r = with(density) { bug.type.sizeDp.dp.toPx() } / 2
                        val dx = offset.x - bx
                        val dy = offset.y - by
                        dx * dx + dy * dy <= r * r
                    }
                    if (hit != null) viewModel.onBugTapped(hit) else viewModel.onMiss()
                }
            }
    ) {
        val density = LocalDensity.current
        viewModel.bugs.forEach { bug ->
            val pxDp = with(density) { (bug.x * fieldSize.width).toDp() }
            val pyDp = with(density) { (bug.y * fieldSize.height).toDp() }
            Box(
                modifier = Modifier.offset(
                    x = pxDp - bug.type.sizeDp.dp / 2,
                    y = pyDp - bug.type.sizeDp.dp / 2
                )
            ) {
                Image(
                    painter = painterResource(id = bug.type.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(bug.type.sizeDp.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Очки: ${viewModel.stats.score}", style = MaterialTheme.typography.titleMedium)
            Text("Время: ${viewModel.timeLeft}", style = MaterialTheme.typography.titleMedium)
        }

        if (viewModel.isBonusActive) {
            Text(
                text = "БОНУС! Наклони телефон!",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 50.dp)
            )
        }
    }
}