package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ErrorSeverity
import com.example.model.SystemErrorReport
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CriticalErrorAlertBanner(
  error: SystemErrorReport,
  onCopy: () -> Unit,
  onInspect: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isWarning = error.severity == ErrorSeverity.WARNING
  val containerColor =
    if (isWarning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
  val contentColor =
    if (isWarning) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
  val accentColor =
    if (isWarning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onInspect)
        .testTag("critical_error_banner"),
    shape = RoundedCornerShape(18.dp),
    color = containerColor,
    border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.75f)),
    tonalElevation = 6.dp,
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = if (isWarning) Icons.Filled.WarningAmber else Icons.Filled.ErrorOutline,
            contentDescription = error.severity.labelVi,
            tint = accentColor,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = error.severity.labelVi,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.Bold,
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Đóng cảnh báo",
            tint = contentColor,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Text(
        text = error.title,
        style = MaterialTheme.typography.titleSmall,
        color = contentColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = error.summary,
        style = MaterialTheme.typography.bodySmall,
        color = contentColor.copy(alpha = 0.9f),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onCopy,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = accentColor,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("banner_copy_error_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Sao chép thông báo", style = MaterialTheme.typography.labelMedium)
        }
        TextButton(onClick = onInspect) {
          Text("Xem chi tiết", color = contentColor)
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErrorReportDetailSheet(
  error: SystemErrorReport,
  onCopy: () -> Unit,
  onMarkResolved: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.ErrorOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(26.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${error.severity.labelVi} • #${error.id}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
          )
          Text(
            text = error.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = error.summary,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Spacer(modifier = Modifier.height(14.dp))
      MetaInfoBlock(label = "Phân loại", value = error.category.labelVi)
      MetaInfoBlock(label = "Thời gian", value = error.formattedTime())
      if (error.activeContext.isNotBlank()) {
        MetaInfoBlock(label = "Ngữ cảnh", value = error.activeContext)
      }
      MetaInfoBlock(label = "Thiết bị", value = error.deviceInfo)
      MetaInfoBlock(label = "Bộ nhớ", value = error.memorySnapshot)

      if (error.technicalDetails.isNotBlank() || error.stackTrace.isNotBlank()) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "Báo cáo kỹ thuật & Stack Trace (có thể chọn từng dòng)",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.background)
              .padding(12.dp)
              .horizontalScroll(rememberScrollState()),
        ) {
          SelectionContainer {
            Text(
              text =
                buildString {
                  if (error.technicalDetails.isNotBlank()) {
                    appendLine(error.technicalDetails)
                    appendLine()
                  }
                  if (error.stackTrace.isNotBlank()) {
                    append(error.stackTrace)
                  }
                }.trim(),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onCopy,
          modifier = Modifier.weight(1f).testTag("sheet_copy_report_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Sao chép thông báo")
        }
        if (!error.isResolved) {
          OutlinedButton(
            onClick = {
              onMarkResolved()
              onDismiss()
            },
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              Icons.Filled.CheckCircle,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Đã xử lý")
          }
        }
      }
      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}

@Composable
private fun MetaInfoBlock(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "$label:",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.width(84.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
  }
}
