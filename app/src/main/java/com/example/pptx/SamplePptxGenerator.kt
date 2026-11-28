package com.example.pptx

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a genuine, standards-compliant OOXML .pptx file on disk in cacheDir
 * so users can immediately run and verify the real ZIP/XML PowerPoint slideshow pipeline.
 */
object SamplePptxGenerator {

  fun ensureSamplePptxFile(context: Context): File = ensureSamplePptxFile(context.cacheDir)

  fun ensureSamplePptxFile(cacheDir: File): File {
    val outFile = File(cacheDir, "SlideGuard_Demo.pptx")
    ZipOutputStream(FileOutputStream(outFile)).use { zos ->
      writeEntry(zos, "[Content_Types].xml", contentTypesXml())
      writeEntry(zos, "_rels/.rels", rootRelsXml())
      writeEntry(zos, "ppt/presentation.xml", presentationXml())
      writeEntry(zos, "ppt/_rels/presentation.xml.rels", presentationRelsXml())
      writeEntry(zos, "ppt/theme/theme1.xml", themeXml())
      writeEntry(zos, "ppt/slides/slide1.xml", slide1Xml())
      writeEntry(zos, "ppt/slides/slide2.xml", slide2Xml())
      writeEntry(zos, "ppt/slides/slide3.xml", slide3Xml())
      writeEntry(zos, "ppt/slides/slide4.xml", slide4Xml())
      writeEntry(zos, "ppt/notesSlides/notesSlide1.xml", notesXml("Chào mừng bạn đến với SlideGuard. Đây là file .pptx thật được giải mã trực tiếp bằng OOXML parser."))
      writeEntry(zos, "ppt/notesSlides/notesSlide2.xml", notesXml("Slide này minh họa bố cục nhiều thẻ, biểu tượng hình học và danh sách đầu dòng."))
      writeEntry(zos, "ppt/slides/_rels/slide1.xml.rels", slideNotesRelXml(1))
      writeEntry(zos, "ppt/slides/_rels/slide2.xml.rels", slideNotesRelXml(2))
    }
    return outFile
  }

  private fun writeEntry(zos: ZipOutputStream, name: String, content: String) {
    zos.putNextEntry(ZipEntry(name))
    zos.write(content.toByteArray(Charsets.UTF_8))
    zos.closeEntry()
  }

  private fun contentTypesXml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
      <Default Extension="xml" ContentType="application/xml"/>
      <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
      <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
      <Override PartName="/ppt/slides/slide1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>
      <Override PartName="/ppt/slides/slide2.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>
      <Override PartName="/ppt/slides/slide3.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>
      <Override PartName="/ppt/slides/slide4.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>
    </Types>
  """.trimIndent()

  private fun rootRelsXml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
    </Relationships>
  """.trimIndent()

  private fun presentationXml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
      <p:sldIdLst>
        <p:sldId id="256" r:id="rId1"/>
        <p:sldId id="257" r:id="rId2"/>
        <p:sldId id="258" r:id="rId3"/>
        <p:sldId id="259" r:id="rId4"/>
      </p:sldIdLst>
      <p:sldSz cx="12192000" cy="6858000"/>
    </p:presentation>
  """.trimIndent()

  private fun presentationRelsXml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/>
      <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide2.xml"/>
      <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide3.xml"/>
      <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide4.xml"/>
      <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>
    </Relationships>
  """.trimIndent()

  private fun slideNotesRelXml(n: Int) = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/notesSlide" Target="../notesSlides/notesSlide$n.xml"/>
    </Relationships>
  """.trimIndent()

  private fun themeXml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="SlideGuard">
      <a:themeElements>
        <a:clrScheme name="SlideGuard">
          <a:dk1><a:srgbClr val="0F172A"/></a:dk1>
          <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
          <a:dk2><a:srgbClr val="1E293B"/></a:dk2>
          <a:lt2><a:srgbClr val="F1F5F9"/></a:lt2>
          <a:accent1><a:srgbClr val="FF6B4A"/></a:accent1>
          <a:accent2><a:srgbClr val="2DD4BF"/></a:accent2>
          <a:accent3><a:srgbClr val="38BDF8"/></a:accent3>
          <a:accent4><a:srgbClr val="F59E0B"/></a:accent4>
          <a:accent5><a:srgbClr val="A855F7"/></a:accent5>
          <a:accent6><a:srgbClr val="EF4444"/></a:accent6>
        </a:clrScheme>
      </a:themeElements>
    </a:theme>
  """.trimIndent()

