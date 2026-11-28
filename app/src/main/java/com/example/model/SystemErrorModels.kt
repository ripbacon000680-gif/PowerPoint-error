package com.example.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ErrorSeverity(val labelVi: String) {
  FATAL("NGHIÊM TRỌNG (FATAL)"),
  CRITICAL("LỖI HỆ THỐNG (CRITICAL)"),
  WARNING("CẢNH BÁO (WARNING)"),
}

enum class ErrorCategory(val labelVi: String) {
  UNCAUGHT_CRASH("Crash tiến trình (Uncaught Exception)"),
  MEMORY_PRESSURE("Cạn kiệt bộ nhớ / OOM Risk"),
  ANR_MAIN_THREAD("Treo luồng chính (ANR Watchdog)"),
  THERMAL_CRITICAL("Quá nhiệt / Pin nguy cấp"),
  STORAGE_LOW("Bộ nhớ lưu trữ sắp hết"),
  SYSTEM_LOG_ERROR("Lỗi tầng hệ thống (Logcat E/F)"),
  PPTX_PARSER_ERROR("Lỗi cấu trúc / Giải mã PowerPoint"),
  COROUTINE_FAULT("Lỗi luồng xử lý nền (Coroutine)"),
}

data class SystemErrorReport(
  val id: String,
  val timestampMs: Long,
  val severity: ErrorSeverity,
  val category: ErrorCategory,
  val title: String,
  val summary: String,
  val technicalDetails: String,
  val stackTrace: String,
  val deviceInfo: String,
  val memorySnapshot: String,
  val activeContext: String,
  val isResolved: Boolean = false,
) {
  fun formattedTime(): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(timestampMs))
  }

  fun toCopyableText(): String = buildString {
    appendLine("========== SLIDEGUARD SYSTEM ERROR REPORT ==========")
    appendLine("ID: $id")
    appendLine("Thời gian: ${formattedTime()}")
    appendLine("Mức độ: ${severity.labelVi}")
    appendLine("Phân loại: ${category.labelVi}")
    appendLine("Tiêu đề: $title")
    appendLine("Tóm tắt: $summary")
    if (activeContext.isNotBlank()) {
      appendLine("Ngữ cảnh: $activeContext")
    }
    appendLine("Thiết bị: $deviceInfo")
    appendLine("Bộ nhớ: $memorySnapshot")
    if (technicalDetails.isNotBlank()) {
      appendLine("--- Chi tiết kỹ thuật ---")
      appendLine(technicalDetails)
    }
    if (stackTrace.isNotBlank()) {
      appendLine("--- Stack Trace / Log ---")
      appendLine(stackTrace)
    }
    appendLine("====================================================")
  }
}

data class SystemHealthSnapshot(
  val usedHeapMb: Long = 0L,
  val maxHeapMb: Long = 1L,
  val heapPercent: Int = 0,
  val deviceAvailMemMb: Long = 0L,
  val deviceTotalMemMb: Long = 0L,
  val isLowMemory: Boolean = false,
  val storageAvailMb: Long = 0L,
  val batteryTempC: Float = 0f,
  val batteryPercent: Int = 100,
  val thermalStatusLabel: String = "Bình thường",
  val mainThreadLatencyMs: Long = 0L,
  val isMonitoringActive: Boolean = true,
  val lastCheckedMs: Long = 0L,
)
