package com.example.model

enum class PptxShapeType {
  RECTANGLE,
  ROUNDED_RECTANGLE,
  ELLIPSE,
  TRIANGLE,
  RIGHT_ARROW,
  TEXT_BOX,
}

enum class TextHorizontalAlign {
  LEFT,
  CENTER,
  RIGHT,
  JUSTIFY,
}

enum class TextVerticalAlign {
  TOP,
  MIDDLE,
  BOTTOM,
}

data class TextRun(
  val text: String,
  val fontSizePt: Float = 18f,
  val colorArgb: Long? = null,
  val bold: Boolean = false,
  val italic: Boolean = false,
  val underline: Boolean = false,
)

data class TextParagraph(
  val runs: List<TextRun>,
  val align: TextHorizontalAlign = TextHorizontalAlign.LEFT,
  val bulletChar: String? = null,
  val level: Int = 0,
)

data class TableCellModel(
  val paragraphs: List<TextParagraph>,
  val fillColorArgb: Long? = null,
)

sealed interface SlideBackground {
  data class Solid(val colorArgb: Long) : SlideBackground

  data class Gradient(
    val startArgb: Long,
    val endArgb: Long,
    val angleDeg: Float = 90f,
  ) : SlideBackground

  data class Image(val imageBytes: ByteArray) : SlideBackground {
    override fun equals(other: Any?): Boolean =
      this === other || (other is Image && imageBytes.contentEquals(other.imageBytes))

    override fun hashCode(): Int = imageBytes.contentHashCode()
  }
}

sealed interface SlideElement {
  val id: String
  val xRatio: Float
  val yRatio: Float
  val wRatio: Float
  val hRatio: Float
  val rotationDeg: Float

  data class ShapeElement(
    override val id: String,
    override val xRatio: Float,
    override val yRatio: Float,
    override val wRatio: Float,
    override val hRatio: Float,
    override val rotationDeg: Float = 0f,
    val shapeType: PptxShapeType = PptxShapeType.TEXT_BOX,
    val fillColorArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val strokeWidthPt: Float = 1f,
    val paragraphs: List<TextParagraph> = emptyList(),
    val verticalAlign: TextVerticalAlign = TextVerticalAlign.TOP,
  ) : SlideElement

  data class ImageElement(
    override val id: String,
    override val xRatio: Float,
    override val yRatio: Float,
    override val wRatio: Float,
    override val hRatio: Float,
    override val rotationDeg: Float = 0f,
    val imageBytes: ByteArray,
    val contentDescription: String = "Slide image",
  ) : SlideElement {
    override fun equals(other: Any?): Boolean =
      this === other ||
        (other is ImageElement &&
          id == other.id &&
          xRatio == other.xRatio &&
          yRatio == other.yRatio &&
          wRatio == other.wRatio &&
          hRatio == other.hRatio &&
          imageBytes.contentEquals(other.imageBytes))

    override fun hashCode(): Int = id.hashCode() * 31 + imageBytes.contentHashCode()
  }

  data class TableElement(
    override val id: String,
    override val xRatio: Float,
    override val yRatio: Float,
    override val wRatio: Float,
    override val hRatio: Float,
    override val rotationDeg: Float = 0f,
    val rows: List<List<TableCellModel>>,
  ) : SlideElement
}

data class SlidePage(
  val index: Int,
  val title: String,
  val background: SlideBackground,
  val elements: List<SlideElement>,
  val notes: String = "",
)

data class SlideDeck(
  val id: String,
  val title: String,
  val fileName: String,
  val uriString: String,
  val slideWidthEmu: Long,
  val slideHeightEmu: Long,
  val slides: List<SlidePage>,
  val loadedAtMs: Long,
  val fileSizeBytes: Long,
  val parserWarnings: List<String> = emptyList(),
) {
  val aspectRatio: Float
    get() =
      if (slideWidthEmu > 0L && slideHeightEmu > 0L) {
        (slideWidthEmu.toDouble() / slideHeightEmu.toDouble()).toFloat().coerceIn(0.5f, 3.0f)
      } else {
        16f / 9f
      }
}

data class RecentDeckEntry(
  val fileName: String,
  val uriString: String,
  val slideCount: Int,
  val fileSizeBytes: Long,
  val lastOpenedMs: Long,
  val isSample: Boolean = false,
)
