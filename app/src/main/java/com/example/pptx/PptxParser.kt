package com.example.pptx

import android.util.Xml
import com.example.model.ErrorCategory
import com.example.model.ErrorSeverity
import com.example.model.PptxShapeType
import com.example.model.SlideBackground
import com.example.model.SlideDeck
import com.example.model.SlideElement
import com.example.model.SlidePage
import com.example.model.TableCellModel
import com.example.model.TextHorizontalAlign
import com.example.model.TextParagraph
import com.example.model.TextRun
import com.example.model.TextVerticalAlign
import com.example.monitor.SystemHealthMonitor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt
import org.xmlpull.v1.XmlPullParser

class PptxParser(private val monitor: SystemHealthMonitor) {

  sealed interface ParseResult {
    data class Success(val deck: SlideDeck) : ParseResult

    data class Failure(val userMessage: String, val errorId: String) : ParseResult
  }

  fun parseFromStream(
    inputStream: InputStream,
    fileName: String,
    uriString: String,
    fileSizeBytes: Long,
  ): ParseResult {
    val warnings = mutableListOf<String>()
    try {
      val rawBytes = readBoundedBytes(inputStream, MAX_FILE_BYTES)
      if (rawBytes.isEmpty()) {
        val report =
          monitor.reportError(
            severity = ErrorSeverity.CRITICAL,
            category = ErrorCategory.PPTX_PARSER_ERROR,
            title = "File PowerPoint rỗng ($fileName)",
            summary = "Không đọc được dữ liệu từ file đã chọn (0 bytes).",
            technicalDetails = "URI=$uriString, FileName=$fileName",
          )
        return ParseResult.Failure("File rỗng hoặc không có quyền đọc.", report.id)
      }

      // Check legacy OLE2 .ppt signature (D0 CF 11 E0 A1 B1 1A E1)
      if (isOle2LegacyPpt(rawBytes)) {
        val report =
          monitor.reportError(
            severity = ErrorSeverity.CRITICAL,
            category = ErrorCategory.PPTX_PARSER_ERROR,
            title = "Định dạng .ppt cũ không được hỗ trợ ($fileName)",
            summary =
              "File '$fileName' dùng định dạng nhị phân OLE2 (.ppt 97-2003). Hãy lưu lại thành .pptx (OOXML) để trình chiếu.",
            technicalDetails = "Header=D0 CF 11 E0 A1 B1 1A E1, Size=${rawBytes.size} bytes",
          )
        return ParseResult.Failure(
          "File đang ở định dạng .ppt cũ. Vui lòng dùng file .pptx.",
          report.id,
        )
      }

      // Verify ZIP PK signature
      if (rawBytes.size < 4 || rawBytes[0] != 0x50.toByte() || rawBytes[1] != 0x4B.toByte()) {
        val hexHeader = rawBytes.take(8).joinToString(" ") { "%02X".format(it) }
        val report =
          monitor.reportError(
            severity = ErrorSeverity.CRITICAL,
            category = ErrorCategory.PPTX_PARSER_ERROR,
            title = "File PowerPoint bị hỏng header ZIP ($fileName)",
            summary =
              "Cấu trúc file '$fileName' không phải chuẩn OOXML .pptx hợp lệ (sai chữ ký PK).",
            technicalDetails = "MagicBytes=[$hexHeader], Size=${rawBytes.size} bytes",
          )
        return ParseResult.Failure("File .pptx bị hỏng hoặc sai định dạng.", report.id)
      }

      val entries = unzipEntries(rawBytes, warnings)
      val presentationXml =
        entries["ppt/presentation.xml"]
          ?: run {
            val report =
              monitor.reportError(
                severity = ErrorSeverity.CRITICAL,
                category = ErrorCategory.PPTX_PARSER_ERROR,
                title = "Thiếu ppt/presentation.xml trong $fileName",
                summary =
                  "File ZIP không chứa cấu trúc PowerPoint hợp lệ (thiếu ppt/presentation.xml).",
                technicalDetails =
                  "EntriesFound=${entries.keys.take(15).joinToString(", ")}",
              )
            return ParseResult.Failure("File thiếu cấu trúc ppt/presentation.xml.", report.id)
          }

      val themeColors = parseThemeColors(entries)
      val presRels = parseRelationships(entries["ppt/_rels/presentation.xml.rels"])
      val presInfo = parsePresentation(presentationXml)

      val orderedSlidePaths =
        presInfo.slideRelIds.mapNotNull { relId ->
          val target = presRels[relId]?.target ?: return@mapNotNull null
          normalizePptPath("ppt/", target)
        }

      val fallbackSlidePaths =
        if (orderedSlidePaths.isEmpty()) {
          entries.keys
            .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            .sortedBy { extractSlideNumber(it) }
        } else {
          orderedSlidePaths
        }

      if (fallbackSlidePaths.isEmpty()) {
        val report =
          monitor.reportError(
            severity = ErrorSeverity.CRITICAL,
            category = ErrorCategory.PPTX_PARSER_ERROR,
            title = "Không tìm thấy slide nào trong $fileName",
            summary = "File PowerPoint không chứa bất kỳ slide nào hoặc XML danh sách slide bị lỗi.",
            technicalDetails = "RelIds=${presInfo.slideRelIds.size}",
          )
        return ParseResult.Failure("Không tìm thấy slide trong file PowerPoint.", report.id)
      }

      val slides =
        fallbackSlidePaths.mapIndexed { idx, slidePath ->
          val slideXml = entries[slidePath]
          if (slideXml == null) {
            warnings.add("Thiếu dữ liệu slide: $slidePath")
            SlidePage(
              index = idx + 1,
              title = "Slide ${idx + 1} (Thiếu dữ liệu)",
              background = SlideBackground.Solid(0xFFFFFFFF),
              elements = emptyList(),
            )
          } else {
            val relsPath = buildRelsPath(slidePath)
            val slideRels = parseRelationships(entries[relsPath])
            val notesText = loadNotesForSlide(slideRels, entries)
            val layoutBg = loadLayoutBackground(slideRels, entries, themeColors)
            parseSlide(
              index = idx + 1,
              slideXml = slideXml,
              slideRels = slideRels,
              entries = entries,
              themeColors = themeColors,
              slideWidthEmu = presInfo.slideWidthEmu,
              slideHeightEmu = presInfo.slideHeightEmu,
              fallbackBg = layoutBg,
              notes = notesText,
              warnings = warnings,
            )
          }
        }

      if (warnings.isNotEmpty()) {
        monitor.reportError(
          severity = ErrorSeverity.WARNING,
          category = ErrorCategory.PPTX_PARSER_ERROR,
          title = "Cảnh báo khi giải mã $fileName (${warnings.size} mục)",
          summary = warnings.first(),
          technicalDetails = warnings.joinToString("\n"),
        )
      }

      val deck =
        SlideDeck(
          id = UUID.randomUUID().toString(),
          title = fileName.substringBeforeLast('.').ifBlank { fileName },
          fileName = fileName,
          uriString = uriString,
          slideWidthEmu = presInfo.slideWidthEmu,
          slideHeightEmu = presInfo.slideHeightEmu,
          slides = slides,
          loadedAtMs = System.currentTimeMillis(),
          fileSizeBytes = if (fileSizeBytes > 0) fileSizeBytes else rawBytes.size.toLong(),
          parserWarnings = warnings,
        )
      return ParseResult.Success(deck)
    } catch (oom: OutOfMemoryError) {
      val report =
        monitor.reportThrowable(
          severity = ErrorSeverity.FATAL,
          category = ErrorCategory.MEMORY_PRESSURE,
          title = "Tràn bộ nhớ khi mở $fileName",
          summary = "File PowerPoint quá nặng vượt mức RAM cấp phát cho ứng dụng.",
          throwable = oom,
        )
      return ParseResult.Failure(
        "File quá nặng gây tràn bộ nhớ.",
        monitor.errors.value.firstOrNull()?.id ?: "OOM",
      )
    } catch (t: Throwable) {
      val report =
        monitor.reportError(
          severity = ErrorSeverity.CRITICAL,
          category = ErrorCategory.PPTX_PARSER_ERROR,
          title = "Lỗi nghiêm trọng khi đọc $fileName: ${t::class.java.simpleName}",
          summary = t.message ?: "Không thể giải mã cấu trúc XML/ZIP của PowerPoint.",
          technicalDetails = "File=$fileName, Size=$fileSizeBytes",
          stackTrace = t.stackTraceToString().take(5000),
        )
      return ParseResult.Failure("Lỗi đọc file: ${t.message ?: t::class.java.simpleName}", report.id)
    }
  }

