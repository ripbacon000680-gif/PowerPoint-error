package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SpeakerNotes
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.model.SlideDeck
import com.example.model.SystemErrorReport
import com.example.ui.components.SlideCanvasView
import kotlinx.coroutines.launch

@Composable
fun SlideshowScreen(
  deck: SlideDeck,
  currentSlideIndex: Int,
  autoAdvanceSeconds: Int,
  latestBannerError: SystemErrorReport?,
  onSlideChanged: (Int) -> Unit,
  onSetAutoAdvance: (Int) -> Unit,
  onCopyError: (SystemErrorReport) -> Unit,
  onInspectError: (SystemErrorReport) -> Unit,
  onExit: () -> Unit,
) {
  BackHandler(onBack = onExit)

  val context = LocalContext.current
  val view = LocalView.current
  val scope = rememberCoroutineScope()

  var showHud by remember { mutableStateOf(true) }
  var showNotes by remember { mutableStateOf(false) }
  var isLandscapeForced by remember { mutableStateOf(false) }

  val pagerState =
    rememberPagerState(
      initialPage = currentSlideIndex.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0)),
      pageCount = { deck.slides.size },
    )

  LaunchedEffect(pagerState.currentPage) {
    onSlideChanged(pagerState.currentPage)
  }

  LaunchedEffect(currentSlideIndex) {
    if (currentSlideIndex != pagerState.currentPage && currentSlideIndex in deck.slides.indices) {
      pagerState.animateScrollToPage(currentSlideIndex)
    }
  }

  // Immersive full-screen system bars handling + clean orientation restoration
  DisposableEffect(view, isLandscapeForced) {
    val activity = context as? Activity
    val window = activity?.window
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, view)
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    }
    activity?.requestedOrientation =
      if (isLandscapeForced) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    onDispose {
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
      activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Black)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
        ) {
          showHud = !showHud
        },
  ) {
    HorizontalPager(
      state = pagerState,
      modifier = Modifier.fillMaxSize(),
    ) { page ->
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        SlideCanvasView(
          slide = deck.slides[page],
          aspectRatio = deck.aspectRatio,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
      }
    }

    // Floating Critical System Error Alert visible even if HUD is hidden
    if (latestBannerError != null) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
        modifier =
          Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clickable { onInspectError(latestBannerError) }
            .testTag("slideshow_error_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = latestBannerError.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = { onCopyError(latestBannerError) },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = Color.White,
              ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("slideshow_copy_error_button"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Sao chép", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }

    // Top & Bottom HUD Controls
    AnimatedVisibility(
      visible = showHud,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Top bar
        Surface(
          color = Color(0xCC0B0F17),
          modifier =
            Modifier
              .align(Alignment.TopCenter)
              .fillMaxWidth()
              .statusBarsPadding(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              IconButton(
                onClick = onExit,
                modifier = Modifier.testTag("exit_slideshow_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = "Thoát trình chiếu",
                  tint = Color.White,
                )
              }
              Text(
                text = deck.fileName,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              // Auto-advance cycle button
              Surface(
                shape = RoundedCornerShape(99.dp),
                color =
                  if (autoAdvanceSeconds > 0) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    Color.White.copy(alpha = 0.14f)
                  },
                modifier =
                  Modifier
                    .clickable {
                      val next =
                        when (autoAdvanceSeconds) {
                          0 -> 5
                          5 -> 10
                          10 -> 15
                          else -> 0
                        }
                      onSetAutoAdvance(next)
                    }
                    .padding(1.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = "Tự động chuyển slide",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = if (autoAdvanceSeconds > 0) "${autoAdvanceSeconds}s" else "Tự động",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                  )
                }
              }

              IconButton(onClick = { showNotes = !showNotes }) {
                Icon(
                  imageVector = Icons.Filled.SpeakerNotes,
                  contentDescription = "Ghi chú diễn giả",
                  tint = if (showNotes) MaterialTheme.colorScheme.secondary else Color.White,
                )
              }

              IconButton(onClick = { isLandscapeForced = !isLandscapeForced }) {
                Icon(
                  imageVector = Icons.Filled.ScreenRotation,
                  contentDescription = "Xoay ngang màn hình",
                  tint = if (isLandscapeForced) MaterialTheme.colorScheme.primary else Color.White,
                )
              }
            }
          }
        }

        // Speaker notes drawer if toggled
        val currentSlide = deck.slides.getOrNull(pagerState.currentPage)
        if (showNotes && currentSlide != null) {
          Surface(
            color = Color(0xE6131924),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier =
              Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 106.dp)
                .fillMaxWidth()
                .height(140.dp),
          ) {
            Column(
              modifier = Modifier.padding(12.dp).verticalScroll(rememberScrollState()),
            ) {
              Text(
                text = "Ghi chú diễn giả (Slide ${currentSlide.index})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  currentSlide.notes.ifBlank { "Slide này không có ghi chú diễn giả." },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE2E8F0),
              )
            }
          }
        }

        // Bottom control bar
        Surface(
          color = Color(0xCC0B0F17),
          modifier =
            Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .navigationBarsPadding(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (deck.slides.size > 1) {
              Slider(
                value = pagerState.currentPage.toFloat(),
                onValueChange = { target ->
                  val idx = target.toInt().coerceIn(0, deck.slides.lastIndex)
                  scope.launch { pagerState.scrollToPage(idx) }
                },
                valueRange = 0f..(deck.slides.lastIndex.toFloat()),
                steps = (deck.slides.size - 2).coerceAtLeast(0),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = {
                  if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                  }
                },
                enabled = pagerState.currentPage > 0,
                modifier = Modifier.testTag("prev_slide_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = "Slide trước",
                  tint = Color.White,
                )
              }

              Text(
                text = "Slide ${pagerState.currentPage + 1} / ${deck.slides.size}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )

              IconButton(
                onClick = {
                  if (pagerState.currentPage < deck.slides.lastIndex) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                  }
                },
                enabled = pagerState.currentPage < deck.slides.lastIndex,
                modifier = Modifier.testTag("next_slide_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = "Slide tiếp",
                  tint = Color.White,
                )
              }
            }
          }
        }
      }
    }
  }
}
