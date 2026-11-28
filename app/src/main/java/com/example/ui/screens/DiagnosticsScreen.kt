package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ErrorSeverity
import com.example.model.SystemErrorReport
import com.example.model.SystemHealthSnapshot

@Composable
fun DiagnosticsScreen(
  snapshot: SystemHealthSnapshot,
  errors: List<SystemErrorReport>,
  onRunDeepScan: () -> Unit,
  onCopyError: (SystemErrorReport) -> Unit,
  onCopyAllErrors: () -> Unit,
  onClearAllErrors: () -> Unit,
  onInspectError: (SystemErrorReport) -> Unit,
  onVerifyExceptionTrap: () -> Unit,
  onVerifyCorruptPptx: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Giám sát hệ thống thời gian thực",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Tự động phát hiện Crash, ANR, tràn RAM, quá nhiệt & Logcat",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = onRunDeepScan,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("run_scan_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Quét")
          }
        }
      }

      // Live Telemetry 2x2 Grid
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TelemetryCard(
              icon = Icons.Filled.Memory,
              label = "JVM Heap / RAM",
              value = "${snapshot.usedHeapMb}/${snapshot.maxHeapMb} MB (${snapshot.heapPercent}%)",
              subValue = "RAM trống: ${snapshot.deviceAvailMemMb} MB",
              progress = snapshot.heapPercent / 100f,
              isAlert = snapshot.heapPercent >= 85 || snapshot.isLowMemory,
              modifier = Modifier.weight(1f),
            )
            TelemetryCard(
              icon = Icons.Filled.Speed,
              label = "ANR Watchdog",
              value = "${snapshot.mainThreadLatencyMs} ms",
              subValue = if (snapshot.isMonitoringActive) "Đang bảo vệ Main Thread" else "Tạm dừng",
              progress = (snapshot.mainThreadLatencyMs / 2800f).coerceIn(0.03f, 1f),
              isAlert = snapshot.mainThreadLatencyMs >= 1500L,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TelemetryCard(
              icon = Icons.Filled.BatteryAlert,
              label = "Nhiệt độ & Pin",
              value = "${String.format("%.1f", snapshot.batteryTempC)}°C • ${snapshot.batteryPercent}%",
              subValue = snapshot.thermalStatusLabel,
              progress = (snapshot.batteryTempC / 55f).coerceIn(0.1f, 1f),
              isAlert = snapshot.batteryTempC >= 45f,
              modifier = Modifier.weight(1f),
            )
            TelemetryCard(
              icon = Icons.Filled.Storage,
              label = "Lưu trữ nội bộ",
              value = "${snapshot.storageAvailMb} MB trống",
              subValue = if (snapshot.storageAvailMb in 1..100) "Dung lượng thấp!" else "Đủ bộ nhớ giải mã",
              progress = null,
              isAlert = snapshot.storageAvailMb in 1..100,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Diagnostic self-test controls
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.BugReport,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Kiểm tra thực tế bộ phát hiện lỗi",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                "Chạy thử bẫy ngoại lệ hoặc nạp file .pptx hỏng thật để kiểm chứng bắt lỗi và sao chép thông báo.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = onVerifyExceptionTrap,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("verify_exception_button"),
              ) {
                Text("Thử bẫy ngoại lệ", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = onVerifyCorruptPptx,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("verify_corrupt_pptx_button"),
              ) {
                Text("Thử file .pptx hỏng", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }

      // Header for detected errors list
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Nhật ký lỗi hệ thống (${errors.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (errors.isNotEmpty()) {
              TextButton(
                onClick = onCopyAllErrors,
                modifier = Modifier.testTag("copy_all_errors_button"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Sao chép tất cả")
              }
              TextButton(onClick = onClearAllErrors) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Xóa")
              }
            }
          }
        }
      }

      if (errors.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(40.dp),
              )
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = "Chưa phát hiện lỗi nghiêm trọng",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  "SlideGuard đang theo dõi liên tục tiến trình, bộ nhớ, nhiệt độ và file PowerPoint. Mọi lỗi phát sinh sẽ tự động hiển thị tại đây cùng nút sao chép nhanh.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(errors, key = { it.id }) { report ->
          ErrorReportCard(
            report = report,
            onCopy = { onCopyError(report) },
            onInspect = { onInspectError(report) },
          )
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }
}

@Composable
private fun TelemetryCard(
  icon: ImageVector,
  label: String,
  value: String,
  subValue: String,
  progress: Float?,
  isAlert: Boolean,
  modifier: Modifier = Modifier,
) {
  val accent =
    if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        1.dp,
        if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
      ),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subValue,
        style = MaterialTheme.typography.bodySmall,
        color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (progress != null) {
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = { progress.coerceIn(0f, 1f) },
          color = accent,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
        )
      }
    }
  }
}

@Composable
private fun ErrorReportCard(
  report: SystemErrorReport,
  onCopy: () -> Unit,
  onInspect: () -> Unit,
) {
  val isWarning = report.severity == ErrorSeverity.WARNING
  val accentColor =
    when {
      report.isResolved -> MaterialTheme.colorScheme.secondary
      isWarning -> MaterialTheme.colorScheme.tertiary
      else -> MaterialTheme.colorScheme.error
    }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onInspect),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector =
              when {
                report.isResolved -> Icons.Filled.CheckCircle
                isWarning -> Icons.Filled.WarningAmber
                else -> Icons.Filled.ErrorOutline
              },
            contentDescription = report.severity.labelVi,
            tint = accentColor,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "${report.severity.labelVi} • #${report.id}",
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.Bold,
          )
        }
        Text(
          text = report.formattedTime(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = report.title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = report.summary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
      if (report.activeContext.isNotBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Ngữ cảnh: ${report.activeContext}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.secondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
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
          modifier = Modifier.testTag("copy_error_${report.id}"),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Sao chép thông báo", style = MaterialTheme.typography.labelMedium)
        }
        TextButton(onClick = onInspect) {
          Text("Xem Stack Trace")
        }
      }
    }
  }
}