  private fun slide1Xml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
      <p:cSld>
        <p:bg><p:bgPr><a:gradFill><a:gsLst><a:gs pos="0"><a:srgbClr val="0B1220"/></a:gs><a:gs pos="100000"><a:srgbClr val="17253B"/></a:gs></a:gsLst><a:lin ang="2700000"/></a:gradFill></p:bgPr></p:bg>
        <p:spTree>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="900000" y="1350000"/><a:ext cx="1400000" cy="420000"/></a:xfrm><a:prstGeom prst="roundRect"/><a:solidFill><a:srgbClr val="FF6B4A"/></a:solidFill></p:spPr>
            <p:txBody><a:bodyPr anchor="ctr"/><a:p><a:pPr algn="ctr"/><a:r><a:rPr sz="1600" b="1"><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></a:rPr><a:t>SLIDEGUARD</a:t></a:r></a:p></p:txBody>
          </p:sp>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="900000" y="2050000"/><a:ext cx="10400000" cy="1800000"/></a:xfrm><a:prstGeom prst="rect"/></p:spPr>
            <p:txBody><a:bodyPr anchor="t"/><a:p><a:r><a:rPr sz="4200" b="1"><a:solidFill><a:srgbClr val="F8FAFC"/></a:solidFill></a:rPr><a:t>Trình chiếu PowerPoint &amp; Giám sát Lỗi Hệ thống</a:t></a:r></a:p></p:txBody>
          </p:sp>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="900000" y="4050000"/><a:ext cx="9800000" cy="1100000"/></a:xfrm><a:prstGeom prst="rect"/></p:spPr>
            <p:txBody><a:bodyPr anchor="t"/><a:p><a:r><a:rPr sz="2100"><a:solidFill><a:srgbClr val="94A3B8"/></a:solidFill></a:rPr><a:t>Giải mã trực tiếp file .pptx chuẩn OOXML, chạy toàn màn hình và tự động bắt lỗi nghiêm trọng thời gian thực.</a:t></a:r></a:p></p:txBody>
          </p:sp>
        </p:spTree>
      </p:cSld>
    </p:sld>
  """.trimIndent()

  private fun slide2Xml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
      <p:cSld>
        <p:bg><p:bgPr><a:solidFill><a:srgbClr val="0F172A"/></a:solidFill></p:bgPr></p:bg>
        <p:spTree>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="700000" y="550000"/><a:ext cx="10800000" cy="800000"/></a:xfrm><a:prstGeom prst="rect"/></p:spPr>
            <p:txBody><a:bodyPr/><a:p><a:r><a:rPr sz="3200" b="1"><a:solidFill><a:srgbClr val="F8FAFC"/></a:solidFill></a:rPr><a:t>Cơ chế phát hiện lỗi nghiêm trọng chạy thật</a:t></a:r></a:p></p:txBody>
          </p:sp>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="700000" y="1700000"/><a:ext cx="5150000" cy="4300000"/></a:xfrm><a:prstGeom prst="roundRect"/><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill><a:ln w="19050"><a:solidFill><a:srgbClr val="2DD4BF"/></a:solidFill></a:ln></p:spPr>
            <p:txBody><a:bodyPr anchor="t"/>
              <a:p><a:r><a:rPr sz="2200" b="1"><a:solidFill><a:srgbClr val="2DD4BF"/></a:solidFill></a:rPr><a:t>Giám sát tầng hệ điều hành</a:t></a:r></a:p>
              <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:rPr sz="1800"><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:rPr><a:t>Bẫy Crash tiến trình (UncaughtExceptionHandler)</a:t></a:r></a:p>
              <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:rPr sz="1800"><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:rPr><a:t>ANR Watchdog kiểm tra treo Main Thread</a:t></a:r></a:p>
              <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:rPr sz="1800"><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:rPr><a:t>Cảnh báo cạn RAM, quá nhiệt và đầy bộ nhớ</a:t></a:r></a:p>
            </p:txBody>
          </p:sp>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="6300000" y="1700000"/><a:ext cx="5150000" cy="4300000"/></a:xfrm><a:prstGeom prst="roundRect"/><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill><a:ln w="19050"><a:solidFill><a:srgbClr val="FF6B4A"/></a:solidFill></a:ln></p:spPr>
            <p:txBody><a:bodyPr anchor="t"/>
              <a:p><a:r><a:rPr sz="2200" b="1"><a:solidFill><a:srgbClr val="FF6B4A"/></a:solidFill></a:rPr><a:t>Sao chép báo cáo 1 chạm</a:t></a:r></a:p>
              <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:rPr sz="1800"><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:rPr><a:t>Đọc Logcat lỗi E/F của tiến trình</a:t></a:r></a:p>
              <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:rPr sz="1800"><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:rPr><a:t>Ghi lại Stack Trace + thông số RAM/máy</a:t></a:r></a:p>
              <a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:rPr sz="1800"><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:rPr><a:t>Nút sao chép tức thì ngay cả khi đang chiếu</a:t></a:r></a:p>
            </p:txBody>
          </p:sp>
        </p:spTree>
      </p:cSld>
    </p:sld>
  """.trimIndent()

