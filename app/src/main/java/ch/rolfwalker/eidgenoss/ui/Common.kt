package ch.rolfwalker.eidgenoss.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/** Blatt von unten (wie die iOS-Sheets), im Tisch-Design. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, full: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = Theme.sheet,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) },
    ) {
        Box(Modifier.fillMaxWidth().then(if (full) Modifier.fillMaxHeight(0.95f) else Modifier)) {
            TableBackground(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars), content = content)
        }
    }
}

@Composable
fun ConfirmDialog(title: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, cancel: String = "Abbrechen") {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Theme.sheet,
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm, color = Theme.negative, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onDismiss) { Text(cancel, color = Color.White) } },
    )
}

private fun nearbyPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.NEARBY_WIFI_DEVICES,
    )
    Build.VERSION.SDK_INT >= 31 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION,
    )
    else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

/** Fragt die für Nearby nötigen Berechtigungen an und ruft danach [onGranted] auf. */
@Composable
fun NearbyPermissionGate(onGranted: () -> Unit, onDenied: () -> Unit) {
    val ctx = LocalContext.current
    val perms = remember { nearbyPermissions() }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) onGranted() else denied = true
    }
    LaunchedEffect(Unit) {
        if (perms.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }) onGranted()
        else launcher.launch(perms)
    }
    if (denied) {
        AlertDialog(
            onDismissRequest = onDenied,
            containerColor = Theme.sheet,
            title = { Text("Berechtigung nötig", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Für Spiele in der Nähe braucht Eidgenoss Zugriff auf Geräte in der Nähe (Bluetooth und WLAN). " +
                        "Du kannst die Berechtigung in den Android-Einstellungen der App erteilen.",
                    color = Color.White.copy(alpha = 0.85f),
                )
            },
            confirmButton = { TextButton(onDenied) { Text("OK", color = Theme.gold) } },
        )
    }
}

@Suppress("unused")
private val pad = 0.dp
