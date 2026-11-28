package com.example

import com.example.model.ErrorCategory
import com.example.model.ErrorSeverity
import com.example.model.SlideDeck
import com.example.model.SystemErrorReport
import com.example.pptx.SamplePptxGenerator
import java.io.File
import java.util.zip.ZipFile
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun samplePptxGenerator_createsValidOoxmlZipArchive() {
    val tmpDir: File = createTempDirectory("slideguard_test").toFile()
    try {
      val pptx = SamplePptxGenerator.ensureSamplePptxFile(tmpDir)
      assertTrue(pptx.exists())
      assertTrue(pptx.length() > 1000L)

      ZipFile(pptx).use { zip ->
        assertNotNull(zip.getEntry("[Content_Types].xml"))
        assertNotNull(zip.getEntry("ppt/presentation.xml"))
        assertNotNull(zip.getEntry("ppt/slides/slide1.xml"))
        assertNotNull(zip.getEntry("ppt/slides/slide4.xml"))
        assertNotNull(zip.getEntry("ppt/notesSlides/notesSlide1.xml"))
      }
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun systemErrorReport_formatsCompleteCopyableNotification() {
    val report =
      SystemErrorReport(
        id = "ERR12345",
        timestampMs = 1_760_000_000_000L,
        severity = ErrorSeverity.FATAL,
        category = ErrorCategory.UNCAUGHT_CRASH,
        title = "Crash nghiêm trọng: OutOfMemoryError",
        summary = "Heap đạt giới hạn khi giải mã ảnh slide.",
        technicalDetails = "Heap=250MB/256MB",
        stackTrace = "java.lang.OutOfMemoryError at SlideRenderer.kt:280",
        deviceInfo = "Pixel Test | Android 15",
        memorySnapshot = "Heap 250MB/256MB",
        activeContext = "Đang trình chiếu Slide 2/4",
      )

    val text = report.toCopyableText()
    assertTrue(text.contains("ERR12345"))
    assertTrue(text.contains("NGHIÊM TRỌNG (FATAL)"))
    assertTrue(text.contains("OutOfMemoryError"))
    assertTrue(text.contains("Đang trình chiếu Slide 2/4"))
  }

  @Test
  fun slideDeck_calculatesWidescreenAspectRatio() {
    val deck =
      SlideDeck(
        id = "1",
        title = "Demo",
        fileName = "Demo.pptx",
        uriString = "sample://Demo.pptx",
        slideWidthEmu = 12192000L,
        slideHeightEmu = 6858000L,
        slides = emptyList(),
        loadedAtMs = 0L,
        fileSizeBytes = 100L,
      )
    assertEquals(16f / 9f, deck.aspectRatio, 0.01f)
  }
}