  private fun slide3Xml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
      <p:cSld>
        <p:bg><p:bgPr><a:solidFill><a:srgbClr val="F8FAFC"/></a:solidFill></p:bgPr></p:bg>
        <p:spTree>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="700000" y="550000"/><a:ext cx="10800000" cy="800000"/></a:xfrm><a:prstGeom prst="rect"/></p:spPr>
            <p:txBody><a:bodyPr/><a:p><a:r><a:rPr sz="3000" b="1"><a:solidFill><a:srgbClr val="0F172A"/></a:solidFill></a:rPr><a:t>Bảng dữ liệu &amp; Khả năng tương thích OOXML</a:t></a:r></p:p></p:txBody>
          </p:sp>
          <p:graphicFrame>
            <a:xfrm><a:off x="700000" y="1650000"/><a:ext cx="10750000" cy="4200000"/></a:xfrm>
            <a:graphic><a:graphicData><a:tbl>
              <a:tr>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1600" b="1"><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></a:rPr><a:t>Thành phần PPTX</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill></a:tcPr></a:tc>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1600" b="1"><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></a:rPr><a:t>Trạng thái xử lý</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill></a:tcPr></a:tc>
              </a:tr>
              <a:tr>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1500"><a:solidFill><a:srgbClr val="0F172A"/></a:solidFill></a:rPr><a:t>Văn bản, màu chủ đề &amp; đầu dòng</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:tcPr></a:tc>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1500" b="1"><a:solidFill><a:srgbClr val="0F766E"/></a:solidFill></a:rPr><a:t>Hỗ trợ đầy đủ</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="CCFBF1"/></a:solidFill></a:tcPr></a:tc>
              </a:tr>
              <a:tr>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1500"><a:solidFill><a:srgbClr val="0F172A"/></a:solidFill></a:rPr><a:t>Hình khối, nền Gradient &amp; Ảnh nhúng</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="F1F5F9"/></a:solidFill></a:tcPr></a:tc>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1500" b="1"><a:solidFill><a:srgbClr val="0F766E"/></a:solidFill></a:rPr><a:t>Hiển thị đúng tỉ lệ EMU</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="CCFBF1"/></a:solidFill></a:tcPr></a:tc>
              </a:tr>
              <a:tr>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1500"><a:solidFill><a:srgbClr val="0F172A"/></a:solidFill></a:rPr><a:t>File hỏng / Sai định dạng .ppt cũ</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="E2E8F0"/></a:solidFill></a:tcPr></a:tc>
                <a:tc><a:txBody><a:p><a:r><a:rPr sz="1500" b="1"><a:solidFill><a:srgbClr val="B91C1C"/></a:solidFill></a:rPr><a:t>Bắt lỗi tự động &amp; cho phép sao chép</a:t></a:r></a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="FEE2E2"/></a:solidFill></a:tcPr></a:tc>
              </a:tr>
            </a:tbl></a:graphicData></a:graphic>
          </p:graphicFrame>
        </p:spTree>
      </p:cSld>
    </p:sld>
  """.trimIndent()

  private fun slide4Xml() = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
      <p:cSld>
        <p:bg><p:bgPr><a:gradFill><a:gsLst><a:gs pos="0"><a:srgbClr val="111827"/></a:gs><a:gs pos="100000"><a:srgbClr val="090D16"/></a:gs></a:gsLst><a:lin ang="0"/></a:gradFill></p:bgPr></p:bg>
        <p:spTree>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="1600000" y="1900000"/><a:ext cx="9000000" cy="1200000"/></a:xfrm><a:prstGeom prst="rect"/></p:spPr>
            <p:txBody><a:bodyPr anchor="ctr"/><a:p><a:pPr algn="ctr"/><a:r><a:rPr sz="3600" b="1"><a:solidFill><a:srgbClr val="F8FAFC"/></a:solidFill></a:rPr><a:t>Sẵn sàng trình chiếu file của bạn</a:t></a:r></a:p></p:txBody>
          </p:sp>
          <p:sp>
            <p:spPr><a:xfrm><a:off x="3100000" y="3400000"/><a:ext cx="6000000" cy="950000"/></a:xfrm><a:prstGeom prst="roundRect"/><a:solidFill><a:srgbClr val="FF6B4A"/></a:solidFill></p:spPr>
            <p:txBody><a:bodyPr anchor="ctr"/><a:p><a:pPr algn="ctr"/><a:r><a:rPr sz="2000" b="1"><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></a:rPr><a:t>Chọn file .pptx từ thiết bị để bắt đầu</a:t></a:r></a:p></p:txBody>
          </p:sp>
        </p:spTree>
      </p:cSld>
    </p:sld>
  """.trimIndent()

  private fun notesXml(noteText: String) = """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <p:notes xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
      <p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>$noteText</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld>
    </p:notes>
  """.trimIndent()
}
