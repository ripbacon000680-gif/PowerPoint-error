package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ErrorCategory
import com.example.model.ErrorSeverity
import com.example.model.PptxShapeType
import com.example.model.SlideBackground
import com.example.model.SlideElement
import com.example.model.SlidePage
import com.example.model.TextHorizontalAlign
import com.example.model.TextParagraph
import com.example.model.TextVerticalAlign
import com.example.monitor.SystemHealthMonitor
import kotlin.math.roundToInt

@Composable
fun SlideCanvasView(
  slide: SlidePage,
  aspectRatio: Float,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val monitor = remember(context) { SystemHealthMonitor.getInstance(context) }

  BoxWithConstraints(
    modifier =
      modifier
        .aspectRatio(aspectRatio)
        .clipToBounds(),
  ) {
    val density = LocalDensity.current
    val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
    // PowerPoint reference width ~ 960pt (12192000 EMU = 960pt)
    val fontScaleFactor = (maxWidth.value / 720f).coerceIn(0.22f, 2.2f)

    SlideBackgroundLayer(
      background = slide.background,
      monitor = monitor,
      slideIndex = slide.index,
    )

    slide.elements.forEach { element ->
      val xPx = (element.xRatio * widthPx).roundToInt()
      val yPx = (element.yRatio * heightPx).roundToInt()
      val wDp = (maxWidth * element.wRatio).coerceAtLeast(4.dp)
      val hDp = (maxHeight * element.hRatio).coerceAtLeast(4.dp)

      Box(
        modifier =
          Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(width = wDp, height = hDp)
            .graphicsLayer { rotationZ = element.rotationDeg },
      ) {
        when (element) {
          is SlideElement.ShapeElement ->
            ShapeElementView(
              element = element,
              fontScaleFactor = fontScaleFactor,
              isDarkSlideBg = isDarkBackground(slide.background),
            )
          is SlideElement.ImageElement ->
            ImageElementView(
              element = element,
              monitor = monitor,
              slideIndex = slide.index,
            )
          is SlideElement.TableElement ->
            TableElementView(
              element = element,
              fontScaleFactor = fontScaleFactor,
            )
        }
      }
    }
  }
}

@Composable
private fun SlideBackgroundLayer(
  background: SlideBackground,
  monitor: SystemHealthMonitor,
  slideIndex: Int,
) {
  when (background) {
    is SlideBackground.Solid -> {
      Box(modifier = Modifier.fillMaxSize().background(Color(background.colorArgb)))
    }
    is SlideBackground.Gradient -> {
      val brush =
        Brush.linearGradient(
          colors = listOf(Color(background.startArgb), Color(background.endArgb)),
        )
      Box(modifier = Modifier.fillMaxSize().background(brush))
    }
    is SlideBackground.Image -> {
      val bitmap =
        remember(background.imageBytes) {
          decodeSafeBitmap(background.imageBytes, 1920, monitor, "Nền Slide $slideIndex")
        }
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = "Slide background",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(modifier = Modifier.fillMaxSize().background(Color.White))
      }
    }
  }
}

