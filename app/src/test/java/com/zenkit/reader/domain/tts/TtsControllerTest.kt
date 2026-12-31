package com.zenkit.reader.domain.tts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TtsControllerTest {
    private data class Spoken(val text: String, val utteranceId: String, val rate: Float, val voice: String?)

    private class FakeTtsEngine(
        private val autoReady: Boolean,
        private val voices: List<TtsVoiceOption>,
    ) : TtsEngine {
        var listener: ((TtsEngineEvent) -> Unit)? = null
        var initializeCount = 0
        var stopCount = 0
        var shutdownCount = 0
        val spoken = mutableListOf<Spoken>()

        override fun initialize(listener: (TtsEngineEvent) -> Unit) {
            initializeCount++
            this.listener = listener
            if (autoReady) listener(TtsEngineEvent.Ready(voices))
        }

        override fun speak(text: String, utteranceId: String, rate: Float, voiceName: String?) {
            spoken += Spoken(text, utteranceId, rate, voiceName)
        }

        override fun stopSpeaking() {
            stopCount++
        }

        override fun shutdown() {
            shutdownCount++
            listener = null
        }

        fun emit(event: TtsEngineEvent) {
            listener?.invoke(event)
        }

        fun completeLast() {
            emit(TtsEngineEvent.Done(spoken.last().utteranceId))
        }
    }

    private class Harness(
        autoReady: Boolean = true,
        private val voices: List<TtsVoiceOption> = VOICES,
    ) {
        val engines = mutableListOf<FakeTtsEngine>()
        val notices = mutableListOf<String>()
        val startedSegments = mutableListOf<Pair<Int, Int>>()
        val spokenOffsets = mutableListOf<Int>()
        var chapterCompleted = 0
        val controller = TtsController(
            engineFactory = {
                FakeTtsEngine(autoReady, voices).also { engines += it }
            },
            onSegmentStarted = { segment, index -> startedSegments += index to segment.startOffset },
            onSpokenOffset = { spokenOffsets += it },
            onChapterCompleted = { chapterCompleted++ },
            onNotice = { notices += it },
        )
        val engine: FakeTtsEngine
            get() = engines.last()
        val state: TtsUiState
            get() = controller.state.value

        companion object {
            val VOICES = listOf(
                TtsVoiceOption("zh-cn-x", "中文（中国） · x"),
                TtsVoiceOption("zh-tw-y", "中文（台湾） · y"),
            )
        }
    }

    private fun segments(vararg texts: String): List<TtsSegment> {
        var offset = 0
        return texts.mapIndexed { index, text ->
            val segment = TtsSegment(index = index, text = text, startOffset = offset, endOffset = offset + text.length)
            offset += text.length + 10
            segment
        }
    }

    @Test
    fun openSessionInitializesEngineAndSpeaksFromRequestedSegment() {
        val harness = Harness()
        val segs = segments("第一段。", "第二段。", "第三段。")
        harness.controller.openSession("第一章", segs, startIndex = 1, autoPlay = true)

        val state = harness.state
        assertEquals(TtsPlaybackStatus.Speaking, state.status)
        assertEquals(TtsPauseReason.NONE, state.pauseReason)
        assertEquals(1, state.segmentIndex)
        assertEquals(3, state.segmentCount)
        assertEquals("第二段。", state.currentText)
        assertEquals("第一章", state.chapterTitle)
        assertTrue(state.engineReady)
        assertEquals(Harness.VOICES, state.voices)
        assertNull(state.message)
        assertEquals(1, harness.engine.initializeCount)
        assertEquals(listOf(Spoken("第二段。", "tts-1", 1.0f, null)), harness.engine.spoken)
        assertEquals(listOf(1 to segs[1].startOffset), harness.startedSegments)
    }

    @Test
    fun engineUnavailableReportsNoticeAndRetryResumesSession() {
        val harness = Harness(autoReady = false)
        val segs = segments("第一段。", "第二段。")
        harness.controller.openSession("第一章", segs, startIndex = 0)
        assertEquals(TtsPlaybackStatus.Preparing, harness.state.status)
        assertEquals(1, harness.engines.size)

        val message = "未找到可用的系统语音引擎，请先在系统设置中安装或启用文字转语音服务"
        harness.engine.emit(TtsEngineEvent.Failed(message))
        assertEquals(TtsPlaybackStatus.Unavailable, harness.state.status)
        assertFalse(harness.state.engineReady)
        assertEquals(message, harness.state.message)
        assertEquals(2, harness.state.segmentCount)
        assertEquals(listOf(message), harness.notices)
        assertTrue(harness.engine.spoken.isEmpty())

        harness.controller.retryEngine()
        assertEquals(2, harness.engines.size)
        assertEquals(TtsPlaybackStatus.Preparing, harness.state.status)
        assertNull(harness.state.message)
        harness.engine.emit(TtsEngineEvent.Ready(Harness.VOICES))
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)
        assertEquals(listOf(Spoken("第一段。", "tts-1", 1.0f, null)), harness.engine.spoken)
    }

    @Test
    fun ensureEngineDetectsAvailabilityOnceAndPublishesVoices() {
        val harness = Harness()
        harness.controller.ensureEngine()
        assertTrue(harness.state.engineReady)
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)
        assertEquals(Harness.VOICES, harness.state.voices)
        assertEquals(1, harness.engines.size)
        harness.controller.ensureEngine()
        assertEquals(1, harness.engines.size)
        assertEquals(1, harness.engine.initializeCount)
        assertTrue(harness.engine.spoken.isEmpty())
    }

    @Test
    fun ensureEngineFailureShowsUnavailableAndStopKeepsUnavailableMessage() {
        val harness = Harness(autoReady = false)
        harness.controller.ensureEngine()
        val message = "系统未提供中文语音数据"
        harness.engine.emit(TtsEngineEvent.Failed(message))
        assertEquals(TtsPlaybackStatus.Unavailable, harness.state.status)
        assertEquals(message, harness.state.message)
        assertFalse(harness.state.engineReady)

        harness.controller.stop()
        assertEquals(TtsPlaybackStatus.Unavailable, harness.state.status)
        assertEquals(message, harness.state.message)

        harness.controller.ensureEngine()
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)
        assertNull(harness.state.message)
        assertEquals(2, harness.engines.size)
        harness.engine.emit(TtsEngineEvent.Ready(Harness.VOICES))
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)
        assertTrue(harness.state.engineReady)
    }

    @Test
    fun engineCheckingTracksInitializationUntilReadyOrFailed() {
        val harness = Harness(autoReady = false)
        harness.controller.ensureEngine()
        assertTrue(harness.state.engineChecking)
        assertFalse(harness.state.engineReady)
        harness.engine.emit(TtsEngineEvent.Ready(Harness.VOICES))
        assertFalse(harness.state.engineChecking)
        assertTrue(harness.state.engineReady)

        val failing = Harness(autoReady = false)
        failing.controller.ensureEngine()
        assertTrue(failing.state.engineChecking)
        failing.engine.emit(TtsEngineEvent.Failed("无可用引擎"))
        assertFalse(failing.state.engineChecking)
        assertEquals(TtsPlaybackStatus.Unavailable, failing.state.status)
    }

    @Test
    fun retryEngineWithoutSessionJustReinitializesEngine() {
        val harness = Harness(autoReady = false)
        harness.controller.ensureEngine()
        harness.engine.emit(TtsEngineEvent.Failed("失败"))
        harness.controller.retryEngine()
        assertEquals(2, harness.engines.size)
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)
        harness.engine.emit(TtsEngineEvent.Ready(Harness.VOICES))
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)
        assertTrue(harness.state.engineReady)
        harness.controller.retryEngine()
        assertEquals(2, harness.engines.size)
    }

    @Test
    fun pauseAndResumeIgnoresStaleUtteranceEvents() {
        val harness = Harness()
        val segs = segments("第一段。", "第二段。")
        harness.controller.openSession("第一章", segs, startIndex = 0)
        assertEquals("tts-1", harness.engine.spoken.single().utteranceId)

        harness.controller.pause(TtsPauseReason.USER)
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertEquals(TtsPauseReason.USER, harness.state.pauseReason)
        assertEquals(1, harness.engine.stopCount)

        harness.engine.emit(TtsEngineEvent.Done("tts-1"))
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-1", 1, 2))
        harness.engine.emit(TtsEngineEvent.Error("tts-1", "忽略"))
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertEquals(0, harness.state.segmentIndex)
        assertEquals(1, harness.engine.spoken.size)
        assertTrue(harness.spokenOffsets.isEmpty())
        assertTrue(harness.notices.isEmpty())

        harness.controller.play()
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)
        assertEquals(TtsPauseReason.NONE, harness.state.pauseReason)
        assertEquals("tts-2", harness.engine.spoken.last().utteranceId)
        harness.engine.emit(TtsEngineEvent.Done("tts-1"))
        assertEquals(0, harness.state.segmentIndex)
        harness.engine.emit(TtsEngineEvent.Done("tts-2"))
        assertEquals(1, harness.state.segmentIndex)
        assertEquals("第二段。", harness.state.currentText)
        assertEquals(3, harness.engine.spoken.size)
        assertEquals("第二段。", harness.engine.spoken.last().text)
    }

    @Test
    fun nextAndPrevSegmentWhileSpeakingRestartAndReplayFirstSegment() {
        val harness = Harness()
        val segs = segments("第一段。", "第二段。", "第三段。")
        harness.controller.openSession("第一章", segs, startIndex = 0)

        harness.controller.nextSegment()
        assertEquals(1, harness.state.segmentIndex)
        assertEquals("第二段。", harness.engine.spoken.last().text)
        harness.controller.prevSegment()
        assertEquals(0, harness.state.segmentIndex)
        assertEquals("第一段。", harness.engine.spoken.last().text)
        val stopBefore = harness.engine.stopCount
        val spokenBefore = harness.engine.spoken.size
        harness.controller.prevSegment()
        assertEquals(0, harness.state.segmentIndex)
        assertEquals(stopBefore + 1, harness.engine.stopCount)
        assertEquals(spokenBefore + 1, harness.engine.spoken.size)
        assertEquals("第一段。", harness.engine.spoken.last().text)
        assertEquals("tts-4", harness.engine.spoken.last().utteranceId)

        harness.controller.nextSegment()
        harness.controller.nextSegment()
        assertEquals(2, harness.state.segmentIndex)
        val spokenAtLast = harness.engine.spoken.size
        harness.controller.nextSegment()
        assertEquals(2, harness.state.segmentIndex)
        assertEquals(spokenAtLast, harness.engine.spoken.size)
        assertEquals(listOf(0, 1, 0, 0, 1, 2), harness.startedSegments.map { it.first })
    }

    @Test
    fun nextAndPrevSegmentWhilePausedUpdatesPositionWithoutSpeaking() {
        val harness = Harness()
        val segs = segments("第一段。", "第二段。", "第三段。")
        harness.controller.openSession("第一章", segs, startIndex = 0)
        harness.controller.pause(TtsPauseReason.USER)
        val spokenBefore = harness.engine.spoken.size

        harness.controller.nextSegment()
        assertEquals(1, harness.state.segmentIndex)
        assertEquals("第二段。", harness.state.currentText)
        assertEquals(spokenBefore, harness.engine.spoken.size)
        assertEquals(1 to segs[1].startOffset, harness.startedSegments.last())

        harness.controller.prevSegment()
        assertEquals(0, harness.state.segmentIndex)
        harness.controller.prevSegment()
        assertEquals(0, harness.state.segmentIndex)
        assertEquals(0 to segs[0].startOffset, harness.startedSegments.last())
        assertEquals(spokenBefore, harness.engine.spoken.size)
    }

    @Test
    fun completesChapterAndContinuesWithNextChapter() {
        val harness = Harness()
        val segs = segments("第一段。", "第二段。")
        harness.controller.openSession("第一章", segs, startIndex = 0)

        harness.engine.completeLast()
        assertEquals(1, harness.state.segmentIndex)
        assertEquals("第二段。", harness.state.currentText)
        harness.engine.completeLast()
        assertEquals(TtsPlaybackStatus.Preparing, harness.state.status)
        assertEquals(1, harness.chapterCompleted)
        assertEquals(2, harness.state.segmentCount)

        val nextSegs = segments("下一章第一段。", "下一章第二段。")
        harness.controller.continueNextChapter("第二章", nextSegs)
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)
        assertEquals("第二章", harness.state.chapterTitle)
        assertEquals(0, harness.state.segmentIndex)
        assertEquals(2, harness.state.segmentCount)
        assertEquals("下一章第一段。", harness.state.currentText)
        assertEquals("下一章第一段。", harness.engine.spoken.last().text)
        assertEquals(0 to nextSegs[0].startOffset, harness.startedSegments.last())
    }

    @Test
    fun pausedOnChapterCompletionStaysPausedAfterNextChapterLoads() {
        val harness = Harness()
        val segs = segments("第一段。", "第二段。")
        harness.controller.openSession("第一章", segs, startIndex = 1)
        harness.engine.completeLast()
        assertEquals(1, harness.chapterCompleted)
        assertEquals(TtsPlaybackStatus.Preparing, harness.state.status)

        harness.controller.pause(TtsPauseReason.BACKGROUND)
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertEquals(TtsPauseReason.BACKGROUND, harness.state.pauseReason)

        val spokenBefore = harness.engine.spoken.size
        val nextSegs = segments("第二章第一段。", "第二章第二段。")
        harness.controller.continueNextChapter("第二章", nextSegs)
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertEquals(TtsPauseReason.BACKGROUND, harness.state.pauseReason)
        assertEquals(0, harness.state.segmentIndex)
        assertEquals("第二章第一段。", harness.state.currentText)
        assertEquals(spokenBefore, harness.engine.spoken.size)

        harness.controller.play()
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)
        assertEquals(TtsPauseReason.NONE, harness.state.pauseReason)
        assertEquals("第二章第一段。", harness.engine.spoken.last().text)
    }

    @Test
    fun audioFocusLostPausesWithFocusReasonAndCanResume() {
        val harness = Harness()
        harness.controller.openSession("第一章", segments("第一段。"), startIndex = 0)
        harness.engine.emit(TtsEngineEvent.AudioFocusLost)
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertEquals(TtsPauseReason.AUDIO_FOCUS, harness.state.pauseReason)

        harness.controller.pause(TtsPauseReason.USER)
        assertEquals(TtsPauseReason.AUDIO_FOCUS, harness.state.pauseReason)

        harness.controller.play()
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)
        assertEquals(TtsPauseReason.NONE, harness.state.pauseReason)
        assertEquals("第一段。", harness.engine.spoken.last().text)
    }

    @Test
    fun stopResetsSessionAndIgnoresStaleCallbacks() {
        val harness = Harness()
        harness.controller.openSession("第一章", segments("第一段。", "第二段。"), startIndex = 0)
        harness.controller.stop()
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)
        assertEquals(TtsPauseReason.NONE, harness.state.pauseReason)
        assertEquals(0, harness.state.segmentCount)
        assertEquals(0, harness.state.segmentIndex)
        assertEquals("", harness.state.currentText)
        assertEquals("", harness.state.chapterTitle)
        assertNull(harness.state.message)

        harness.engine.emit(TtsEngineEvent.Done("tts-1"))
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-1", 0, 1))
        harness.engine.emit(TtsEngineEvent.Error("tts-1", "忽略"))
        harness.controller.nextSegment()
        harness.controller.prevSegment()
        harness.controller.play()
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)
        assertEquals(1, harness.engine.spoken.size)
        assertTrue(harness.spokenOffsets.isEmpty())
        assertTrue(harness.notices.isEmpty())
    }

    @Test
    fun openSessionClampsStartIndexAndIgnoresEmptySegments() {
        val harness = Harness()
        harness.controller.openSession("空章节", emptyList(), startIndex = 0)
        assertTrue(harness.engines.isEmpty())
        assertEquals(TtsPlaybackStatus.Idle, harness.state.status)

        val segs = segments("第一段。", "第二段。")
        harness.controller.openSession("第一章", segs, startIndex = 99)
        assertEquals(1, harness.state.segmentIndex)
        harness.controller.openSession("第一章", segs, startIndex = -3)
        assertEquals(0, harness.state.segmentIndex)
        assertEquals(2, harness.engine.spoken.size)
    }

    @Test
    fun configureRestartsCurrentSegmentOnlyWhenSpeakingAndValueChanges() {
        val harness = Harness()
        val segs = segments("第一段。", "第二段。")
        harness.controller.openSession("第一章", segs, startIndex = 1)
        val spokenBefore = harness.engine.spoken.size
        harness.controller.configure(TtsSpeed.NORMAL, null)
        assertEquals(spokenBefore, harness.engine.spoken.size)

        harness.controller.configure(TtsSpeed.FAST, "zh-cn-x")
        assertEquals(TtsSpeed.FAST, harness.state.speed)
        assertEquals("zh-cn-x", harness.state.selectedVoice)
        assertEquals(spokenBefore + 1, harness.engine.spoken.size)
        assertEquals(Spoken("第二段。", "tts-2", 1.5f, "zh-cn-x"), harness.engine.spoken.last())

        harness.controller.configure(TtsSpeed.FAST, "zh-cn-x")
        assertEquals(spokenBefore + 1, harness.engine.spoken.size)

        harness.controller.configure(TtsSpeed.SLOW, "   ")
        assertNull(harness.state.selectedVoice)
        assertEquals(Spoken("第二段。", "tts-3", 0.75f, null), harness.engine.spoken.last())

        harness.controller.pause(TtsPauseReason.USER)
        val spokenWhilePaused = harness.engine.spoken.size
        harness.controller.configure(TtsSpeed.FASTEST, "zh-tw-y")
        assertEquals(spokenWhilePaused, harness.engine.spoken.size)
        harness.controller.play()
        assertEquals(spokenWhilePaused + 1, harness.engine.spoken.size)
        assertEquals(Spoken("第二段。", "tts-4", 2.0f, "zh-tw-y"), harness.engine.spoken.last())
    }

    @Test
    fun rangeStartReportsAbsoluteOffsetAndIgnoresStaleOrPausedEvents() {
        val harness = Harness()
        val segs = listOf(
            TtsSegment(0, "甲甲甲", 0, 3),
            TtsSegment(1, "乙乙乙乙", 10, 14),
            TtsSegment(2, "丙", 20, 21),
        )
        harness.controller.openSession("第一章", segs, startIndex = 0)
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-1", 2, 3))
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-stale", 1, 2))
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-1", 99, 100))
        assertEquals(listOf(2, 3), harness.spokenOffsets)

        harness.engine.completeLast()
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-2", 1, 2))
        assertEquals(listOf(2, 3, 11), harness.spokenOffsets)

        harness.controller.pause(TtsPauseReason.USER)
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-2", 3, 4))
        assertEquals(listOf(2, 3, 11), harness.spokenOffsets)
    }

    @Test
    fun runtimeErrorPausesWithMessageAndResumeClearsIt() {
        val harness = Harness()
        harness.controller.openSession("第一章", segments("第一段。"), startIndex = 0)
        harness.engine.emit(TtsEngineEvent.Error("tts-other", "忽略"))
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)

        harness.engine.emit(TtsEngineEvent.Error("tts-1", "合成失败"))
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertEquals(TtsPauseReason.NONE, harness.state.pauseReason)
        assertEquals("朗读失败：合成失败", harness.state.message)
        assertEquals(listOf("朗读失败：合成失败"), harness.notices)
        assertEquals(1, harness.engine.stopCount)

        harness.controller.play()
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)
        assertNull(harness.state.message)
        assertEquals(2, harness.engine.spoken.size)
    }

    @Test
    fun backgroundPauseDuringPreparationWaitsUntilEngineReady() {
        val harness = Harness(autoReady = false)
        val segs = segments("第一段。", "第二段。")
        harness.controller.openSession("第一章", segs, startIndex = 0)
        assertEquals(TtsPlaybackStatus.Preparing, harness.state.status)

        harness.controller.pause(TtsPauseReason.BACKGROUND)
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertEquals(TtsPauseReason.BACKGROUND, harness.state.pauseReason)

        harness.engine.emit(TtsEngineEvent.Ready(Harness.VOICES))
        assertTrue(harness.state.engineReady)
        assertEquals(TtsPlaybackStatus.Paused, harness.state.status)
        assertTrue(harness.engine.spoken.isEmpty())

        harness.controller.play()
        assertEquals(TtsPlaybackStatus.Speaking, harness.state.status)
        assertEquals(listOf("第一段。"), harness.engine.spoken.map { it.text })
    }

    @Test
    fun openSessionWhileSpeakingSwitchesChapterAndIgnoresOldCallbacks() {
        val harness = Harness()
        harness.controller.openSession("第一章", segments("第一段。", "第二段。"), startIndex = 0)
        harness.engine.emit(TtsEngineEvent.RangeStart("tts-1", 1, 2))
        assertEquals(listOf(1), harness.spokenOffsets)

        val nextSegs = segments("新章一。", "新章二。", "新章三。")
        harness.controller.openSession("第二章", nextSegs, startIndex = 0)
        assertEquals("第二章", harness.state.chapterTitle)
        assertEquals(3, harness.state.segmentCount)
        assertEquals(0, harness.state.segmentIndex)
        assertEquals("tts-2", harness.engine.spoken.last().utteranceId)
        assertEquals(1, harness.engine.stopCount)

        harness.engine.emit(TtsEngineEvent.RangeStart("tts-1", 2, 3))
        assertEquals(listOf(1), harness.spokenOffsets)
        harness.engine.emit(TtsEngineEvent.Done("tts-1"))
        assertEquals(0, harness.state.segmentIndex)
        assertEquals(2, harness.engine.spoken.size)
    }

    @Test
    fun shutdownReleasesEngine() {
        val harness = Harness()
        harness.controller.openSession("第一章", segments("第一段。"), startIndex = 0)
        harness.controller.shutdown()
        assertEquals(1, harness.engine.shutdownCount)
        harness.controller.shutdown()
        assertEquals(1, harness.engines.size)
    }
}