  private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArray(16 * 1024)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
      val read = stream.read(buffer)
      if (read <= 0) break
      total += read
      if (total > maxBytes) {
        throw IllegalStateException("File PowerPoint vượt quá giới hạn an toàn (${maxBytes / (1024 * 1024)} MB).")
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }

  private fun isOle2LegacyPpt(bytes: ByteArray): Boolean {
    if (bytes.size < 8) return false
    val magic =
      byteArrayOf(
        0xD0.toByte(),
        0xCF.toByte(),
        0x11.toByte(),
        0xE0.toByte(),
        0xA1.toByte(),
        0xB1.toByte(),
        0x1A.toByte(),
        0xE1.toByte(),
      )
    for (i in magic.indices) {
      if (bytes[i] != magic[i]) return false
    }
    return true
  }

  private fun unzipEntries(
    rawBytes: ByteArray,
    warnings: MutableList<String>,
  ): Map<String, ByteArray> {
    val entries = LinkedHashMap<String, ByteArray>()
    var totalUncompressed = 0L
    ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val name = entry.name.trimStart('/').replace('\\', '/')
          val baos = ByteArrayOutputStream()
          val buf = ByteArray(8192)
          var entrySize = 0L
          while (true) {
            val n = zis.read(buf)
            if (n <= 0) break
            entrySize += n
            totalUncompressed += n
            if (totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
              throw IllegalStateException("Dung lượng giải nén vượt quá 150MB (nguy cơ Zip Bomb).")
            }
            if (entrySize <= MAX_SINGLE_ENTRY_BYTES) {
              baos.write(buf, 0, n)
            }
          }
          if (entrySize > MAX_SINGLE_ENTRY_BYTES) {
            warnings.add("Bỏ qua tài nguyên quá lớn: $name (${entrySize / (1024 * 1024)}MB)")
          } else {
            entries[name] = baos.toByteArray()
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }
    return entries
  }

  private data class PresentationInfo(
    val slideWidthEmu: Long,
    val slideHeightEmu: Long,
    val slideRelIds: List<String>,
  )

