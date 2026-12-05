package ch.rolfwalker.eidgenoss.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ch.rolfwalker.eidgenoss.update.Updater
import kotlinx.coroutines.launch

/** Abschnitt «App-Update» in den Einstellungen. */
@Composable
fun UpdateSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(Updater.canInstall(ctx)) }
    // nach der Rückkehr aus den Android-Einstellungen neu prüfen
    LifecycleResumeEffect(Unit) {
        allowed = Updater.canInstall(ctx)
        onPauseOrDispose { }
    }
    val dim = Color.White.copy(alpha = 0.75f)

    @Composable
    fun action(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) =
        GlassButton(onClick, compact = true) { LabelContent(text, icon, 15.sp, FontWeight.SemiBold) }

    Column(Modifier.fillMaxWidth().panel(16.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("App-Update")
        T("Installiert: ${Updater.currentVersion}", 13.sp, color = dim)
        when (val st = Updater.state) {
            Updater.State.Idle, Updater.State.UpToDate -> {
                T(if (st == Updater.State.UpToDate) "Eidgenoss ist auf dem neuesten Stand." else "Neue Versionen werden von GitHub geladen.", 14.sp, color = dim)
                action("Nach Updates suchen", Icons.Filled.Refresh) { scope.launch { Updater.check(ctx, force = true) } }
            }
            Updater.State.Checking -> T("Suche nach Updates …", 14.sp, color = dim)
            is Updater.State.Available -> {
                T("Neue Version ${st.release.tag.removePrefix("v")} verfügbar.", 15.sp, FontWeight.Bold, Theme.gold)
                if (st.release.notes.isNotBlank()) T(st.release.notes, 13.sp, color = dim, maxLines = 6)
                if (allowed) {
                    PrimaryButton({ scope.launch { Updater.downloadAndInstall(ctx, st.release) } }, compact = true) {
                        LabelContent("Herunterladen und installieren", Icons.Filled.SystemUpdate, 16.sp)
                    }
                } else {
                    T("Erlaube Eidgenoss einmalig, Apps zu installieren.", 13.sp, color = dim)
                    action("Installieren erlauben", Icons.Filled.SystemUpdate) { Updater.openInstallPermission(ctx) }
                }
            }
            is Updater.State.Downloading -> {
                T("Wird geladen … ${(st.progress * 100).toInt()} %", 14.sp, color = dim)
                LinearProgressIndicator(progress = { st.progress }, color = Theme.gold, modifier = Modifier.fillMaxWidth())
            }
            is Updater.State.Installing -> T("Installation läuft – bitte bestätigen.", 14.sp, color = dim)
            is Updater.State.Failed -> {
                T(st.message, 14.sp, color = Theme.negative)
                action("Erneut versuchen", Icons.Filled.Refresh) { scope.launch { Updater.check(ctx, force = true) } }
            }
        }
    }
}
