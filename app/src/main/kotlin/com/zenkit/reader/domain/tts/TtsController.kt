package com.zenkit.reader.domain.tts

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 听书播放控制器：管理引擎初始化、分段顺序朗读、暂停 / 继续 / 停止、上一段 / 下一段、
 * 语速与音色切换、章节读完回调和音频焦点丢失暂停。不依赖 Android 框架，便于用 Fake 引擎做 JVM 单测。
 *
 * 朗读位置与阅读进度的同步通过 [onSegmentStarted] / [onSpokenOffset] 交给上层处理；
 * 当前章节读完后状态进入 Preparing 并触发 [onChapterCompleted]，由上层加载下一章后调用 [continueNextChapter]。
 */
class TtsController(
    private val engineFactory: () -> TtsEngine,
    private val onSegmentStarted: (TtsSegment, Int) -> Unit = { _, _ -> },
    private val onSpokenOffset: (Int) -> Unit = {},
    private val onChapterCompleted: () -> Unit = {},
    private val onNotice: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    private var engine: TtsEngine? = null
    private var engineReady = false
    private var initializing = false
    private var pendingPlay = false
    private var segments: List<TtsSegment> = emptyList()
    private var chapterTitle: String = ""
    private var utteranceSeq = 0L
    private var activeUtteranceId: String? = null

    /** 仅同步语速与音色；朗读中切换会立即从当前段开头按新配置重读。 */
    fun configure(speed: TtsSpeed, voice: String?) {
        val normalizedVoice = voice?.takeIf { it.isNotBlank() }
        val current = _state.value
        if (current.speed == speed && current.selectedVoice == normalizedVoice) return
        _state.update { it.copy(speed = speed, selectedVoice = normalizedVoice) }
        if (_state.value.status == TtsPlaybackStatus.Speaking) {
            activeUtteranceId = null
            engine?.stopSpeaking()
            speakCurrent()
        }
    }

    /** 仅检测引擎是否可用并获取音色列表，不改变空闲状态；不可用时进入 Unavailable 并给出降级说明。 */
    fun ensureEngine() {
        if (engineReady || initializing) return
        if (_state.value.status == TtsPlaybackStatus.Unavailable) {
            _state.update { it.copy(status = TtsPlaybackStatus.Idle, message = null, engineReady = false) }
        }
        startEngine()
    }

    /** 重新初始化引擎：若之前是播放请求失败且已有分段，恢复后从当前段继续朗读。 */
    fun retryEngine() {
        if (engineReady || initializing) return
        val resumeSession = segments.isNotEmpty() && _state.value.status == TtsPlaybackStatus.Unavailable
        shutdownEngine()
        if (resumeSession) {
            pendingPlay = true
            _state.update {
                it.copy(
                    status = TtsPlaybackStatus.Preparing,
                    pauseReason = TtsPauseReason.NONE,
                    message = null,
                    engineReady = false,
                )
            }
            startEngine()
        } else {
            _state.update {
                if (it.status == TtsPlaybackStatus.Unavailable) {
                    it.copy(status = TtsPlaybackStatus.Idle, message = null, engineReady = false)
                } else {
                    it
                }
            }
            startEngine()
        }
    }

    /** 打开一个章节的朗读会话；[autoPlay] 为 true 时立即从 [startIndex] 开始朗读。 */
    fun openSession(
        chapterTitle: String,
        segments: List<TtsSegment>,
        startIndex: Int,
        autoPlay: Boolean = true,
    ) {
        if (segments.isEmpty()) return
        this.chapterTitle = chapterTitle
        this.segments = segments
        val index = startIndex.coerceIn(0, segments.lastIndex)
        activeUtteranceId = null
        pendingPlay = false
        engine?.stopSpeaking()
        _state.update { state ->
            val nextStatus = when (state.status) {
                TtsPlaybackStatus.Speaking, TtsPlaybackStatus.Preparing -> TtsPlaybackStatus.Idle
                else -> state.status
            }
            state.copy(
                status = nextStatus,
                pauseReason = TtsPauseReason.NONE,
                segmentIndex = index,
                segmentCount = segments.size,
                currentText = segments[index].text,
                chapterTitle = chapterTitle,
            )
        }
        if (autoPlay) play()
    }

    /** 章节读完后上层成功加载下一章时调用：接管新分段并继续朗读（若此前已被音频焦点暂停则保持暂停）。 */
    fun continueNextChapter(chapterTitle: String, segments: List<TtsSegment>) {
        if (segments.isEmpty()) {
            stop()
            return
        }
        this.chapterTitle = chapterTitle
        this.segments = segments
        activeUtteranceId = null
        engine?.stopSpeaking()
        val paused = _state.value.status == TtsPlaybackStatus.Paused
        _state.update {
            it.copy(
                status = if (paused) TtsPlaybackStatus.Paused else TtsPlaybackStatus.Idle,
                segmentIndex = 0,
                segmentCount = segments.size,
                currentText = segments.first().text,
                chapterTitle = chapterTitle,
            )
        }
        if (!paused) play()
    }

    fun play() {
        if (segments.isEmpty()) return
        if (_state.value.status == TtsPlaybackStatus.Speaking) return
        if (engineReady) {
            speakCurrent()
            return
        }
        if (_state.value.status == TtsPlaybackStatus.Unavailable) shutdownEngine()
        pendingPlay = true
        _state.update {
            it.copy(status = TtsPlaybackStatus.Preparing, pauseReason = TtsPauseReason.NONE, message = null)
        }
        if (!initializing) startEngine()
    }

    fun pause(reason: TtsPauseReason) {
        when (_state.value.status) {
            TtsPlaybackStatus.Speaking -> {
                activeUtteranceId = null
                engine?.stopSpeaking()
                _state.update { it.copy(status = TtsPlaybackStatus.Paused, pauseReason = reason) }
            }

            TtsPlaybackStatus.Preparing -> {
                pendingPlay = false
                if (segments.isEmpty()) {
                    _state.update { it.copy(status = TtsPlaybackStatus.Idle, pauseReason = TtsPauseReason.NONE) }
                } else {
                    _state.update { it.copy(status = TtsPlaybackStatus.Paused, pauseReason = reason) }
                }
            }

            else -> Unit
        }
    }

    fun stop() {
        pendingPlay = false
        activeUtteranceId = null
        engine?.stopSpeaking()
        segments = emptyList()
        chapterTitle = ""
        _state.update { state ->
            val nextStatus = if (state.status == TtsPlaybackStatus.Unavailable) {
                TtsPlaybackStatus.Unavailable
            } else {
                TtsPlaybackStatus.Idle
            }
            state.copy(
                status = nextStatus,
                pauseReason = TtsPauseReason.NONE,
                segmentIndex = 0,
                segmentCount = 0,
                currentText = "",
                chapterTitle = "",
                message = if (nextStatus == TtsPlaybackStatus.Unavailable) state.message else null,
            )
        }
    }

    fun nextSegment() {
        val index = _state.value.segmentIndex
        if (index >= segments.lastIndex) return
        moveToSegment(index + 1)
    }

    fun prevSegment() {
        val index = _state.value.segmentIndex
        if (index <= 0) {
            if (_state.value.status == TtsPlaybackStatus.Speaking) {
                activeUtteranceId = null
                engine?.stopSpeaking()
                speakCurrent()
            }
            return
        }
        moveToSegment(index - 1)
    }

    fun shutdown() {
        pendingPlay = false
        activeUtteranceId = null
        segments = emptyList()
        chapterTitle = ""
        shutdownEngine()
        initializing = false
    }

    private fun moveToSegment(index: Int) {
        val segment = segments.getOrNull(index) ?: return
        _state.update {
            it.copy(
                segmentIndex = index,
                segmentCount = segments.size,
                currentText = segment.text,
                message = if (it.status == TtsPlaybackStatus.Unavailable) it.message else null,
            )
        }
        if (_state.value.status == TtsPlaybackStatus.Speaking) {
            activeUtteranceId = null
            engine?.stopSpeaking()
            speakCurrent()
        } else if (_state.value.status == TtsPlaybackStatus.Paused) {
            onSegmentStarted(segment, index)
        }
    }

    private fun speakCurrent() {
        val segment = segments.getOrNull(_state.value.segmentIndex) ?: return
        val currentEngine = engine ?: return
        val utteranceId = "tts-${++utteranceSeq}"
        activeUtteranceId = utteranceId
        _state.update {
            it.copy(
                status = TtsPlaybackStatus.Speaking,
                pauseReason = TtsPauseReason.NONE,
                segmentIndex = it.segmentIndex.coerceIn(0, segments.lastIndex),
                segmentCount = segments.size,
                currentText = segment.text,
                chapterTitle = chapterTitle,
                message = null,
            )
        }
        onSegmentStarted(segment, _state.value.segmentIndex)
        currentEngine.speak(segment.text, utteranceId, _state.value.speed.rate, _state.value.selectedVoice)
    }

    private fun startEngine() {
        shutdownEngine()
        initializing = true
        _state.update { it.copy(engineChecking = true) }
        val newEngine = runCatching { engineFactory() }.getOrElse { error ->
            handleFailed("无法创建系统语音引擎：${error.message ?: "未知错误"}")
            return
        }
        engine = newEngine
        newEngine.initialize(::onEngineEvent)
    }

    private fun shutdownEngine() {
        engine?.shutdown()
        engine = null
        engineReady = false
        initializing = false
        _state.update { if (it.engineChecking) it.copy(engineChecking = false) else it }
    }

    private fun onEngineEvent(event: TtsEngineEvent) {
        when (event) {
            is TtsEngineEvent.Ready -> handleReady(event.voices)
            is TtsEngineEvent.Failed -> handleFailed(event.message)
            is TtsEngineEvent.Done -> handleDone(event.utteranceId)
            is TtsEngineEvent.Error -> handleError(event.utteranceId, event.message)
            is TtsEngineEvent.RangeStart -> handleRange(event.utteranceId, event.start)
            TtsEngineEvent.AudioFocusLost -> pause(TtsPauseReason.AUDIO_FOCUS)
        }
    }

    private fun handleReady(voices: List<TtsVoiceOption>) {
        initializing = false
        engineReady = true
        _state.update {
            it.copy(
                voices = voices,
                message = null,
                engineReady = true,
                engineChecking = false,
                status = if (it.status == TtsPlaybackStatus.Unavailable) TtsPlaybackStatus.Idle else it.status,
            )
        }
        if (pendingPlay) {
            pendingPlay = false
            if (segments.isNotEmpty()) {
                val index = _state.value.segmentIndex.coerceIn(0, segments.lastIndex)
                _state.update {
                    it.copy(segmentIndex = index, segmentCount = segments.size, currentText = segments[index].text)
                }
                speakCurrent()
            } else {
                _state.update { it.copy(status = TtsPlaybackStatus.Idle) }
            }
        }
    }

    private fun handleFailed(message: String) {
        initializing = false
        engineReady = false
        pendingPlay = false
        activeUtteranceId = null
        shutdownEngine()
        _state.update {
            it.copy(
                status = TtsPlaybackStatus.Unavailable,
                pauseReason = TtsPauseReason.NONE,
                message = message,
                engineReady = false,
                engineChecking = false,
            )
        }
        onNotice(message)
    }

    private fun handleDone(utteranceId: String) {
        if (utteranceId != activeUtteranceId) return
        if (_state.value.status != TtsPlaybackStatus.Speaking) return
        activeUtteranceId = null
        val index = _state.value.segmentIndex
        if (index < segments.lastIndex) {
            val next = segments[index + 1]
            _state.update {
                it.copy(segmentIndex = index + 1, currentText = next.text, segmentCount = segments.size)
            }
            speakCurrent()
        } else {
            _state.update {
                it.copy(status = TtsPlaybackStatus.Preparing, pauseReason = TtsPauseReason.NONE)
            }
            onChapterCompleted()
        }
    }

    private fun handleError(utteranceId: String?, message: String) {
        if (_state.value.status != TtsPlaybackStatus.Speaking) return
        if (utteranceId != null && utteranceId != activeUtteranceId) return
        activeUtteranceId = null
        engine?.stopSpeaking()
        val notice = "朗读失败：$message"
        _state.update {
            it.copy(status = TtsPlaybackStatus.Paused, pauseReason = TtsPauseReason.NONE, message = notice)
        }
        onNotice(notice)
    }

    private fun handleRange(utteranceId: String, start: Int) {
        if (utteranceId != activeUtteranceId) return
        if (_state.value.status != TtsPlaybackStatus.Speaking) return
        val segment = segments.getOrNull(_state.value.segmentIndex) ?: return
        onSpokenOffset(segment.startOffset + start.coerceIn(0, segment.text.length))
    }
}