  private fun parsePresentation(xmlBytes: ByteArray): PresentationInfo {
    var width = 12192000L // default 16:9 widescreen
    var height = 6858000L
    val relIds = mutableListOf<String>()

    val parser = newPullParser(xmlBytes)
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "sldSz" -> {
            width = parser.getAttributeValue(null, "cx")?.toLongOrNull() ?: width
            height = parser.getAttributeValue(null, "cy")?.toLongOrNull() ?: height
          }
          "sldId" -> {
            val rId =
              parser.getAttributeValue(NS_REL, "id")
                ?: attrByLocalName(parser, "id")
            if (!rId.isNullOrBlank()) {
              relIds.add(rId)
            }
          }
        }
      }
      event = parser.next()
    }
    return PresentationInfo(width, height, relIds)
  }

  private data class RelEntry(val id: String, val type: String, val target: String)

  private fun parseRelationships(xmlBytes: ByteArray?): Map<String, RelEntry> {
    if (xmlBytes == null) return emptyMap()
    val map = LinkedHashMap<String, RelEntry>()
    try {
      val parser = newPullParser(xmlBytes)
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
          val id = parser.getAttributeValue(null, "Id") ?: ""
          val type = parser.getAttributeValue(null, "Type") ?: ""
          val target = parser.getAttributeValue(null, "Target") ?: ""
          if (id.isNotBlank()) {
            map[id] = RelEntry(id, type, target)
          }
        }
        event = parser.next()
      }
    } catch (_: Throwable) {
    }
    return map
  }

  private fun parseThemeColors(entries: Map<String, ByteArray>): Map<String, Long> {
    val colors = mutableMapOf(
      "dk1" to 0xFF000000L,
      "lt1" to 0xFFFFFFFFL,
      "dk2" to 0xFF1F2937L,
      "lt2" to 0xFFF3F4F6L,
      "tx1" to 0xFF000000L,
      "bg1" to 0xFFFFFFFFL,
      "tx2" to 0xFF1F2937L,
      "bg2" to 0xFFF3F4F6L,
      "accent1" to 0xFF2563EBL,
      "accent2" to 0xFFEA580CL,
      "accent3" to 0xFF64748BL,
      "accent4" to 0xFFD97706L,
      "accent5" to 0xFF0EA5E9L,
      "accent6" to 0xFF10B981L,
      "hlink" to 0xFF2563EBL,
    )
    val themeBytes =
      entries["ppt/theme/theme1.xml"]
        ?: entries.entries.firstOrNull { it.key.startsWith("ppt/theme/theme") }?.value
        ?: return colors

    try {
      val parser = newPullParser(themeBytes)
      var currentSlot: String? = null
      var inClrScheme = false
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = localName(parser.name)
            if (tag == "clrScheme") {
              inClrScheme = true
            } else if (inClrScheme && currentSlot == null && tag in THEME_SLOTS) {
              currentSlot = tag
            } else if (inClrScheme && currentSlot != null) {
              val hex =
                when (tag) {
                  "srgbClr" -> parser.getAttributeValue(null, "val")
                  "sysClr" ->
                    parser.getAttributeValue(null, "lastClr")
                      ?: parser.getAttributeValue(null, "val")
                  else -> null
                }
              val argb = parseHexColor(hex)
              if (argb != null) {
                colors[currentSlot] = argb
              }
            }
          }
          XmlPullParser.END_TAG -> {
            val tag = localName(parser.name)
            if (tag == "clrScheme") {
              inClrScheme = false
            } else if (tag == currentSlot) {
              currentSlot = null
            }
          }
        }
        event = parser.next()
      }
      colors["tx1"] = colors["dk1"] ?: 0xFF000000L
      colors["bg1"] = colors["lt1"] ?: 0xFFFFFFFFL
      colors["tx2"] = colors["dk2"] ?: 0xFF1F2937L
      colors["bg2"] = colors["lt2"] ?: 0xFFF3F4F6L
    } catch (_: Throwable) {
    }
    return colors
  }

  private fun loadNotesForSlide(
    slideRels: Map<String, RelEntry>,
    entries: Map<String, ByteArray>,
  ): String {
    val notesRel =
      slideRels.values.firstOrNull { it.type.endsWith("/notesSlide") || it.target.contains("notesSlide") }
        ?: return ""
    val notesPath = normalizePptPath("ppt/slides/", notesRel.target)
    val notesBytes = entries[notesPath] ?: return ""
    val lines = mutableListOf<String>()
    try {
      val parser = newPullParser(notesBytes)
      val currentPara = StringBuilder()
      var inText = false
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = localName(parser.name)
            if (tag == "t") inText = true
          }
          XmlPullParser.TEXT -> {
            if (inText) currentPara.append(parser.text)
          }
          XmlPullParser.END_TAG -> {
            val tag = localName(parser.name)
            if (tag == "t") inText = false
            if (tag == "p") {
              val s = currentPara.toString().trim()
              if (s.isNotEmpty() && s.toIntOrNull() == null) {
                lines.add(s)
              }
              currentPara.clear()
            }
          }
        }
        event = parser.next()
      }
    } catch (_: Throwable) {
    }
    return lines.joinToString("\n")
  }

  private fun loadLayoutBackground(
    slideRels: Map<String, RelEntry>,
    entries: Map<String, ByteArray>,
    themeColors: Map<String, Long>,
  ): SlideBackground {
    val layoutRel =
      slideRels.values.firstOrNull { it.type.endsWith("/slideLayout") || it.target.contains("slideLayout") }
        ?: return SlideBackground.Solid(0xFFFFFFFFL)
    val layoutPath = normalizePptPath("ppt/slides/", layoutRel.target)
    val layoutBytes = entries[layoutPath] ?: return SlideBackground.Solid(0xFFFFFFFFL)
    val layoutRels = parseRelationships(entries[buildRelsPath(layoutPath)])
    return extractBackgroundFromSlideXml(layoutBytes, layoutRels, entries, themeColors, "ppt/slideLayouts/")
      ?: SlideBackground.Solid(0xFFFFFFFFL)
  }

  private fun extractBackgroundFromSlideXml(
    xmlBytes: ByteArray,
    rels: Map<String, RelEntry>,
    entries: Map<String, ByteArray>,
    themeColors: Map<String, Long>,
    baseDir: String,
  ): SlideBackground? {
    try {
      val parser = newPullParser(xmlBytes)
      var inBg = false
      var inGrad = false
      val gradColors = mutableListOf<Long>()
      var gradAngle = 90f
      var solidColor: Long? = null
      var bgImageBytes: ByteArray? = null
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = localName(parser.name)
            if (tag == "bg") {
              inBg = true
            } else if (inBg) {
              when (tag) {
                "gradFill" -> inGrad = true
                "lin" -> {
                  val ang = parser.getAttributeValue(null, "ang")?.toLongOrNull()
                  if (ang != null) gradAngle = ang / 60000f
                }
                "blip" -> {
                  val rId =
                    parser.getAttributeValue(NS_REL, "embed") ?: attrByLocalName(parser, "embed")
                  if (rId != null) {
                    val target = rels[rId]?.target
                    if (target != null) {
                      bgImageBytes = entries[normalizePptPath(baseDir, target)]
                    }
                  }
                }
                "srgbClr", "schemeClr" -> {
                  val parsed = readColorElement(parser, themeColors)
                  if (parsed != null) {
                    if (inGrad) gradColors.add(parsed) else if (solidColor == null) solidColor = parsed
                  }
                }
              }
            }
          }
          XmlPullParser.END_TAG -> {
            val tag = localName(parser.name)
            if (tag == "gradFill") inGrad = false
            if (tag == "bg") break
          }
        }
        event = parser.next()
      }
      if (bgImageBytes != null) return SlideBackground.Image(bgImageBytes)
      if (gradColors.size >= 2) {
        return SlideBackground.Gradient(gradColors.first(), gradColors.last(), gradAngle)
      }
      if (solidColor != null) return SlideBackground.Solid(solidColor)
    } catch (_: Throwable) {
    }
    return null
  }

  private fun parseSlide(
    index: Int,
    slideXml: ByteArray,
    slideRels: Map<String, RelEntry>,
    entries: Map<String, ByteArray>,
    themeColors: Map<String, Long>,
    slideWidthEmu: Long,
    slideHeightEmu: Long,
    fallbackBg: SlideBackground,
    notes: String,
    warnings: MutableList<String>,
  ): SlidePage {
    val bg =
      extractBackgroundFromSlideXml(slideXml, slideRels, entries, themeColors, "ppt/slides/")
        ?: fallbackBg
    val elements = mutableListOf<SlideElement>()

    try {
      val parser = newPullParser(slideXml)
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          when (localName(parser.name)) {
            "spTree" -> {
              parseShapeTree(
                parser = parser,
                slideRels = slideRels,
                entries = entries,
                themeColors = themeColors,
                slideW = slideWidthEmu.toDouble(),
                slideH = slideHeightEmu.toDouble(),
                offsetXRatio = 0f,
                offsetYRatio = 0f,
                scaleX = 1f,
                scaleY = 1f,
                outElements = elements,
                warnings = warnings,
              )
              break
            }
          }
        }
        event = parser.next()
      }
    } catch (t: Throwable) {
      warnings.add("Slide $index XML warning: ${t.message}")
    }

    val inferredTitle =
      elements
        .filterIsInstance<SlideElement.ShapeElement>()
        .flatMap { it.paragraphs }
        .map { p -> p.runs.joinToString("") { it.text }.trim() }
        .firstOrNull { it.isNotBlank() }
        ?.take(60)
        ?: "Slide $index"

    return SlidePage(
      index = index,
      title = inferredTitle,
      background = bg,
      elements = elements,
      notes = notes,
    )
  }

  private fun parseShapeTree(
    parser: XmlPullParser,
    slideRels: Map<String, RelEntry>,
    entries: Map<String, ByteArray>,
    themeColors: Map<String, Long>,
    slideW: Double,
    slideH: Double,
    offsetXRatio: Float,
    offsetYRatio: Float,
    scaleX: Float,
    scaleY: Float,
    outElements: MutableList<SlideElement>,
    warnings: MutableList<String>,
  ) {
    val startDepth = parser.depth
    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.END_TAG && parser.depth == startDepth && localName(parser.name) == "spTree") {
        return
      }
      if (event == XmlPullParser.END_TAG && parser.depth == startDepth && localName(parser.name) == "grpSp") {
        return
      }
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "sp" -> {
            parseShapeElement(
              parser = parser,
              themeColors = themeColors,
              slideW = slideW,
              slideH = slideH,
              offsetXRatio = offsetXRatio,
              offsetYRatio = offsetYRatio,
              scaleX = scaleX,
              scaleY = scaleY,
            )?.let { outElements.add(it) }
          }
          "pic" -> {
            parsePictureElement(
              parser = parser,
              slideRels = slideRels,
              entries = entries,
              slideW = slideW,
              slideH = slideH,
              offsetXRatio = offsetXRatio,
              offsetYRatio = offsetYRatio,
              scaleX = scaleX,
              scaleY = scaleY,
              warnings = warnings,
            )?.let { outElements.add(it) }
          }
          "graphicFrame" -> {
            parseTableFrame(
              parser = parser,
              themeColors = themeColors,
              slideW = slideW,
              slideH = slideH,
              offsetXRatio = offsetXRatio,
              offsetYRatio = offsetYRatio,
              scaleX = scaleX,
              scaleY = scaleY,
            )?.let { outElements.add(it) }
          }
          "grpSp" -> {
            parseGroupShape(
              parser = parser,
              slideRels = slideRels,
              entries = entries,
              themeColors = themeColors,
              slideW = slideW,
              slideH = slideH,
              parentOffsetX = offsetXRatio,
              parentOffsetY = offsetYRatio,
              parentScaleX = scaleX,
              parentScaleY = scaleY,
              outElements = outElements,
              warnings = warnings,
            )
          }
        }
      }
      event = parser.next()
    }
  }

  private fun parseGroupShape(
    parser: XmlPullParser,
    slideRels: Map<String, RelEntry>,
    entries: Map<String, ByteArray>,
    themeColors: Map<String, Long>,
    slideW: Double,
    slideH: Double,
    parentOffsetX: Float,
    parentOffsetY: Float,
    parentScaleX: Float,
    parentScaleY: Float,
    outElements: MutableList<SlideElement>,
    warnings: MutableList<String>,
  ) {
    val grpDepth = parser.depth
    var x = 0.0
    var y = 0.0
    var cx = slideW
    var cy = slideH
    var chX = 0.0
    var chY = 0.0
    var chCx = slideW
    var chCy = slideH
    var inGrpSpPr = false

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.END_TAG && parser.depth == grpDepth && localName(parser.name) == "grpSp") {
        return
      }
      if (event == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "grpSpPr" -> inGrpSpPr = true
          "off" -> if (inGrpSpPr) {
            x = parser.getAttributeValue(null, "x")?.toDoubleOrNull() ?: x
            y = parser.getAttributeValue(null, "y")?.toDoubleOrNull() ?: y
          }
          "ext" -> if (inGrpSpPr) {
            cx = parser.getAttributeValue(null, "cx")?.toDoubleOrNull() ?: cx
            cy = parser.getAttributeValue(null, "cy")?.toDoubleOrNull() ?: cy
          }
          "chOff" -> if (inGrpSpPr) {
            chX = parser.getAttributeValue(null, "x")?.toDoubleOrNull() ?: chX
            chY = parser.getAttributeValue(null, "y")?.toDoubleOrNull() ?: chY
          }
          "chExt" -> if (inGrpSpPr) {
            chCx = parser.getAttributeValue(null, "cx")?.toDoubleOrNull() ?: chCx
            chCy = parser.getAttributeValue(null, "cy")?.toDoubleOrNull() ?: chCy
          }
          "sp", "pic", "graphicFrame", "grpSp" -> {
            val sx = if (chCx > 0) ((cx / chCx) * parentScaleX).toFloat() else parentScaleX
            val sy = if (chCy > 0) ((cy / chCy) * parentScaleY).toFloat() else parentScaleY
            val ox = parentOffsetX + ((x - chX * (cx / chCx.coerceAtLeast(1.0))) / slideW).toFloat() * parentScaleX
            val oy = parentOffsetY + ((y - chY * (cy / chCy.coerceAtLeast(1.0))) / slideH).toFloat() * parentScaleY
            when (localName(parser.name)) {
              "sp" -> parseShapeElement(parser, themeColors, slideW, slideH, ox, oy, sx, sy)?.let { outElements.add(it) }
              "pic" -> parsePictureElement(parser, slideRels, entries, slideW, slideH, ox, oy, sx, sy, warnings)?.let { outElements.add(it) }
              "graphicFrame" -> parseTableFrame(parser, themeColors, slideW, slideH, ox, oy, sx, sy)?.let { outElements.add(it) }
              "grpSp" -> parseGroupShape(parser, slideRels, entries, themeColors, slideW, slideH, ox, oy, sx, sy, outElements, warnings)
            }
          }
        }
      } else if (event == XmlPullParser.END_TAG && localName(parser.name) == "grpSpPr") {
        inGrpSpPr = false
      }
      event = parser.next()
    }
  }

  private fun parseShapeElement(
    parser: XmlPullParser,
    themeColors: Map<String, Long>,
    slideW: Double,
    slideH: Double,
    offsetXRatio: Float,
    offsetYRatio: Float,
    scaleX: Float,
    scaleY: Float,
  ): SlideElement.ShapeElement? {
    val startDepth = parser.depth
    var x = 0.0
    var y = 0.0
    var cx = 0.0
    var cy = 0.0
    var rotDeg = 0f
    var shapeType = PptxShapeType.TEXT_BOX
    var fillColor: Long? = null
    var strokeColor: Long? = null
    var strokeWidthPt = 1f
    var verticalAlign = TextVerticalAlign.TOP
    val paragraphs = mutableListOf<TextParagraph>()

    var inSpPr = false
    var inLine = false
    var inNoFill = false
    var inTxBody = false
    var inBodyPr = false
    var inPara = false
    var inParaPr = false
    var inRun = false
    var inRunPr = false
    var inText = false

    var curParaAlign = TextHorizontalAlign.LEFT
    var curParaLevel = 0
    var curBulletChar: String? = null
    var defFontSize = 18f
    var defColor: Long? = null
    var defBold = false
    var defItalic = false

    var curRuns = mutableListOf<TextRun>()
    var curRunFontSize = 18f
    var curRunColor: Long? = null
    var curRunBold = false
    var curRunItalic = false
    var curRunUnderline = false
    val curRunText = StringBuilder()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.END_TAG && parser.depth == startDepth && localName(parser.name) == "sp") {
        break
      }
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localName(parser.name)
          when {
            tag == "spPr" -> inSpPr = true
            tag == "txBody" -> inTxBody = true
            inSpPr -> {
              when (tag) {
                "xfrm" -> {
                  rotDeg = (parser.getAttributeValue(null, "rot")?.toLongOrNull() ?: 0L) / 60000f
                }
                "off" -> {
                  x = parser.getAttributeValue(null, "x")?.toDoubleOrNull() ?: x
                  y = parser.getAttributeValue(null, "y")?.toDoubleOrNull() ?: y
                }
                "ext" -> {
                  cx = parser.getAttributeValue(null, "cx")?.toDoubleOrNull() ?: cx
                  cy = parser.getAttributeValue(null, "cy")?.toDoubleOrNull() ?: cy
                }
                "prstGeom" -> {
                  shapeType =
                    when (parser.getAttributeValue(null, "prst")) {
                      "roundRect" -> PptxShapeType.ROUNDED_RECTANGLE
                      "ellipse" -> PptxShapeType.ELLIPSE
                      "triangle" -> PptxShapeType.TRIANGLE
                      "rightArrow" -> PptxShapeType.RIGHT_ARROW
                      "rect" -> PptxShapeType.RECTANGLE
                      else -> PptxShapeType.RECTANGLE
                    }
                }
                "ln" -> {
                  inLine = true
                  val wEmu = parser.getAttributeValue(null, "w")?.toLongOrNull()
                  if (wEmu != null) strokeWidthPt = (wEmu / 12700f).coerceIn(0.5f, 8f)
                }
                "noFill" -> {
                  if (!inLine) fillColor = null else strokeColor = null
                  inNoFill = true
                }
                "solidFill" -> inNoFill = false
                "srgbClr", "schemeClr" -> {
                  if (!inNoFill) {
                    val col = readColorElement(parser, themeColors)
                    if (col != null) {
                      if (inLine) {
                        if (strokeColor == null) strokeColor = col
                      } else if (fillColor == null) {
                        fillColor = col
                      }
                    }
                  }
                }
              }
            }
            inTxBody -> {
              when (tag) {
                "bodyPr" -> {
                  inBodyPr = true
                  verticalAlign =
                    when (parser.getAttributeValue(null, "anchor")) {
                      "ctr" -> TextVerticalAlign.MIDDLE
                      "b" -> TextVerticalAlign.BOTTOM
                      else -> TextVerticalAlign.TOP
                    }
                }
                "p" -> {
                  inPara = true
                  curRuns = mutableListOf()
                  curParaAlign = TextHorizontalAlign.LEFT
                  curParaLevel = 0
                  curBulletChar = null
                  defFontSize = 18f
                  defColor = null
                  defBold = false
                  defItalic = false
                }
                "pPr" -> {
                  inParaPr = true
                  curParaAlign =
                    when (parser.getAttributeValue(null, "algn")) {
                      "ctr" -> TextHorizontalAlign.CENTER
                      "r" -> TextHorizontalAlign.RIGHT
                      "just" -> TextHorizontalAlign.JUSTIFY
                      else -> TextHorizontalAlign.LEFT
                    }
                  curParaLevel = parser.getAttributeValue(null, "lvl")?.toIntOrNull() ?: 0
                }
                "buChar" -> if (inParaPr) {
                  curBulletChar = parser.getAttributeValue(null, "char") ?: "•"
                }
                "buAutoNum" -> if (inParaPr) {
                  curBulletChar = "${paragraphs.size + 1}."
                }
                "buNone" -> if (inParaPr) {
                  curBulletChar = null
                }
                "defRPr" -> {
                  defFontSize =
                    (parser.getAttributeValue(null, "sz")?.toFloatOrNull()?.div(100f)) ?: defFontSize
                  defBold = parser.getAttributeValue(null, "b") == "1" || defBold
                  defItalic = parser.getAttributeValue(null, "i") == "1" || defItalic
                }
                "r", "fld" -> {
                  inRun = true
                  curRunFontSize = defFontSize
                  curRunColor = defColor
                  curRunBold = defBold
                  curRunItalic = defItalic
                  curRunUnderline = false
                  curRunText.clear()
                }
                "rPr" -> if (inRun) {
                  inRunPr = true
                  curRunFontSize =
                    (parser.getAttributeValue(null, "sz")?.toFloatOrNull()?.div(100f))
                      ?: curRunFontSize
                  parser.getAttributeValue(null, "b")?.let { curRunBold = it == "1" }
                  parser.getAttributeValue(null, "i")?.let { curRunItalic = it == "1" }
                  parser.getAttributeValue(null, "u")?.let { curRunUnderline = it != "none" }
                }
                "srgbClr", "schemeClr" -> {
                  val col = readColorElement(parser, themeColors)
                  if (col != null) {
                    if (inRunPr) curRunColor = col
                    else if (inParaPr) defColor = col
                  }
                }
                "t" -> if (inRun) inText = true
                "br" -> if (inPara) curRuns.add(TextRun("\n", curRunFontSize, curRunColor))
              }
            }
          }
        }
        XmlPullParser.TEXT -> {
          if (inText) {
            curRunText.append(parser.text)
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localName(parser.name)
          when (tag) {
            "spPr" -> inSpPr = false
            "ln" -> {
              inLine = false
              inNoFill = false
            }
            "solidFill" -> inNoFill = false
            "txBody" -> inTxBody = false
            "bodyPr" -> inBodyPr = false
            "pPr" -> inParaPr = false
            "rPr" -> inRunPr = false
            "t" -> inText = false
            "r", "fld" -> {
              val txt = curRunText.toString()
              if (txt.isNotEmpty()) {
                curRuns.add(
                  TextRun(
                    text = txt,
                    fontSizePt = curRunFontSize,
                    colorArgb = curRunColor,
                    bold = curRunBold,
                    italic = curRunItalic,
                    underline = curRunUnderline,
                  ),
                )
              }
              inRun = false
            }
            "p" -> {
              if (curRuns.isNotEmpty()) {
                paragraphs.add(
                  TextParagraph(
                    runs = curRuns.toList(),
                    align = curParaAlign,
                    bulletChar = curBulletChar,
                    level = curParaLevel,
                  ),
                )
              }
              inPara = false
            }
          }
        }
      }
      event = parser.next()
    }

    if (cx <= 0.0 || cy <= 0.0) return null
    if (fillColor == null && strokeColor == null && paragraphs.isEmpty()) return null

    return SlideElement.ShapeElement(
      id = UUID.randomUUID().toString(),
      xRatio = offsetXRatio + ((x / slideW).toFloat() * scaleX),
      yRatio = offsetYRatio + ((y / slideH).toFloat() * scaleY),
      wRatio = ((cx / slideW).toFloat() * scaleX).coerceIn(0.01f, 1.5f),
      hRatio = ((cy / slideH).toFloat() * scaleY).coerceIn(0.01f, 1.5f),
      rotationDeg = rotDeg,
      shapeType = shapeType,
      fillColorArgb = fillColor,
      strokeColorArgb = strokeColor,
      strokeWidthPt = strokeWidthPt,
      paragraphs = paragraphs,
      verticalAlign = verticalAlign,
    )
  }

  private fun parsePictureElement(
    parser: XmlPullParser,
    slideRels: Map<String, RelEntry>,
    entries: Map<String, ByteArray>,
    slideW: Double,
    slideH: Double,
    offsetXRatio: Float,
    offsetYRatio: Float,
    scaleX: Float,
    scaleY: Float,
    warnings: MutableList<String>,
  ): SlideElement.ImageElement? {
    val startDepth = parser.depth
    var x = 0.0
    var y = 0.0
    var cx = 0.0
    var cy = 0.0
    var rotDeg = 0f
    var embedRelId: String? = null
    var descr = "Slide image"
    var inSpPr = false

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.END_TAG && parser.depth == startDepth && localName(parser.name) == "pic") {
        break
      }
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localName(parser.name)
          when (tag) {
            "cNvPr" -> descr = parser.getAttributeValue(null, "descr") ?: descr
            "blip" ->
              embedRelId =
                parser.getAttributeValue(NS_REL, "embed") ?: attrByLocalName(parser, "embed")
            "spPr" -> inSpPr = true
            "xfrm" -> if (inSpPr) {
              rotDeg = (parser.getAttributeValue(null, "rot")?.toLongOrNull() ?: 0L) / 60000f
            }
            "off" -> if (inSpPr) {
              x = parser.getAttributeValue(null, "x")?.toDoubleOrNull() ?: x
              y = parser.getAttributeValue(null, "y")?.toDoubleOrNull() ?: y
            }
            "ext" -> if (inSpPr) {
              cx = parser.getAttributeValue(null, "cx")?.toDoubleOrNull() ?: cx
              cy = parser.getAttributeValue(null, "cy")?.toDoubleOrNull() ?: cy
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (localName(parser.name) == "spPr") inSpPr = false
        }
      }
      event = parser.next()
    }

    val relId = embedRelId ?: return null
    val target = slideRels[relId]?.target
    if (target == null) {
      warnings.add("Không tìm thấy đường dẫn ảnh cho $relId")
      return null
    }
    val mediaPath = normalizePptPath("ppt/slides/", target)
    val bytes = entries[mediaPath]
    if (bytes == null) {
      warnings.add("Thiếu tệp ảnh nhúng: $mediaPath")
      return null
    }
    if (cx <= 0.0 || cy <= 0.0) return null

    return SlideElement.ImageElement(
      id = UUID.randomUUID().toString(),
      xRatio = offsetXRatio + ((x / slideW).toFloat() * scaleX),
      yRatio = offsetYRatio + ((y / slideH).toFloat() * scaleY),
      wRatio = ((cx / slideW).toFloat() * scaleX).coerceIn(0.01f, 1.5f),
      hRatio = ((cy / slideH).toFloat() * scaleY).coerceIn(0.01f, 1.5f),
      rotationDeg = rotDeg,
      imageBytes = bytes,
      contentDescription = descr,
    )
  }

  private fun parseTableFrame(
    parser: XmlPullParser,
    themeColors: Map<String, Long>,
    slideW: Double,
    slideH: Double,
    offsetXRatio: Float,
    offsetYRatio: Float,
    scaleX: Float,
    scaleY: Float,
  ): SlideElement.TableElement? {
    val startDepth = parser.depth
    var x = 0.0
    var y = 0.0
    var cx = 0.0
    var cy = 0.0
    var inXfrm = false
    var inTbl = false
    val rows = mutableListOf<List<TableCellModel>>()
    var curRow = mutableListOf<TableCellModel>()
    var curCellParas = mutableListOf<TextParagraph>()
    var curCellFill: Long? = null
    var inCellPr = false
    var inPara = false
    var inRun = false
    var inRunPr = false
    var inText = false
    var curRunSz = 14f
    var curRunCol: Long? = null
    var curRunBold = false
    val curRunTxt = StringBuilder()
    var curRuns = mutableListOf<TextRun>()

    var event = parser.next()
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.END_TAG &&
        parser.depth == startDepth &&
        localName(parser.name) == "graphicFrame"
      ) {
        break
      }
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localName(parser.name)
          when (tag) {
            "xfrm" -> inXfrm = true
            "off" -> if (inXfrm) {
              x = parser.getAttributeValue(null, "x")?.toDoubleOrNull() ?: x
              y = parser.getAttributeValue(null, "y")?.toDoubleOrNull() ?: y
            }
            "ext" -> if (inXfrm) {
              cx = parser.getAttributeValue(null, "cx")?.toDoubleOrNull() ?: cx
              cy = parser.getAttributeValue(null, "cy")?.toDoubleOrNull() ?: cy
            }
            "tbl" -> inTbl = true
            "tr" -> if (inTbl) curRow = mutableListOf()
            "tc" -> if (inTbl) {
              curCellParas = mutableListOf()
              curCellFill = null
            }
            "tcPr" -> if (inTbl) inCellPr = true
            "p" -> if (inTbl) {
              inPara = true
              curRuns = mutableListOf()
            }
            "r" -> if (inPara) {
              inRun = true
              curRunSz = 14f
              curRunCol = null
              curRunBold = false
              curRunTxt.clear()
            }
            "rPr" -> if (inRun) {
              inRunPr = true
              curRunSz =
                (parser.getAttributeValue(null, "sz")?.toFloatOrNull()?.div(100f)) ?: curRunSz
              curRunBold = parser.getAttributeValue(null, "b") == "1"
            }
            "t" -> if (inRun) inText = true
            "srgbClr", "schemeClr" -> {
              val col = readColorElement(parser, themeColors)
              if (col != null) {
                if (inRunPr) curRunCol = col else if (inCellPr && curCellFill == null) curCellFill = col
              }
            }
          }
        }
        XmlPullParser.TEXT -> if (inText) curRunTxt.append(parser.text)
        XmlPullParser.END_TAG -> {
          val tag = localName(parser.name)
          when (tag) {
            "xfrm" -> inXfrm = false
            "tcPr" -> inCellPr = false
            "rPr" -> inRunPr = false
            "t" -> inText = false
            "r" -> {
              val s = curRunTxt.toString()
              if (s.isNotEmpty()) {
                curRuns.add(TextRun(s, curRunSz, curRunCol, bold = curRunBold))
              }
              inRun = false
            }
            "p" -> {
              if (curRuns.isNotEmpty()) {
                curCellParas.add(TextParagraph(curRuns.toList()))
              }
              inPara = false
            }
            "tc" -> curRow.add(TableCellModel(curCellParas.toList(), curCellFill))
            "tr" -> if (curRow.isNotEmpty()) rows.add(curRow.toList())
            "tbl" -> inTbl = false
          }
        }
      }
      event = parser.next()
    }

    if (rows.isEmpty() || cx <= 0.0 || cy <= 0.0) return null
    return SlideElement.TableElement(
      id = UUID.randomUUID().toString(),
      xRatio = offsetXRatio + ((x / slideW).toFloat() * scaleX),
      yRatio = offsetYRatio + ((y / slideH).toFloat() * scaleY),
      wRatio = ((cx / slideW).toFloat() * scaleX).coerceIn(0.05f, 1.2f),
      hRatio = ((cy / slideH).toFloat() * scaleY).coerceIn(0.05f, 1.2f),
      rows = rows,
    )
  }

  private fun readColorElement(
    parser: XmlPullParser,
    themeColors: Map<String, Long>,
  ): Long? {
    val tag = localName(parser.name)
    val base =
      when (tag) {
        "srgbClr" -> parseHexColor(parser.getAttributeValue(null, "val"))
        "schemeClr" -> {
          val key = parser.getAttributeValue(null, "val")
          themeColors[key]
        }
        else -> null
      } ?: return null

    // Read immediate child lumMod / lumOff / alpha if present without over-consuming parent
    val clrDepth = parser.depth
    var lumMod = 1.0f
    var lumOff = 0.0f
    var alpha = 1.0f

    var ev = parser.next()
    while (ev != XmlPullParser.END_DOCUMENT) {
      if (ev == XmlPullParser.END_TAG && parser.depth == clrDepth) break
      if (ev == XmlPullParser.START_TAG) {
        when (localName(parser.name)) {
          "lumMod" ->
            lumMod = (parser.getAttributeValue(null, "val")?.toFloatOrNull() ?: 100000f) / 100000f
          "lumOff" ->
            lumOff = (parser.getAttributeValue(null, "val")?.toFloatOrNull() ?: 0f) / 100000f
          "alpha" ->
            alpha = (parser.getAttributeValue(null, "val")?.toFloatOrNull() ?: 100000f) / 100000f
        }
      }
      ev = parser.next()
    }
    return applyColorMods(base, lumMod, lumOff, alpha)
  }

  private fun applyColorMods(argb: Long, lumMod: Float, lumOff: Float, alpha: Float): Long {
    val a = ((argb shr 24) and 0xFF).toInt()
    val r = ((argb shr 16) and 0xFF).toInt()
    val g = ((argb shr 8) and 0xFF).toInt()
    val b = (argb and 0xFF).toInt()

    val newA = (a * alpha).roundToInt().coerceIn(0, 255)
    val newR = ((r * lumMod) + (255f * lumOff)).roundToInt().coerceIn(0, 255)
    val newG = ((g * lumMod) + (255f * lumOff)).roundToInt().coerceIn(0, 255)
    val newB = ((b * lumMod) + (255f * lumOff)).roundToInt().coerceIn(0, 255)
    return (newA.toLong() shl 24) or
      (newR.toLong() shl 16) or
      (newG.toLong() shl 8) or
      newB.toLong()
  }

  private fun parseHexColor(hex: String?): Long? {
    if (hex.isNullOrBlank()) return null
    val clean = hex.trim().removePrefix("#")
    return when (clean.length) {
      6 -> clean.toLongOrNull(16)?.or(0xFF000000L)
      8 -> clean.toLongOrNull(16)
      else -> null
    }
  }

  private fun newPullParser(bytes: ByteArray): XmlPullParser {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
    return parser
  }

  private fun localName(raw: String?): String = raw?.substringAfter(':') ?: ""

  private fun attrByLocalName(parser: XmlPullParser, local: String): String? {
    for (i in 0 until parser.attributeCount) {
      if (localName(parser.getAttributeName(i)) == local) {
        return parser.getAttributeValue(i)
      }
    }
    return null
  }

  private fun normalizePptPath(baseDir: String, target: String): String {
    val cleanTarget = target.replace('\\', '/')
    if (cleanTarget.startsWith("/")) return cleanTarget.trimStart('/')
    val parts = (baseDir.trimEnd('/') + "/" + cleanTarget).split("/").filter { it.isNotEmpty() }
    val stack = ArrayDeque<String>()
    for (p in parts) {
      when (p) {
        "." -> Unit
        ".." -> if (stack.isNotEmpty()) stack.removeLast()
        else -> stack.addLast(p)
      }
    }
    return stack.joinToString("/")
  }

  private fun buildRelsPath(partPath: String): String {
    val slash = partPath.lastIndexOf('/')
    return if (slash < 0) {
      "_rels/$partPath.rels"
    } else {
      val dir = partPath.substring(0, slash)
      val file = partPath.substring(slash + 1)
      "$dir/_rels/$file.rels"
    }
  }

  private fun extractSlideNumber(path: String): Int {
    val digits = path.substringAfterLast("slide").substringBefore(".xml").toIntOrNull()
    return digits ?: Int.MAX_VALUE
  }

  companion object {
    private const val NS_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val MAX_FILE_BYTES = 64 * 1024 * 1024
    private const val MAX_SINGLE_ENTRY_BYTES = 24 * 1024 * 1024
    private const val MAX_UNCOMPRESSED_BYTES = 150L * 1024L * 1024L
    private val THEME_SLOTS =
      setOf("dk1", "lt1", "dk2", "lt2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")
  }
}
