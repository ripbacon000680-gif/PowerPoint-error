package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ErrorReportDetailSheet
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.PresentationsScreen
import com.example.ui.screens.SlideshowScreen
import com.example.ui.theme.SlideGuardTheme
import com.example.viewmodel.MainTab
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

  private val viewModel: MainViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleIncomingIntent(intent)

    setContent {
      SlideGuardTheme(darkTheme = true) {
        SlideGuardRoot(viewModel = viewModel)
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    val dataUri = intent?.data
    if (intent?.action == Intent.ACTION_VIEW && dataUri != null) {
      viewModel.openPptxUri(dataUri)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlideGuardRoot(viewModel: MainViewModel) {
  val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
  val activeDeck by viewModel.activeDeck.collectAsStateWithLifecycle()
  val currentSlideIndex by viewModel.currentSlideIndex.collectAsStateWithLifecycle()
  val isFullscreenSlideshow by viewModel.isFullscreenSlideshow.collectAsStateWithLifecycle()
  val isLoadingDeck by viewModel.isLoadingDeck.collectAsStateWithLifecycle()
  val loadFailureMessage by viewModel.loadFailureMessage.collectAsStateWithLifecycle()
  val recentDecks by viewModel.recentDecks.collectAsStateWithLifecycle()
  val autoAdvanceSeconds by viewModel.autoAdvanceSeconds.collectAsStateWithLifecycle()
  val systemErrors by viewModel.systemErrors.collectAsStateWithLifecycle()
  val healthSnapshot by viewModel.healthSnapshot.collectAsStateWithLifecycle()
  val latestBannerError by viewModel.latestBannerError.collectAsStateWithLifecycle()
  val selectedErrorDetail by viewModel.selectedErrorDetail.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(Unit) {
    viewModel.toastEvents.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  val openDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
      if (uri != null) {
        viewModel.openPptxUri(uri)
      }
    }

  val unresolvedCount = systemErrors.count { !it.isResolved }

  val deck = activeDeck
  if (isFullscreenSlideshow && deck != null) {
    SlideshowScreen(
      deck = deck,
      currentSlideIndex = currentSlideIndex,
      autoAdvanceSeconds = autoAdvanceSeconds,
      latestBannerError = latestBannerError,
      onSlideChanged = viewModel::setSlideIndex,
      onSetAutoAdvance = viewModel::setAutoAdvance,
      onCopyError = viewModel::copyErrorToClipboard,
      onInspectError = viewModel::openErrorDetail,
      onExit = viewModel::exitSlideshow,
    )
  } else {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val isExpanded = maxWidth >= 840.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
          TopAppBar(
            title = {
              Text(
                text = "SlideGuard",
                style = MaterialTheme.typography.titleLarge,
              )
            },
            colors =
              TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
              ),
          )
        },
        bottomBar = {
          if (!isExpanded) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
              NavigationBarItem(
                selected = selectedTab == MainTab.PRESENTATIONS,
                onClick = { viewModel.selectTab(MainTab.PRESENTATIONS) },
                icon = {
                  Icon(
                    imageVector =
                      if (selectedTab == MainTab.PRESENTATIONS) {
                        Icons.Filled.Slideshow
                      } else {
                        Icons.Outlined.Slideshow
                      },
                    contentDescription = "Trình chiếu",
                  )
                },
                label = { Text("Trình chiếu") },
                modifier = Modifier.testTag("nav_presentations"),
              )
              NavigationBarItem(
                selected = selectedTab == MainTab.DIAGNOSTICS,
                onClick = { viewModel.selectTab(MainTab.DIAGNOSTICS) },
                icon = {
                  BadgedBox(
                    badge = {
                      if (unresolvedCount > 0) {
                        Badge { Text(unresolvedCount.toString()) }
                      }
                    },
                  ) {
                    Icon(
                      imageVector =
                        if (selectedTab == MainTab.DIAGNOSTICS) {
                          Icons.Filled.Shield
                        } else {
                          Icons.Outlined.Shield
                        },
                      contentDescription = "Hệ thống",
                    )
                  }
                },
                label = { Text("Lỗi hệ thống") },
                modifier = Modifier.testTag("nav_diagnostics"),
              )
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (isExpanded) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
              NavigationRailItem(
                selected = selectedTab == MainTab.PRESENTATIONS,
                onClick = { viewModel.selectTab(MainTab.PRESENTATIONS) },
                icon = {
                  Icon(
                    imageVector =
                      if (selectedTab == MainTab.PRESENTATIONS) {
                        Icons.Filled.Slideshow
                      } else {
                        Icons.Outlined.Slideshow
                      },
                    contentDescription = "Trình chiếu",
                  )
                },
                label = { Text("Trình chiếu") },
              )
              NavigationRailItem(
                selected = selectedTab == MainTab.DIAGNOSTICS,
                onClick = { viewModel.selectTab(MainTab.DIAGNOSTICS) },
                icon = {
                  BadgedBox(
                    badge = {
                      if (unresolvedCount > 0) {
                        Badge { Text(unresolvedCount.toString()) }
                      }
                    },
                  ) {
                    Icon(
                      imageVector =
                        if (selectedTab == MainTab.DIAGNOSTICS) {
                          Icons.Filled.Shield
                        } else {
                          Icons.Outlined.Shield
                        },
                      contentDescription = "Lỗi hệ thống",
                    )
                  }
                },
                label = { Text("Lỗi hệ thống") },
              )
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            when (selectedTab) {
              MainTab.PRESENTATIONS ->
                PresentationsScreen(
                  activeDeck = activeDeck,
                  currentSlideIndex = currentSlideIndex,
                  isLoadingDeck = isLoadingDeck,
                  loadFailureMessage = loadFailureMessage,
                  recentDecks = recentDecks,
                  snapshot = healthSnapshot,
                  latestBannerError = latestBannerError,
                  unresolvedErrorCount = unresolvedCount,
                  onOpenPptxPicker = {
                    openDocumentLauncher.launch(
                      arrayOf(
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
                        "application/vnd.ms-powerpoint",
                        "*/*",
                      ),
                    )
                  },
                  onOpenSampleDeck = viewModel::openSamplePptxDeck,
                  onOpenRecent = viewModel::openRecentEntry,
                  onSelectSlide = viewModel::setSlideIndex,
                  onStartSlideshow = viewModel::startSlideshow,
                  onCopyError = viewModel::copyErrorToClipboard,
                  onInspectError = viewModel::openErrorDetail,
                  onDismissBanner = viewModel::dismissBannerAlert,
                  onNavigateDiagnostics = { viewModel.selectTab(MainTab.DIAGNOSTICS) },
                )
              MainTab.DIAGNOSTICS ->
                DiagnosticsScreen(
                  snapshot = healthSnapshot,
                  errors = systemErrors,
                  onRunDeepScan = viewModel::runDeepSystemScan,
                  onCopyError = viewModel::copyErrorToClipboard,
                  onCopyAllErrors = viewModel::copyAllErrorsToClipboard,
                  onClearAllErrors = viewModel::clearAllErrors,
                  onInspectError = viewModel::openErrorDetail,
                  onVerifyExceptionTrap = viewModel::verifyRealExceptionCapture,
                  onVerifyCorruptPptx = viewModel::verifyCorruptedPptxDetection,
                )
            }
          }
        }
      }
    }
  }

  selectedErrorDetail?.let { detail ->
    ErrorReportDetailSheet(
      error = detail,
      onCopy = { viewModel.copyErrorToClipboard(detail) },
      onMarkResolved = { viewModel.markErrorResolved(detail.id) },
      onDismiss = viewModel::closeErrorDetail,
    )
  }
}
