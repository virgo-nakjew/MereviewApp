package net.prototux.aare.ui.car

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import net.prototux.aare.Settings
import net.prototux.aare.service.ServiceReminderScheduler
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServiceReminderSection(settings: Settings) {
    val context = LocalContext.current.applicationContext
    var due by remember { mutableLongStateOf(settings.serviceDueDate) }
    var showPicker by remember { mutableStateOf(false) }
    val days = if (due > 0L) TimeUnit.MILLISECONDS.toDays(due - System.currentTimeMillis()).coerceAtLeast(0) else null
    val dateLabel = if (due > 0L) DateFormat.getDateInstance(DateFormat.MEDIUM).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(due)) else ""
    val label = when {
        due <= 0L -> "ยังไม่ได้กำหนดวันบำรุงรักษาครั้งถัดไป"
        due < System.currentTimeMillis() -> "เลยกำหนดบำรุงรักษาแล้ว · $dateLabel"
        days == 0L -> "ถึงกำหนดบำรุงรักษาวันนี้ · $dateLabel"
        else -> "กำหนดวันที่ $dateLabel · อีก $days วัน"
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (due > 0L && due <= System.currentTimeMillis()) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { showPicker = true }) { Text(if (due > 0L) "เปลี่ยนวันที่" else "กำหนดวันที่") }
            if (due > 0L) OutlinedButton(onClick = {
                due = 0L
                settings.serviceDueDate = 0L
                ServiceReminderScheduler.cancel(context)
            }) { Text("ล้าง") }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "ระบบจะแจ้งเตือนก่อนครบกำหนด 7 วัน และแจ้งอีกครั้งในวันครบกำหนด",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showPicker) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = if (due > 0L) due else System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        due = it
                        settings.serviceDueDate = it
                        ServiceReminderScheduler.schedule(context, it)
                    }
                    showPicker = false
                }) { Text("บันทึก") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("ยกเลิก") } },
        ) { DatePicker(state = picker) }
    }
}
