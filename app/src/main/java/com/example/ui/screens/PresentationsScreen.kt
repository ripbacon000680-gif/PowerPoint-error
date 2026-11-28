package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SpeakerNotes
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RecentDeckEntry
import com.example.model.SlideDeck
import com.example.model.SystemErrorReport
import com.example.model.SystemHealthSnapshot
import com.example.ui.components.CriticalErrorAlertBanner
import com.example.ui.components.SlideCanvasView

@Composable
fun PresentationsScreen(
  activeDeck: SlideDeck?,
  currentSlideIndex: Int,
  isLoadingDeck: Boolean,
  loadFailureMessage: String?,
  recentDecks: List<RecentDeckEntry>,
  snapshot: SystemHealthSnapshot,
  latestBannerError: SystemErrorReport?,
  unresolvedErrorCount: Int,
  onOpenPptxPicker: () -> Unit,
  onOpenSampleDeck: () -> Unit,
  onOpenRecent: (RecentDeckEntry) -> Unit,
  onSelectSlide: (Int) -> Unit,
  onStartSlideshow: (Int) -> Unit,
  onCopyError: (SystemErrorReport) -> Unit,
  onInspectError: (SystemErrorReport) -> Unit,
  onDismissBanner: () -> Unit,
  onNavigateDiagnostics: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        SystemGuardStatusStrip(
          snapshot = snapshot,
          unresolvedErrorCount = unresolvedErrorCount,
          onClick = onNavigateDiagnostics,
        )
      }

      if (latestBannerError != null) {
        item {
          CriticalErrorAlertBanner(
            error = latestBannerError,
            onCopy = { onCopyError(latestBannerError) },
            onInspect = { onInspectError(latestBannerError) },
            onDismiss = onDismissBanner,
          )
        }
      }

      item {
        HeroStageCard(
          isLoading = isLoadingDeck,
          loadFailureMessage = loadFailureMessage,
          onOpenPicker = onOpenPptxPicker,
          onOpenSample = onOpenSampleDeck,
        )
      }

      if (activeDeck != null) {
        item {
          ActiveDeckHeaderCard(
            deck = activeDeck,
            currentSlideIndex = currentSlideIndex,
            onStartSlideshow = { onStartSlideshow(currentSlideIndex) },
          )
        }

        val currentSlide = activeDeck.slides.getOrNull(currentSlideIndex)
        if (currentSlide != null) {
          item {
            Card(
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Slide ${currentSlide.index}/${activeDeck.slides.size}: ${currentSlide.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "Chạm để chiếu",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .clickable { onStartSlideshow(currentSlideIndex) }
                      .testTag("preview_slide_canvas"),
                ) {
                  SlideCanvasView(
                    slide = currentSlide,
                    aspectRatio = activeDeck.aspectRatio,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }

                if (currentSlide.notes.isNotBlank()) {
                  Spacer(modifier = Modifier.height(10.dp))
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(10.dp),
                      verticalAlignment = Alignment.Top,
                    ) {
                      Icon(
                        imageVector = Icons.Filled.SpeakerNotes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = currentSlide.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }
              }
            }
          }

          item {
            Text(
              text = "Danh sách các Slide (${activeDeck.slides.size})",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
          }

          item {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              itemsIndexed(activeDeck.slides) { idx, slide ->
                val isSelected = idx == currentSlideIndex
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  border =
                    BorderStroke(
                      width = if (isSelected) 2.dp else 1.dp,
                      color =
                        if (isSelected) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.outline
                        },
                    ),
                  color = MaterialTheme.colorScheme.surface,
                  modifier =
                    Modifier
                      .width(164.dp)
                      .clickable { onSelectSlide(idx) }
                      .testTag("slide_thumb_$idx"),
                ) {
                  Column(modifier = Modifier.padding(8.dp)) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(8.dp))) {
                      SlideCanvasView(
                        slide = slide,
                        aspectRatio = activeDeck.aspectRatio,
                        modifier = Modifier.fillMaxWidth(),
                      )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = "${slide.index}. ${slide.title}",
                      style = MaterialTheme.typography.labelMedium,
                      color =
                        if (isSelected) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.onSurface
                        },
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (recentDecks.isNotEmpty()) {
        item {
          Text(
            text = "Mở gần đây",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }
        itemsIndexed(recentDecks) { idx, entry ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier =
              Modifier
                .fillMaxWidth()
                .clickable { onOpenRecent(entry) }
                .testTag("recent_deck_$idx"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = entry.fileName,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${entry.slideCount} slides • ${formatSize(entry.fileSizeBytes)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Mở file",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }
}

@Composable
private fun SystemGuardStatusStrip(
  snapshot: SystemHealthSnapshot,
  unresolvedErrorCount: Int,
  onClick: () -> Unit,
) {
  val hasIssues = unresolvedErrorCount > 0 || snapshot.isLowMemory || snapshot.heapPercent >= 85
  val bgColor =
    if (hasIssues) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface
  val accentColor =
    if (hasIssues) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = bgColor,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("guard_status_strip"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
        Box(
          modifier = Modifier.size(10.dp).clip(CircleShape).background(accentColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
          imageVector = if (hasIssues) Icons.Filled.WarningAmber else Icons.Filled.Shield,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (hasIssues) {
              "Phát hiện $unresolvedErrorCount lỗi hệ thống • Chạm để sao chép"
            } else {
              "Hệ thống ổn định • Heap ${snapshot.heapPercent}% • ${String.format("%.1f", snapshot.batteryTempC)}°C"
            },
          style = MaterialTheme.typography.labelMedium,
          color =
            if (hasIssues) {
              MaterialTheme.colorScheme.onErrorContainer
            } else {
              MaterialTheme.colorScheme.onSurface
            },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = "Chi tiết",
        style = MaterialTheme.typography.labelSmall,
        color = accentColor,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun HeroStageCard(
  isLoading: Boolean,
  loadFailureMessage: String?,
  onOpenPicker: () -> Unit,
  onOpenSample: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(24.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Image(
        painter = painterResource(id = R.drawable.img_stage_hero),
        contentDescription = "SlideGuard Stage Backdrop",
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color(0xBB0B0F17),
                    Color(0xE80B0F17),
                  ),
              ),
            ),
      )

      Column(modifier = Modifier.padding(20.dp)) {
        Surface(
          shape = RoundedCornerShape(99.dp),
          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
        ) {
          Text(
            text = "POWERPOINT PRESENTER + SYSTEM GUARD",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Trình chiếu PowerPoint (.pptx)",
          style = MaterialTheme.typography.headlineMedium,
          color = Color.White,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text =
            "Mở file .pptx trực tiếp từ thiết bị để trình chiếu toàn màn hình, đồng thời hệ thống tự động giám sát lỗi Crash, ANR, tràn RAM, quá nhiệt và Logcat.",
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFFCBD5E1),
        )

        if (!loadFailureMessage.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text = loadFailureMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(10.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onOpenPicker,
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("open_pptx_button"),
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
            } else {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Chọn file .pptx")
          }

          OutlinedButton(
            onClick = onOpenSample,
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.testTag("open_sample_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Slideshow,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("File mẫu")
          }
        }
      }
    }
  }
}

@Composable
private fun ActiveDeckHeaderCard(
  deck: SlideDeck,
  currentSlideIndex: Int,
  onStartSlideshow: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = deck.fileName,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text =
            "${deck.slides.size} slides • ${formatSize(deck.fileSizeBytes)} • Đang ở Slide ${currentSlideIndex + 1}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Button(
        onClick = onStartSlideshow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.testTag("start_slideshow_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text("Trình chiếu")
      }
    }
  }
}

private fun formatSize(bytes: Long): String {
  if (bytes <= 0L) return "—"
  val kb = bytes / 1024.0
  return if (kb < 1024.0) {
    "${kb.toInt().coerceAtLeast(1)} KB"
  } else {
    String.format("%.1f MB", kb / 1024.0)
  }
}
