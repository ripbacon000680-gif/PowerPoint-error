package com.example.monitor

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.util.Log
import com.example.model.ErrorCategory
import com.example.model.ErrorSeverity
import com.example.model.SystemErrorReport
import com.example.model.SystemHealthSnapshot
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.StringWriter
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class SystemHealthMonitor private constructor(private val appContext: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val errorsLock = Any()
  private val errorLogFile = File(appContext.filesDir, "critical_errors_log.json")
  private val seenLogcatHashes = HashSet<Int>()
  private val lastCategoryAlertTime = HashMap<ErrorCategory, Long>()

  private val _errors = MutableStateFlow<List<SystemErrorReport>>(emptyList())
  val errors: StateFlow<List<SystemErrorReport>> = _errors.asStateFlow()

  private val _snapshot = MutableStateFlow(SystemHealthSnapshot())
  val snapshot: StateFlow<SystemHealthSnapshot> = _snapshot.asStateFlow()

  private val _latestUnacknowledgedError = MutableStateFlow<SystemErrorReport?>(null)
  val latestUnacknowledgedError: StateFlow<SystemErrorReport?> =
    _latestUnacknowledgedError.asStateFlow()

  @Volatile var activeContextDescription: String = "Màn hình chính SlideGuard"

  @Volatile private var batteryTempC: Float = 0f

  @Volatile private var batteryPercent: Int = 100

  private var monitorJob: Job? = null
  private var watchdogThread: Thread? = null
  private val isStarted = AtomicBoolean(false)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val lastLatencyMs = AtomicLong(0L)

  private var defaultUncaughtHandler: Thread.UncaughtExceptionHandler? = null

  val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
    reportThrowable(
      severity = ErrorSeverity.CRITICAL,
      category = ErrorCategory.COROUTINE_FAULT,
      title = "Lỗi luồng xử lý nền: ${throwable::class.java.simpleName}",
      summary = throwable.message ?: "Ngoại lệ không xác định trong Coroutine.",
      throwable = throwable,
    )
  }

  private val batteryReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null) return
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        batteryTempC = tempTenths / 10f
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) {
          batteryPercent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
        }
        val health =
          intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
        if (batteryTempC >= 45.0f) {
          reportThrottledError(
            cooldownMs = 45_000L,
            severity = ErrorSeverity.CRITICAL,
            category = ErrorCategory.THERMAL_CRITICAL,
            title = "Cảnh báo quá nhiệt thiết bị (${String.format("%.1f", batteryTempC)}°C)",
            summary = "Nhiệt độ pin vượt ngưỡng an toàn (>= 45°C), hệ thống có thể giảm xung hoặc tắt đột ngột khi trình chiếu.",
            technicalDetails = "BatteryTemp=${batteryTempC}C, Level=$batteryPercent%, HealthCode=$health",
          )
        } else if (health == BatteryManager.BATTERY_HEALTH_OVERHEAT ||
          health == BatteryManager.BATTERY_HEALTH_DEAD
        ) {
          reportThrottledError(
            cooldownMs = 60_000L,
            severity = ErrorSeverity.CRITICAL,
            category = ErrorCategory.THERMAL_CRITICAL,
            title = "Lỗi phần cứng pin / quá nhiệt hệ thống",
            summary = "Android BatteryManager báo trạng thái bất thường (Health=$health).",
            technicalDetails = "BatteryHealth=$health, Temp=${batteryTempC}C, Level=$batteryPercent%",
          )
        }
      }
    }

  fun start() {
    if (!isStarted.compareAndSet(false, true)) return
    loadPersistedErrors()
    installUncaughtExceptionHandler()
    registerBatteryReceiver()
    startMainThreadWatchdog()
    startTelemetryLoop()
  }

  private fun installUncaughtExceptionHandler() {
    defaultUncaughtHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      try {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val report =
          SystemErrorReport(
            id = UUID.randomUUID().toString().take(8).uppercase(),
            timestampMs = System.currentTimeMillis(),
            severity = ErrorSeverity.FATAL,
            category = ErrorCategory.UNCAUGHT_CRASH,
            title = "Crash nghiêm trọng: ${throwable::class.java.simpleName}",
            summary =
              throwable.message?.takeIf { it.isNotBlank() }
                ?: "Tiến trình gặp ngoại lệ không được xử lý trên luồng ${thread.name}.",
            technicalDetails =
              "Thread=${thread.name} (id=${thread.id}), Exception=${throwable::class.java.name}",
            stackTrace = sw.toString().take(6000),
            deviceInfo = buildDeviceInfo(),
            memorySnapshot = buildMemorySnapshotString(),
            activeContext = activeContextDescription,
          )
        saveErrorSynchronously(report)
      } catch (e: Throwable) {
        Log.e(TAG, "Failed to persist crash report", e)
      } finally {
        defaultUncaughtHandler?.uncaughtException(thread, throwable)
      }
    }
  }

  private fun registerBatteryReceiver() {
    try {
      val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        appContext.registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
      } else {
        appContext.registerReceiver(batteryReceiver, filter)
      }
    } catch (e: Throwable) {
      Log.w(TAG, "Battery receiver registration failed", e)
    }
  }

  private fun startMainThreadWatchdog() {
    val thread =
      Thread(
        {
          while (!Thread.currentThread().isInterrupted) {
            try {
              val ack = AtomicBoolean(false)
              val pingStart = System.currentTimeMillis()
              mainHandler.post {
                lastLatencyMs.set(System.currentTimeMillis() - pingStart)
                ack.set(true)
              }
              Thread.sleep(2800L)
              if (!ack.get()) {
                val mainThread = Looper.getMainLooper().thread
                val trace = mainThread.stackTrace.joinToString("\n") { "    at $it" }
                reportThrottledError(
                  cooldownMs = 15_000L,
                  severity = ErrorSeverity.CRITICAL,
                  category = ErrorCategory.ANR_MAIN_THREAD,
                  title = "Phát hiện treo luồng giao diện (ANR Risk)",
                  summary =
                    "Luồng chính (Main Thread) không phản hồi trong hơn 2.8 giây khi đang hoạt động.",
                  technicalDetails =
                    "MainThreadState=${mainThread.state}, BlockedMs>=2800",
                  stackTrace = trace,
                )
              }
            } catch (_: InterruptedException) {
              break
            } catch (e: Throwable) {
              Log.w(TAG, "Watchdog error", e)
            }
          }
        },
        "SlideGuard-ANR-Watchdog",
      )
    thread.isDaemon = true
    thread.start()
    watchdogThread = thread
  }

  private fun startTelemetryLoop() {
    monitorJob?.cancel()
    monitorJob =
      scope.launch {
        while (isActive) {
          collectSnapshotAndCheckThresholds()
          scanProcessLogcatForErrors()
          delay(3000L)
        }
      }
  }

  fun runDeepSystemScan() {
    scope.launch {
      collectSnapshotAndCheckThresholds()
      scanProcessLogcatForErrors()
    }
  }

  private fun collectSnapshotAndCheckThresholds() {
    try {
      val runtime = Runtime.getRuntime()
      val usedHeapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
      val maxHeapMb = (runtime.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)
      val heapPercent = ((usedHeapMb * 100f) / maxHeapMb).toInt().coerceIn(0, 100)

      val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      val memInfo = ActivityManager.MemoryInfo()
      am?.getMemoryInfo(memInfo)
      val availRamMb = memInfo.availMem / (1024L * 1024L)
      val totalRamMb = memInfo.totalMem / (1024L * 1024L)
      val isLowMem = memInfo.lowMemory

      val stat = StatFs(appContext.filesDir.absolutePath)
      val availStorageMb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)

      val thermalLabel =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
          when (pm?.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Bình thường"
            PowerManager.THERMAL_STATUS_LIGHT -> "Ấm nhẹ"
            PowerManager.THERMAL_STATUS_MODERATE -> "Nóng vừa"
            PowerManager.THERMAL_STATUS_SEVERE -> "Quá nhiệt nghiêm trọng"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Nguy cấp nhiệt độ"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Khẩn cấp quá nhiệt"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Sắp tắt do quá nhiệt"
            else -> "Bình thường"
          }
        } else {
          if (batteryTempC >= 43f) "Nóng (${batteryTempC}°C)" else "Bình thường"
        }

      _snapshot.value =
        SystemHealthSnapshot(
          usedHeapMb = usedHeapMb,
          maxHeapMb = maxHeapMb,
          heapPercent = heapPercent,
          deviceAvailMemMb = availRamMb,
          deviceTotalMemMb = totalRamMb,
          isLowMemory = isLowMem,
          storageAvailMb = availStorageMb,
          batteryTempC = batteryTempC,
          batteryPercent = batteryPercent,
          thermalStatusLabel = thermalLabel,
          mainThreadLatencyMs = lastLatencyMs.get(),
          isMonitoringActive = true,
          lastCheckedMs = System.currentTimeMillis(),
        )

      if (isLowMem || heapPercent >= 88) {
        reportThrottledError(
          cooldownMs = 20_000L,
          severity = ErrorSeverity.CRITICAL,
          category = ErrorCategory.MEMORY_PRESSURE,
          title = "Cảnh báo cạn kiệt bộ nhớ hệ thống (${heapPercent}% Heap)",
          summary =
            if (isLowMem) {
              "Hệ điều hành Android đang ở trạng thái Low Memory (còn ${availRamMb}MB RAM)."
            } else {
              "Bộ nhớ JVM Heap của ứng dụng đã đạt $heapPercent% (${usedHeapMb}MB / ${maxHeapMb}MB), nguy cơ OutOfMemoryError."
            },
          technicalDetails =
            "HeapUsed=${usedHeapMb}MB/${maxHeapMb}MB ($heapPercent%), DeviceAvailRAM=${availRamMb}MB/${totalRamMb}MB, lowMemory=$isLowMem",
        )
      }

      if (availStorageMb in 1..100) {
        reportThrottledError(
          cooldownMs = 60_000L,
          severity = ErrorSeverity.CRITICAL,
          category = ErrorCategory.STORAGE_LOW,
          title = "Bộ nhớ lưu trữ thiết bị sắp hết (${availStorageMb}MB)",
          summary =
            "Dung lượng trống trên phân vùng dữ liệu chỉ còn ${availStorageMb}MB, có thể gây lỗi giải nén file PowerPoint hoặc ghi log.",
          technicalDetails = "AvailableInternalStorage=${availStorageMb}MB",
        )
      }

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val status = pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        if (status >= PowerManager.THERMAL_STATUS_SEVERE) {
          reportThrottledError(
            cooldownMs = 45_000L,
            severity = ErrorSeverity.CRITICAL,
            category = ErrorCategory.THERMAL_CRITICAL,
            title = "Hệ thống phát hiện quá nhiệt: $thermalLabel",
            summary =
              "Android PowerManager báo trạng thái nhiệt độ mức $status ($thermalLabel).",
            technicalDetails = "ThermalStatus=$status, BatteryTemp=${batteryTempC}C",
          )
        }
      }
    } catch (e: Throwable) {
      Log.w(TAG, "Snapshot collection error", e)
    }
  }

  private fun scanProcessLogcatForErrors() {
    try {
      val pid = Process.myPid().toString()
      val process =
        Runtime.getRuntime()
          .exec(arrayOf("logcat", "-d", "-t", "120", "-v", "time", "*:E"))
      val reader = BufferedReader(InputStreamReader(process.inputStream))
      val matchedLines = ArrayList<String>()
      reader.useLines { seq ->
        seq.forEach { line ->
          if (line.contains(pid) ||
            line.contains("Fatal signal", ignoreCase = true) ||
            line.contains("OutOfMemoryError") ||
            line.contains("SIGSEGV") ||
            line.contains("SIGABRT")
          ) {
            if (!line.contains("SlideGuardMonitor")) {
              matchedLines.add(line)
            }
          }
        }
      }
      process.destroy()

      if (matchedLines.isNotEmpty()) {
        val recentBlock = matchedLines.takeLast(8).joinToString("\n")
        val hash = recentBlock.hashCode()
        val isNew = synchronized(seenLogcatHashes) { seenLogcatHashes.add(hash) }
        if (isNew) {
          val firstLine = matchedLines.last()
          val isFatal =
            recentBlock.contains("Fatal signal", ignoreCase = true) ||
              recentBlock.contains("OutOfMemoryError") ||
              recentBlock.contains("SIGSEGV")
          reportError(
            severity = if (isFatal) ErrorSeverity.FATAL else ErrorSeverity.CRITICAL,
            category = ErrorCategory.SYSTEM_LOG_ERROR,
            title = "Phát hiện lỗi hệ thống từ Android Logcat",
            summary = firstLine.take(180),
            technicalDetails = "PID=$pid | Số dòng lỗi mới phát hiện: ${matchedLines.size}",
            stackTrace = recentBlock,
          )
        }
      }
    } catch (_: Throwable) {
      // Logcat access can be restricted on certain OEM builds/unit test environments
    }
  }

  fun onTrimMemoryLevel(level: Int) {
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
      level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
    ) {
      reportThrottledError(
        cooldownMs = 20_000L,
        severity = ErrorSeverity.CRITICAL,
        category = ErrorCategory.MEMORY_PRESSURE,
        title = "Hệ điều hành yêu cầu giải phóng RAM khẩn cấp (TrimMemory=$level)",
        summary =
          "Android gửi tín hiệu TRIM_MEMORY mức $level. Hệ thống có thể đóng ứng dụng nếu tải thêm slide dung lượng lớn.",
        technicalDetails = "ComponentCallbacks2.onTrimMemory(level=$level)",
      )
    }
  }

  fun reportThrowable(
    severity: ErrorSeverity = ErrorSeverity.CRITICAL,
    category: ErrorCategory,
    title: String,
    summary: String,
    throwable: Throwable,
  ) {
    val sw = StringWriter()
    throwable.printStackTrace(PrintWriter(sw))
    reportError(
      severity = severity,
      category = category,
      title = title,
      summary = summary,
      technicalDetails = "Exception=${throwable::class.java.name}: ${throwable.message ?: "null"}",
      stackTrace = sw.toString().take(6000),
    )
  }

  fun reportError(
    severity: ErrorSeverity,
    category: ErrorCategory,
    title: String,
    summary: String,
    technicalDetails: String = "",
    stackTrace: String = "",
  ): SystemErrorReport {
    val report =
      SystemErrorReport(
        id = UUID.randomUUID().toString().take(8).uppercase(),
        timestampMs = System.currentTimeMillis(),
        severity = severity,
        category = category,
        title = title,
        summary = summary,
        technicalDetails = technicalDetails,
        stackTrace = stackTrace,
        deviceInfo = buildDeviceInfo(),
        memorySnapshot = buildMemorySnapshotString(),
        activeContext = activeContextDescription,
      )
    saveErrorSynchronously(report)
    _latestUnacknowledgedError.value = report
    return report
  }

  private fun reportThrottledError(
    cooldownMs: Long,
    severity: ErrorSeverity,
    category: ErrorCategory,
    title: String,
    summary: String,
    technicalDetails: String = "",
    stackTrace: String = "",
  ) {
    val now = System.currentTimeMillis()
    val shouldEmit =
      synchronized(lastCategoryAlertTime) {
        val last = lastCategoryAlertTime[category] ?: 0L
        if (now - last >= cooldownMs) {
          lastCategoryAlertTime[category] = now
          true
        } else {
          false
        }
      }
    if (shouldEmit) {
      reportError(severity, category, title, summary, technicalDetails, stackTrace)
    }
  }

  fun dismissBannerAlert() {
    _latestUnacknowledgedError.value = null
  }

  fun markResolved(errorId: String) {
    synchronized(errorsLock) {
      val updated =
        _errors.value.map { if (it.id == errorId) it.copy(isResolved = true) else it }
      _errors.value = updated
      if (_latestUnacknowledgedError.value?.id == errorId) {
        _latestUnacknowledgedError.value = null
      }
      persistErrorsLocked(updated)
    }
  }

  fun clearAllErrors() {
    synchronized(errorsLock) {
      _errors.value = emptyList()
      _latestUnacknowledgedError.value = null
      if (errorLogFile.exists()) {
        errorLogFile.delete()
      }
    }
  }

  fun buildAllErrorsCopyText(): String {
    val list = _errors.value
    if (list.isEmpty()) return "Không có lỗi nghiêm trọng nào được ghi nhận trên SlideGuard."
    return list.joinToString("\n\n") { it.toCopyableText() }
  }

  /**
   * Executes a real caught exception on a background thread through the actual exception reporter
   * so users can verify end-to-end error capture + copy workflow without terminating the process.
   */
  fun runRealExceptionCaptureVerification() {
    scope.launch(coroutineExceptionHandler) {
      val memInfo = _snapshot.value
      throw IllegalStateException(
        "Kiểm tra bẫy ngoại lệ thực tế trên luồng nền (Heap=${memInfo.usedHeapMb}/${memInfo.maxHeapMb}MB, Context=$activeContextDescription)",
      )
    }
  }

  private fun saveErrorSynchronously(report: SystemErrorReport) {
    synchronized(errorsLock) {
      val current = _errors.value.toMutableList()
      current.add(0, report)
      val trimmed = current.take(80)
      _errors.value = trimmed
      persistErrorsLocked(trimmed)
    }
  }

  private fun persistErrorsLocked(list: List<SystemErrorReport>) {
    try {
      val array = JSONArray()
      list.forEach { item ->
        val obj = JSONObject().apply {
          put("id", item.id)
          put("timestampMs", item.timestampMs)
          put("severity", item.severity.name)
          put("category", item.category.name)
          put("title", item.title)
          put("summary", item.summary)
          put("technicalDetails", item.technicalDetails)
          put("stackTrace", item.stackTrace)
          put("deviceInfo", item.deviceInfo)
          put("memorySnapshot", item.memorySnapshot)
          put("activeContext", item.activeContext)
          put("isResolved", item.isResolved)
        }
        array.put(obj)
      }
      errorLogFile.writeText(array.toString())
    } catch (e: Throwable) {
      Log.e(TAG, "Failed to write error log", e)
    }
  }

  private fun loadPersistedErrors() {
    synchronized(errorsLock) {
      if (!errorLogFile.exists()) return
      try {
        val raw = errorLogFile.readText()
        if (raw.isBlank()) return
        val array = JSONArray(raw)
        val loaded = ArrayList<SystemErrorReport>(array.length())
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          val sev =
            runCatching { ErrorSeverity.valueOf(obj.getString("severity")) }
              .getOrDefault(ErrorSeverity.CRITICAL)
          val cat =
            runCatching { ErrorCategory.valueOf(obj.getString("category")) }
              .getOrDefault(ErrorCategory.SYSTEM_LOG_ERROR)
          loaded.add(
            SystemErrorReport(
              id = obj.optString("id"),
              timestampMs = obj.optLong("timestampMs"),
              severity = sev,
              category = cat,
              title = obj.optString("title"),
              summary = obj.optString("summary"),
              technicalDetails = obj.optString("technicalDetails"),
              stackTrace = obj.optString("stackTrace"),
              deviceInfo = obj.optString("deviceInfo"),
              memorySnapshot = obj.optString("memorySnapshot"),
              activeContext = obj.optString("activeContext"),
              isResolved = obj.optBoolean("isResolved", false),
            ),
          )
        }
        _errors.value = loaded
        val latestUnresolvedCrash = loaded.firstOrNull { !it.isResolved }
        if (latestUnresolvedCrash != null) {
          _latestUnacknowledgedError.value = latestUnresolvedCrash
        }
      } catch (e: Throwable) {
        Log.e(TAG, "Failed to parse persisted errors", e)
      }
    }
  }

  private fun buildDeviceInfo(): String =
    "${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) | ABI ${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"}"

  private fun buildMemorySnapshotString(): String {
    val runtime = Runtime.getRuntime()
    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
    val maxMb = (runtime.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)
    return "Heap ${usedMb}MB/${maxMb}MB | RAM trống ${_snapshot.value.deviceAvailMemMb}MB | Nhiệt độ ${batteryTempC}°C"
  }

  companion object {
    private const val TAG = "SlideGuardMonitor"

    @Volatile private var instance: SystemHealthMonitor? = null

    fun getInstance(context: Context): SystemHealthMonitor =
      instance
        ?: synchronized(this) {
          instance ?: SystemHealthMonitor(context.applicationContext).also { instance = it }
        }
  }
}
