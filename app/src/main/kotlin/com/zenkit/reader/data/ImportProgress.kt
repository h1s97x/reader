package com.zenkit.reader.data

/** 导入进度上报：已知总字节时按已读字节折算到 0–0.85，未知时按阶段上报，节流到约 1% 一次。 */
internal class ImportProgressReporter(
    private val totalBytes: Long?,
    private val onProgress: (Float) -> Unit,
    private val readWeight: Float = READ_PHASE_WEIGHT,
) {
    private var last = -1f

    fun report(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        if (last < 0f || clamped - last >= 0.01f || clamped >= 1f) {
            last = clamped
            onProgress(clamped)
        }
    }

    /** 流式读取时回调：有总字节数就按比例映射到读取阶段权重内。 */
    fun onBytesRead(bytes: Long) {
        val total = totalBytes
        if (total != null && total > 0L) {
            report((bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) * readWeight)
        } else if (last < 0f) {
            report(readWeight * UNKNOWN_TOTAL_READ_RATIO)
        }
    }

    companion object {
        const val READ_PHASE_WEIGHT = 0.85f
        const val UNKNOWN_TOTAL_READ_RATIO = 0.41f
        const val PARSING_PROGRESS = 0.9f
    }
}

/** 计算无法得知总字节数时读取阶段结束应当上报的进度。 */
internal fun importReadPhaseEnd(totalBytes: Long?, readWeight: Float = ImportProgressReporter.READ_PHASE_WEIGHT): Float =
    if (totalBytes != null && totalBytes > 0L) readWeight else (readWeight + 0.1f).coerceAtMost(0.9f)