@Composable
private fun ShapeElementView(
  element: SlideElement.ShapeElement,
  fontScaleFactor: Float,
  isDarkSlideBg: Boolean,
) {
  val fillCol = element.fillColorArgb?.let { Color(it) }
  val strokeCol = element.strokeColorArgb?.let { Color(it) }

  Box(modifier = Modifier.fillMaxSize()) {
    if (fillCol != null || strokeCol != null) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = element.strokeWidthPt * fontScaleFactor * 1.4f
        when (element.shapeType) {
          PptxShapeType.ELLIPSE -> {
            if (fillCol != null) drawOval(color = fillCol)
            if (strokeCol != null) {
              drawOval(color = strokeCol, style = Stroke(width = strokePx))
            }
          }
          PptxShapeType.ROUNDED_RECTANGLE -> {
            val radius = (minOf(size.width, size.height) * 0.14f)
            if (fillCol != null) {
              drawRoundRect(
                color = fillCol,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
              )
            }
            if (strokeCol != null) {
              drawRoundRect(
                color = strokeCol,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                style = Stroke(width = strokePx),
              )
            }
          }
          PptxShapeType.TRIANGLE -> {
            val path =
              Path().apply {
                moveTo(size.width / 2f, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
              }
            if (fillCol != null) drawPath(path, color = fillCol)
            if (strokeCol != null) drawPath(path, color = strokeCol, style = Stroke(width = strokePx))
          }
          PptxShapeType.RIGHT_ARROW -> {
            val shaftH = size.height * 0.45f
            val shaftTop = (size.height - shaftH) / 2f
            val headStart = size.width * 0.62f
            val path =
              Path().apply {
                moveTo(0f, shaftTop)
                lineTo(headStart, shaftTop)
                lineTo(headStart, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(headStart, size.height)
                lineTo(headStart, shaftTop + shaftH)
                lineTo(0f, shaftTop + shaftH)
                close()
              }
            if (fillCol != null) drawPath(path, color = fillCol)
            if (strokeCol != null) drawPath(path, color = strokeCol, style = Stroke(width = strokePx))
          }
          PptxShapeType.RECTANGLE,
          PptxShapeType.TEXT_BOX -> {
            if (fillCol != null) drawRect(color = fillCol)
            if (strokeCol != null) {
              drawRect(color = strokeCol, style = Stroke(width = strokePx, cap = StrokeCap.Square))
            }
          }
        }
      }
    }

    if (element.paragraphs.isNotEmpty()) {
      val defaultTextColor =
        when {
          element.fillColorArgb != null ->
            if (isColorDark(element.fillColorArgb)) Color.White else Color(0xFF0F172A)
          isDarkSlideBg -> Color(0xFFF8FAFC)
          else -> Color(0xFF0F172A)
        }

      val vArrangement =
        when (element.verticalAlign) {
          TextVerticalAlign.TOP -> Arrangement.Top
          TextVerticalAlign.MIDDLE -> Arrangement.Center
          TextVerticalAlign.BOTTOM -> Arrangement.Bottom
        }

      val padDp = (6f * fontScaleFactor).coerceAtLeast(2f).dp
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = padDp, vertical = padDp * 0.7f),
        verticalArrangement = vArrangement,
      ) {
        element.paragraphs.forEach { para ->
          val styledText = buildParagraphAnnotatedString(para, fontScaleFactor, defaultTextColor)
          val textAlign =
            when (para.align) {
              TextHorizontalAlign.LEFT -> TextAlign.Start
              TextHorizontalAlign.CENTER -> TextAlign.Center
              TextHorizontalAlign.RIGHT -> TextAlign.End
              TextHorizontalAlign.JUSTIFY -> TextAlign.Justify
            }
          val baseFontSp =
            ((para.runs.firstOrNull()?.fontSizePt ?: 18f) * fontScaleFactor * 0.78f)
              .coerceIn(5f, 44f)
          Text(
            text = styledText,
            textAlign = textAlign,
            lineHeight = (baseFontSp * 1.24f).sp,
            overflow = TextOverflow.Ellipsis,
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(start = (para.level * 8 * fontScaleFactor).dp, bottom = (2 * fontScaleFactor).dp),
          )
        }
      }
    }
  }
}

@Composable
private fun ImageElementView(
  element: SlideElement.ImageElement,
  monitor: SystemHealthMonitor,
  slideIndex: Int,
) {
  val bitmap =
    remember(element.id) {
      decodeSafeBitmap(element.imageBytes, 1600, monitor, "Ảnh Slide $slideIndex")
    }
  if (bitmap != null) {
    Image(
      bitmap = bitmap,
      contentDescription = element.contentDescription,
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize(),
    )
  }
}

