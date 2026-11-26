package com.example.Zhuki

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    private val dao = db.scoreDao()

    private val _records = MutableStateFlow<List<ScoreEntity>>(emptyList())
    val records: StateFlow<List<ScoreEntity>> = _records.asStateFlow()

    private val _users = MutableStateFlow<List<String>>(emptyList())
    val users: StateFlow<List<String>> = _users.asStateFlow()

    private val _gameOverEvent = MutableSharedFlow<GameStats>()
    val gameOverEvent: SharedFlow<GameStats> = _gameOverEvent.asSharedFlow()

    init {
        refreshData()
    }

    fun refreshData() {
        viewModelScope.launch {
            _records.value = dao.getAllRecords()
            _users.value = dao.getAllUsers()
        }
    }

    fun saveScore(
        userName: String, score: Int, difficulty: Int,
        hits: Int, misses: Int, accuracy: Float,
        gender: String, course: String, birthDate: String, zodiacName: String
    ) {
        viewModelScope.launch {
            dao.insert(
                ScoreEntity(
                    userName = userName, score = score, difficulty = difficulty,
                    hits = hits, misses = misses, accuracy = accuracy,
                    gender = gender, course = course, birthDate = birthDate, zodiacName = zodiacName
                )
            )
            refreshData()
        }
    }

    suspend fun getUserProfile(name: String): ScoreEntity? = dao.getUserProfile(name)
    fun deleteUser(name: String) {
        viewModelScope.launch {
            dao.deleteUser(name)
            refreshData()
        }
    }

    var stats by mutableStateOf(GameStats())
        private set

    var bugs by mutableStateOf<List<Bug>>(emptyList())
        private set

    var timeLeft by mutableStateOf(0)
        private set

    var gameFinished by mutableStateOf(false)
        private set

    var isBonusActive by mutableStateOf(false)
        private set

    var goldPrice by mutableStateOf(8000.0)
        private set

    private var nextId = 0L
    private var spawnCounter = 0
    private var started = false
    private var timerJob: Job? = null
    private var spawnJob: Job? = null
    private var moveJob: Job? = null
    private var bonusJob: Job? = null

    fun startGame(speedMultiplier: Float, maxRoaches: Int, roundDurationSec: Int) {
        if (started) return
        started = true

        stats = GameStats()
        bugs = emptyList()
        timeLeft = roundDurationSec
        gameFinished = false
        isBonusActive = false
        nextId = 0L
        spawnCounter = 0

        viewModelScope.launch {
            val p = GoldRepository.fetchAndSaveGoldPrice(getApplication())
            if (p != null) goldPrice = p
        }

        timerJob = viewModelScope.launch {
            while (timeLeft > 0 && !gameFinished) {
                delay(1000)
                timeLeft--
            }
            if (!gameFinished) {
                gameFinished = true
                _gameOverEvent.emit(stats)
            }
        }

        spawnJob = viewModelScope.launch {
            while (isActive && !gameFinished) {
                spawnCounter++
                val spawnGold = (spawnCounter % 28 == 0)
                if (bugs.size < maxRoaches || spawnGold) {
                    bugs = bugs + spawnBug(nextId++, speedMultiplier, if (spawnGold) BugType.GOLD else null)
                }
                delay(700)
            }
        }

        bonusJob = viewModelScope.launch {
            while (isActive && !gameFinished) {
                delay(15000)
                if (!gameFinished) isBonusActive = true
            }
        }
    }

    fun moveBugs(tiltX: Float, tiltY: Float) {
        if (gameFinished || moveJob?.isActive == true) return
        moveJob = viewModelScope.launch {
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
                        val stx = tiltX.coerceIn(-maxTilt, maxTilt)
                        val sty = tiltY.coerceIn(-maxTilt, maxTilt)
                        nx -= stx * 0.003f
                        ny -= sty * 0.003f
                    }
                    if (nx < 0f || nx > 1f) nvx = -nvx
                    if (ny < 0f || ny > 1f) nvy = -nvy
                    nx = nx.coerceIn(0f, 1f)
                    ny = ny.coerceIn(0f, 1f)
                    newList.add(bug.copy(x = nx, y = ny, vx = nvx, vy = nvy))
                }
                bugs = newList
            }
        }
    }

    fun onBugTapped(bug: Bug) {
        val points = if (bug.type == BugType.GOLD) {
            (goldPrice / 100).toInt().coerceAtLeast(1)
        } else bug.type.score
        stats = stats.copy(score = stats.score + points, hits = stats.hits + 1)
        bugs = bugs - bug
    }

    fun onMiss() {
        stats = stats.copy(score = (stats.score - 1).coerceAtLeast(0), misses = stats.misses + 1)
    }

    fun stopTimers() {
        timerJob?.cancel()
        spawnJob?.cancel()
        moveJob?.cancel()
        bonusJob?.cancel()
        started = false
    }

    override fun onCleared() {
        super.onCleared()
        stopTimers()
    }

    private fun spawnBug(id: Long, speedMultiplier: Float, forcedType: BugType?): Bug {
        val rnd = Random.Default
        val type = forcedType ?: when (rnd.nextInt(100)) {
            in 0..69 -> BugType.COMMON
            in 70..89 -> BugType.FAST
            else -> BugType.RARE
        }
        val baseSpeed = 0.004f * speedMultiplier * type.speedFactor
        val angle = rnd.nextFloat() * 2f * Math.PI.toFloat()
        return Bug(
            id = id, type = type,
            x = rnd.nextFloat(), y = rnd.nextFloat(),
            vx = cos(angle) * baseSpeed,
            vy = sin(angle) * baseSpeed
        )
    }
}