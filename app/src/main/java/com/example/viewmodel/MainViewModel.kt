package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.RecentDeckEntry
import com.example.model.SlideDeck
import com.example.model.SystemErrorReport
import com.example.model.SystemHealthSnapshot
import com.example.monitor.SystemHealthMonitor
import com.example.pptx.PptxParser
import com.example.pptx.SamplePptxGenerator
import java.io.ByteArrayInputStream
import java.io.FileInputStream
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class MainTab {
  PRESENTATIONS,
  DIAGNOSTICS,
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val monitor = SystemHealthMonitor.getInstance(application)
  private val parser = PptxParser(monitor)
  private val prefs = application.getSharedPreferences("slideguard_prefs", Context.MODE_PRIVATE)

  val systemErrors: StateFlow<List<SystemErrorReport>> = monitor.errors
  val healthSnapshot: StateFlow<SystemHealthSnapshot> = monitor.snapshot
  val latestBannerError: StateFlow<SystemErrorReport?> = monitor.latestUnacknowledgedError

  private val _selectedTab = MutableStateFlow(MainTab.PRESENTATIONS)
  val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

  private val _activeDeck = MutableStateFlow<SlideDeck?>(null)
  val activeDeck: StateFlow<SlideDeck?> = _activeDeck.asStateFlow()

  private val _currentSlideIndex = MutableStateFlow(0)
  val currentSlideIndex: StateFlow<Int> = _currentSlideIndex.asStateFlow()

  private val _isFullscreenSlideshow = MutableStateFlow(false)
  val isFullscreenSlideshow: StateFlow<Boolean> = _isFullscreenSlideshow.asStateFlow()

  private val _isLoadingDeck = MutableStateFlow(false)
  val isLoadingDeck: StateFlow<Boolean> = _isLoadingDeck.asStateFlow()

  private val _loadFailureMessage = MutableStateFlow<String?>(null)
  val loadFailureMessage: StateFlow<String?> = _loadFailureMessage.asStateFlow()

  private val _recentDecks = MutableStateFlow<List<RecentDeckEntry>>(emptyList())
  val recentDecks: StateFlow<List<RecentDeckEntry>> = _recentDecks.asStateFlow()

  private val _autoAdvanceSeconds = MutableStateFlow(0)
  val autoAdvanceSeconds: StateFlow<Int> = _autoAdvanceSeconds.asStateFlow()

  private val _selectedErrorDetail = MutableStateFlow<SystemErrorReport?>(null)
  val selectedErrorDetail: StateFlow<SystemErrorReport?> = _selectedErrorDetail.asStateFlow()

  private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

  private var autoAdvanceJob: Job? = null

  init {
    loadRecentDecks()
  }

  fun selectTab(tab: MainTab) {
    _selectedTab.value = tab
    monitor.activeContextDescription =
      when (tab) {
        MainTab.PRESENTATIONS ->
          _activeDeck.value?.let { "Xem trước bộ slide: ${it.fileName}" }
            ?: "Màn hình Trình chiếu"
        MainTab.DIAGNOSTICS -> "Bảng Giám sát Lỗi Hệ thống"
      }
  }

  fun openPptxUri(uri: Uri) {
    val ctx = getApplication<Application>()
    viewModelScope.launch(monitor.coroutineExceptionHandler) {
      _isLoadingDeck.value = true
      _loadFailureMessage.value = null
      try {
        try {
          ctx.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        } catch (_: Throwable) {
        }

        val (displayName, sizeBytes) = queryFileMeta(ctx, uri)
        monitor.activeContextDescription = "Đang giải mã file $displayName"

        val result =
          withContext(Dispatchers.IO) {
            val stream =
              ctx.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Không thể mở luồng đọc cho URI: $uri")
            stream.use { input ->
              parser.parseFromStream(
                inputStream = input,
                fileName = displayName,
                uriString = uri.toString(),
                fileSizeBytes = sizeBytes,
              )
            }
          }

        when (result) {
          is PptxParser.ParseResult.Success -> {
            _activeDeck.value = result.deck
            _currentSlideIndex.value = 0
            saveRecentDeck(
              RecentDeckEntry(
                fileName = result.deck.fileName,
                uriString = result.deck.uriString,
                slideCount = result.deck.slides.size,
                fileSizeBytes = result.deck.fileSizeBytes,
                lastOpenedMs = System.currentTimeMillis(),
                isSample = false,
              ),
            )
            monitor.activeContextDescription = "Đã mở ${result.deck.fileName} (${result.deck.slides.size} slides)"
            _toastEvents.tryEmit("Đã nạp ${result.deck.slides.size} slide từ ${result.deck.fileName}")
          }
          is PptxParser.ParseResult.Failure -> {
            _loadFailureMessage.value = result.userMessage
            _toastEvents.tryEmit("Phát hiện lỗi file PowerPoint (#${result.errorId})")
          }
        }
      } catch (t: Throwable) {
        monitor.reportThrowable(
          category = com.example.model.ErrorCategory.PPTX_PARSER_ERROR,
          title = "Không thể mở URI PowerPoint",
          summary = t.message ?: "Lỗi truy cập tệp từ hệ thống.",
          throwable = t,
        )
        _loadFailureMessage.value = t.message ?: "Không thể mở tệp PowerPoint."
      } finally {
        _isLoadingDeck.value = false
      }
    }
  }

  fun openSamplePptxDeck() {
    val ctx = getApplication<Application>()
    viewModelScope.launch(monitor.coroutineExceptionHandler) {
      _isLoadingDeck.value = true
      _loadFailureMessage.value = null
      monitor.activeContextDescription = "Đang nạp SlideGuard_Demo.pptx"
      val result =
        withContext(Dispatchers.IO) {
          val file = SamplePptxGenerator.ensureSamplePptxFile(ctx)
          FileInputStream(file).use { fis ->
            parser.parseFromStream(
              inputStream = fis,
              fileName = file.name,
              uriString = "sample://${file.name}",
              fileSizeBytes = file.length(),
            )
          }
        }
      when (result) {
        is PptxParser.ParseResult.Success -> {
          _activeDeck.value = result.deck
          _currentSlideIndex.value = 0
          saveRecentDeck(
            RecentDeckEntry(
              fileName = result.deck.fileName,
              uriString = result.deck.uriString,
              slideCount = result.deck.slides.size,
              fileSizeBytes = result.deck.fileSizeBytes,
              lastOpenedMs = System.currentTimeMillis(),
              isSample = true,
            ),
          )
          monitor.activeContextDescription = "Đã mở ${result.deck.fileName}"
          _toastEvents.tryEmit("Đã mở bộ slide mẫu (${result.deck.slides.size} slides)")
        }
        is PptxParser.ParseResult.Failure -> {
          _loadFailureMessage.value = result.userMessage
        }
      }
      _isLoadingDeck.value = false
    }
  }

  fun openRecentEntry(entry: RecentDeckEntry) {
    if (entry.isSample || entry.uriString.startsWith("sample://")) {
      openSamplePptxDeck()
    } else {
      openPptxUri(Uri.parse(entry.uriString))
    }
  }

  fun startSlideshow(startIndex: Int = _currentSlideIndex.value) {
    val deck = _activeDeck.value ?: return
    val clamped = startIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
    _currentSlideIndex.value = clamped
    _isFullscreenSlideshow.value = true
    monitor.activeContextDescription =
      "Đang trình chiếu Slide ${clamped + 1}/${deck.slides.size} - ${deck.fileName}"
  }

  fun exitSlideshow() {
    _isFullscreenSlideshow.value = false
    setAutoAdvance(0)
    monitor.activeContextDescription =
      _activeDeck.value?.let { "Xem trước bộ slide: ${it.fileName}" } ?: "Màn hình chính SlideGuard"
  }

  fun setSlideIndex(index: Int) {
    val deck = _activeDeck.value ?: return
    val clamped = index.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
    _currentSlideIndex.value = clamped
    if (_isFullscreenSlideshow.value) {
      monitor.activeContextDescription =
        "Đang trình chiếu Slide ${clamped + 1}/${deck.slides.size} - ${deck.fileName}"
    }
  }

  fun setAutoAdvance(seconds: Int) {
    _autoAdvanceSeconds.value = seconds
    autoAdvanceJob?.cancel()
    if (seconds <= 0) return
    autoAdvanceJob =
      viewModelScope.launch(monitor.coroutineExceptionHandler) {
        while (isActive) {
          delay(seconds * 1000L)
          val deck = _activeDeck.value ?: break
          if (deck.slides.isNotEmpty()) {
            val next = (_currentSlideIndex.value + 1) % deck.slides.size
            setSlideIndex(next)
          }
        }
      }
  }

  fun copyErrorToClipboard(report: SystemErrorReport) {
    val ctx = getApplication<Application>()
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("SlideGuard Error ${report.id}", report.toCopyableText()))
    _toastEvents.tryEmit("Đã sao chép thông báo lỗi #${report.id}")
  }

  fun copyAllErrorsToClipboard() {
    val ctx = getApplication<Application>()
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("SlideGuard All Errors", monitor.buildAllErrorsCopyText()))
    _toastEvents.tryEmit("Đã sao chép toàn bộ báo cáo lỗi hệ thống")
  }

  fun dismissBannerAlert() = monitor.dismissBannerAlert()

  fun openErrorDetail(report: SystemErrorReport) {
    _selectedErrorDetail.value = report
  }

  fun closeErrorDetail() {
    _selectedErrorDetail.value = null
  }

  fun markErrorResolved(errorId: String) = monitor.markResolved(errorId)

  fun clearAllErrors() {
    monitor.clearAllErrors()
    _toastEvents.tryEmit("Đã xóa lịch sử lỗi đã ghi nhận")
  }

  fun runDeepSystemScan() {
    monitor.runDeepSystemScan()
    _toastEvents.tryEmit("Đã chạy kiểm tra RAM, bộ nhớ, nhiệt độ & Logcat")
  }

  fun verifyRealExceptionCapture() {
    monitor.runRealExceptionCaptureVerification()
  }

  fun verifyCorruptedPptxDetection() {
    viewModelScope.launch(Dispatchers.IO + monitor.coroutineExceptionHandler) {
      val corruptedBytes = "NOT_A_VALID_PPTX_HEADER_0xDEAD".toByteArray()
      parser.parseFromStream(
        inputStream = ByteArrayInputStream(corruptedBytes),
        fileName = "File_Bi_Hong_Test.pptx",
        uriString = "diagnostic://corrupt-test",
        fileSizeBytes = corruptedBytes.size.toLong(),
      )
    }
  }

  fun clearLoadError() {
    _loadFailureMessage.value = null
  }

  private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "presentation.pptx"
    var size = 0L
    try {
      context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
          if (nameIdx >= 0) {
            cursor.getString(nameIdx)?.let { if (it.isNotBlank()) name = it }
          }
          if (sizeIdx >= 0) {
            size = cursor.getLong(sizeIdx)
          }
        }
      }
    } catch (_: Throwable) {
    }
    return name to size
  }

  private fun loadRecentDecks() {
    val raw = prefs.getString("recent_decks", null) ?: return
    try {
      val arr = JSONArray(raw)
      val list = ArrayList<RecentDeckEntry>(arr.length())
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        list.add(
          RecentDeckEntry(
            fileName = o.optString("fileName"),
            uriString = o.optString("uriString"),
            slideCount = o.optInt("slideCount"),
            fileSizeBytes = o.optLong("fileSizeBytes"),
            lastOpenedMs = o.optLong("lastOpenedMs"),
            isSample = o.optBoolean("isSample", false),
          ),
        )
      }
      _recentDecks.value = list
    } catch (_: Throwable) {
    }
  }

  private fun saveRecentDeck(entry: RecentDeckEntry) {
    val updated =
      (listOf(entry) + _recentDecks.value.filterNot { it.uriString == entry.uriString }).take(6)
    _recentDecks.value = updated
    val arr = JSONArray()
    updated.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("fileName", item.fileName)
          put("uriString", item.uriString)
          put("slideCount", item.slideCount)
          put("fileSizeBytes", item.fileSizeBytes)
          put("lastOpenedMs", item.lastOpenedMs)
          put("isSample", item.isSample)
        },
      )
    }
    prefs.edit().putString("recent_decks", arr.toString()).apply()
  }
}