@Composable
private fun TableElementView(
  element: SlideElement.TableElement,
  fontScaleFactor: Float,
) {
  Column(
    modifier = Modifier.fillMaxSize().border(0.75.dp, Color(0xFF94A3B8)),
  ) {
    element.rows.forEach { row ->
      Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
        row.forEach { cell ->
          val cellBg = cell.fillColorArgb?.let { Color(it) } ?: Color(0xFFF8FAFC)
          val defaultCol =
            if (cell.fillColorArgb != null && isColorDark(cell.fillColorArgb)) {
              Color.White
            } else {
              Color(0xFF0F172A)
            }
          Box(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(cellBg)
                .border(0.5.dp, Color(0xFFCBD5E1))
                .padding((4f * fontScaleFactor).coerceAtLeast(1.5f).dp),
            contentAlignment = Alignment.CenterStart,
          ) {
            Column {
              cell.paragraphs.forEach { para ->
                Text(
                  text = buildParagraphAnnotatedString(para, fontScaleFactor, defaultCol),
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

private fun buildParagraphAnnotatedString(
  para: TextParagraph,
  fontScaleFactor: Float,
  defaultColor: Color,
): AnnotatedString = buildAnnotatedString {
  if (!para.bulletChar.isNullOrBlank()) {
    val firstRun = para.runs.firstOrNull()
    val bulletColor = firstRun?.colorArgb?.let { Color(it) } ?: defaultColor
    val bulletSize = ((firstRun?.fontSizePt ?: 16f) * fontScaleFactor * 0.78f).coerceIn(5f, 44f).sp
    pushStyle(SpanStyle(color = bulletColor, fontSize = bulletSize, fontWeight = FontWeight.Bold))
    append("${para.bulletChar} ")
    pop()
  }
  para.runs.forEach { run ->
    val col = run.colorArgb?.let { Color(it) } ?: defaultColor
    val sp = (run.fontSizePt * fontScaleFactor * 0.78f).coerceIn(5f, 44f).sp
    pushStyle(
      SpanStyle(
        color = col,
        fontSize = sp,
        fontWeight = if (run.bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal,
        textDecoration = if (run.underline) TextDecoration.Underline else TextDecoration.None,
      ),
    )
    append(run.text)
    pop()
  }
}

private fun decodeSafeBitmap(
  bytes: ByteArray,
  maxDimension: Int,
  monitor: SystemHealthMonitor,
  label: String,
): ImageBitmap? {
  return try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
      sample *= 2
    }
    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
      }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
  } catch (oom: OutOfMemoryError) {
    monitor.reportThrowable(
      severity = ErrorSeverity.FATAL,
      category = ErrorCategory.MEMORY_PRESSURE,
      title = "Tràn bộ nhớ giải mã hình ảnh ($label)",
      summary = "Không đủ RAM để hiển thị ảnh nhúng trong PowerPoint.",
      throwable = oom,
    )
    null
  } catch (t: Throwable) {
    monitor.reportThrowable(
      severity = ErrorSeverity.WARNING,
      category = ErrorCategory.PPTX_PARSER_ERROR,
      title = "Lỗi giải mã ảnh ($label)",
      summary = t.message ?: "Dữ liệu ảnh nhúng không hợp lệ.",
      throwable = t,
    )
    null
  }
}

private fun isDarkBackground(bg: SlideBackground): Boolean =
  when (bg) {
    is SlideBackground.Solid -> isColorDark(bg.colorArgb)
    is SlideBackground.Gradient -> isColorDark(bg.startArgb)
    is SlideBackground.Image -> true
  }

private fun isColorDark(argb: Long): Boolean {
  val r = ((argb shr 16) and 0xFF) / 255.0
  val g = ((argb shr 8) and 0xFF) / 255.0
  val b = (argb and 0xFF) / 255.0
  val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
  return luminance < 0.45
}
