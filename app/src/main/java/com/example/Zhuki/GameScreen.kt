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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun GameScreen(
    speedMultiplier: Float,
    maxRoaches: Int,
    roundDurationSec: Int,
    isActive: Boolean,
    onGameOver: (GameStats) -> Unit
) {
    var stats by remember { mutableStateOf(GameStats()) }
    var bugs by remember { mutableStateOf<List<Bug>>(emptyList()) }
    var timeLeft by remember { mutableIntStateOf(roundDurationSec) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    var nextId by remember { mutableLongStateOf(0L) }
    var gameFinished by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val currentOnGameOver by rememberUpdatedState(onGameOver)
    val currentStats by rememberUpdatedState(stats)

    var isBonusActive by remember { mutableStateOf(false) }
    var bonusTimeLeft by remember { mutableIntStateOf(0) }
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    var soundId by remember { mutableIntStateOf(0) }
    var soundPool by remember { mutableStateOf<SoundPool?>(null) }

    var goldPrice by remember { mutableStateOf(8000.0) }
    var spawnCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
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
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    LaunchedEffect(Unit) {
        val price = GoldRepository.fetchAndSaveGoldPrice(context)
        if (price != null) goldPrice = price
    }

    DisposableEffect(isActive) {
        if (!isActive) {
            gameFinished = true
            currentOnGameOver(currentStats)
        }
        onDispose {
            if (!gameFinished) {
                gameFinished = true
                currentOnGameOver(currentStats)
            }
        }
    }

    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                event?.let {
                    tiltX = it.values[0]
                    tiltY = it.values[1]
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        accelerometer?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sensorManager.unregisterListener(listener) }
    }

    LaunchedEffect(isBonusActive) {
        if (isBonusActive) {
            try { soundPool?.play(soundId, 1f, 1f, 1, 0, 1f) } catch (e: Exception) {}
            while (bonusTimeLeft > 0) {
                delay(1000)
                bonusTimeLeft--
            }
            isBonusActive = false
        }
    }

    LaunchedEffect(Unit) {
        while (isActive && !gameFinished) {
            delay(15000)
            if (!gameFinished) {
                isBonusActive = true
                bonusTimeLeft = 10
            }
        }
    }

    LaunchedEffect(Unit) {
        while (timeLeft > 0 && !gameFinished && isActive) {
            delay(1000)
            timeLeft--
        }
        if (!gameFinished && isActive) {
            gameFinished = true
            currentOnGameOver(currentStats)
        }
    }

    LaunchedEffect(maxRoaches, gameFinished) {
        if (gameFinished) return@LaunchedEffect
        while (isActive && !gameFinished) {
            spawnCounter++
            val spawnGold = (spawnCounter % 28 == 0)

            if (bugs.size < maxRoaches || spawnGold) {
                val newBug = spawnBug(nextId++, speedMultiplier, if (spawnGold) BugType.GOLD else null)
                bugs = bugs + newBug
            }
            delay(700)
        }
    }

    LaunchedEffect(gameFinished, isActive) {
        if (gameFinished) return@LaunchedEffect
        while (isActive && !gameFinished) {
            delay(16)
            val newList = ArrayList<Bug>(bugs.size)
            for (bug in bugs) {
                var nx = bug.x + bug.vx
                var ny = bug.y + bug.vy
                var nvx = bug.vx
                var nvy = bug.vy

                if (isBonusActive) {
                    val maxTilt = 5f
                    val safeTiltX = tiltX.coerceIn(-maxTilt, maxTilt)
                    val safeTiltY = tiltY.coerceIn(-maxTilt, maxTilt)
                    nx -= safeTiltX * 0.003f
                    ny -= safeTiltY * 0.003f
                }

                if (nx < 0f || nx > 1f) { nvx = -nvx }
                if (ny < 0f || ny > 1f) { nvy = -nvy }

                nx = nx.coerceIn(0f, 1f)
                ny = ny.coerceIn(0f, 1f)

                newList.add(bug.copy(x = nx, y = ny, vx = nvx, vy = nvy))
            }
            bugs = newList
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            soundPool?.release()
            soundPool = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { fieldSize = it }
            .pointerInput(gameFinished) {
                if (gameFinished) return@pointerInput
                detectTapGestures { offset ->
                    val hit = bugs.firstOrNull { bug ->
                        val bx = bug.x * fieldSize.width
                        val by = bug.y * fieldSize.height
                        val r = with(density) { bug.type.sizeDp.dp.toPx() } / 2
                        val dx = offset.x - bx
                        val dy = offset.y - by
                        dx * dx + dy * dy <= r * r
                    }
                    if (hit != null) {
                        val points = if (hit.type == BugType.GOLD) {
                            (goldPrice / 100).toInt().coerceAtLeast(1)
                        } else {
                            hit.type.score
                        }
                        stats = stats.copy(score = stats.score + points, hits = stats.hits + 1)
                        bugs = bugs - hit
                    } else {
                        stats = stats.copy(score = (stats.score - 1).coerceAtLeast(0), misses = stats.misses + 1)
                    }
                }
            }
    ) {
        val density = LocalDensity.current
        bugs.forEach { bug ->
            val pxDp = with(density) { (bug.x * fieldSize.width).toDp() }
            val pyDp = with(density) { (bug.y * fieldSize.height).toDp() }
            Box(
                modifier = Modifier.offset(x = pxDp - bug.type.sizeDp.dp / 2, y = pyDp - bug.type.sizeDp.dp / 2)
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
            Text("Очки: ${stats.score}", style = MaterialTheme.typography.titleMedium)
            Text("Время: $timeLeft", style = MaterialTheme.typography.titleMedium)
        }

        if (isBonusActive) {
            Text(
                text = "БОНУС! Наклони телефон!",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 50.dp)
            )
        }
    }
}

private fun spawnBug(id: Long, speedMultiplier: Float, forcedType: BugType? = null): Bug {
    val rnd = Random.Default
    val type = forcedType ?: when (rnd.nextInt(100)) {
        in 0..69 -> BugType.COMMON
        in 70..89 -> BugType.FAST
        else -> BugType.RARE
    }
    val baseSpeed = 0.004f * speedMultiplier * type.speedFactor
    val angle = rnd.nextFloat() * 2f * Math.PI.toFloat()
    return Bug(
        id = id, type = type, x = rnd.nextFloat(), y = rnd.nextFloat(),
        vx = cos(angle) * baseSpeed, vy = sin(angle) * baseSpeed
    )
}