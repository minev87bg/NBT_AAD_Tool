package com.nbtaad.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.nbtaad.editor.data.ThemeMode
import com.nbtaad.editor.env.ConfigParser
import com.nbtaad.editor.env.CustomOption
import com.nbtaad.editor.env.EnvCheck
import com.nbtaad.editor.env.Opt

internal val Green = Color(0xFF2E7D32)
internal val Red = Color(0xFFC62828)
internal val Amber = Color(0xFFC77700)

/** The blue of the "Change a setting" tile's icon on the choice page: the accent of the settings page. */
internal val SettingsBlue = Color(0xFF5B93F0)

/**
 * The settings page's buttons, headings, links and separators take the blue of its tile's icon instead of the app's
 * green, so it is recognised as the page of that tile. On the light theme a deeper blue keeps the text readable.
 */
@Composable
internal fun SettingsTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val dark = base.background.luminance() < 0.5f
    val scheme = if (dark) {
        base.copy(
            primary = SettingsBlue, onPrimary = Color(0xFF0D1117),
            primaryContainer = Color(0xFF1B2F4A), onPrimaryContainer = Color(0xFFCFE5FF),
            secondaryContainer = Color(0xFF1B2F4A), onSecondaryContainer = Color(0xFFCFE5FF),
            surfaceTint = SettingsBlue,
        )
    } else {
        base.copy(
            primary = Color(0xFF2F63C0), onPrimary = Color.White,
            primaryContainer = Color(0xFFD9E6FF), onPrimaryContainer = Color(0xFF0D2A57),
            secondaryContainer = Color(0xFFD9E6FF), onSecondaryContainer = Color(0xFF0D2A57),
            surfaceTint = Color(0xFF2F63C0),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** The accent of the Add-ons page and every page under it: a soft violet that is easy on the eye on the dark theme. */
internal val AddOnViolet = Color(0xFFB9A3F0)

/** Like [SettingsTheme], for the Add-ons page and the pages that open from it (the tile, the menu look). */
@Composable
internal fun AddOnsTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val dark = base.background.luminance() < 0.5f
    val scheme = if (dark) {
        base.copy(
            primary = AddOnViolet, onPrimary = Color(0xFF1A1330),
            primaryContainer = Color(0xFF3A2F63), onPrimaryContainer = Color(0xFFE6DEFF),
            secondaryContainer = Color(0xFF3A2F63), onSecondaryContainer = Color(0xFFE6DEFF),
            surfaceTint = AddOnViolet,
        )
    } else {
        base.copy(
            primary = Color(0xFF6B4FBB), onPrimary = Color.White,
            primaryContainer = Color(0xFFE9E2FF), onPrimaryContainer = Color(0xFF2A1B5C),
            secondaryContainer = Color(0xFFE9E2FF), onSecondaryContainer = Color(0xFF2A1B5C),
            surfaceTint = Color(0xFF6B4FBB),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun App(vm: MainViewModel) {
    Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
        Box(Modifier.fillMaxSize()) {
            when (vm.screen) {
                Screen.PLATFORM -> PlatformScreen(vm)
                Screen.HUB -> HubScreen(vm)
                Screen.HUB_NBT1 -> JjAaTheme { HubNbt1Screen(vm) }
                Screen.HUB_MGU -> JjAaTheme { HubMguScreen(vm) }
                Screen.OPTIONS -> SettingsTheme { OptionsScreen(vm) }
                Screen.INSTALL -> InstallTheme { InstallScreen(vm) }
                Screen.EXPERIMENTAL -> ExperimentalScreen(vm)
                Screen.CONTRIBUTE -> ContributeScreen(vm)
                Screen.WIZARD -> WizardScreen(vm)
                Screen.TILE -> AddOnsTheme { TileScreen(vm) }
                Screen.MENULOOK -> AddOnsTheme { MenuLookScreen(vm) }
                Screen.ADDONS -> AddOnsTheme { AddOnsScreen(vm) }
                Screen.PREPARE -> PrepareTheme { PrepareScreen(vm) }
                Screen.SIGNING_TOOLS -> PrepareTheme { SigningToolsScreen(vm) }
                Screen.JJ_AA -> JjAaTheme { JjAaScreen(vm) }
            }
            ThemeToggle(vm, Modifier.align(Alignment.TopStart).padding(4.dp))
            Column(
                Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 12.dp),
                horizontalAlignment = Alignment.End,
            ) {
                MoreMenu(vm, Modifier)
                Text(
                    "v${vm.appVersion}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, end = 2.dp),
                )
            }
        }
        if (vm.showLog) AppLogDialog(vm)
        if (vm.askDongle) DongleDialog(vm)
        if (vm.connectDialog) ConnectAgainDialog(vm)
        if (vm.showUpdateDialog) UpdateAvailableDialog(vm)
        if (vm.manualDialog) ManualDialog(vm)
        if (vm.probeDialog) ProbeDialog(vm)
        if (vm.resetWindowOpen) ResetWindowDialog(vm)
        if (vm.connectionStatusDialog) ConnectionStatusDialog(vm)
    }
}

/**
 * "Vehicle X, head unit Y" (or "No vehicle connected"): the one place this is worded, so every platform's hub -
 * EVO's, the original NBT's, MGU's - says the same thing about the same two pieces of shared state ([MainViewModel.detect]
 * doesn't belong to any one platform). Used to read the same on every hub, not just Sq00ky's EVO one.
 */
@Composable
internal fun ConnectionStatusLine(vm: MainViewModel) {
    Text(
        if (vm.detect.hu == null && vm.detect.vin == null) "No vehicle connected: you can still look around"
        else "Vehicle ${vm.detect.vin ?: "(VIN unknown)"}, head unit ${vm.detect.hu ?: "?"}",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Opens [AppLogDialog], which is already shown at the root of [App] regardless of [MainViewModel.screen] - this
 * button is the part that was missing from the original-NBT and MGU hubs, so the log was only ever reachable from
 * Sq00ky's EVO hub. */
@Composable
internal fun AppLogButton(vm: MainViewModel) {
    TextButton(onClick = { vm.showLog = true }) { Text("app log", fontSize = 12.sp) }
}

/** What the app writes down about its work (for finding out what went wrong): save it to a file and send it along. */
@Composable
internal fun AppLogDialog(vm: MainViewModel) {
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.saveLogTo(uri)
    }
    AlertDialog(
        onDismissRequest = { vm.showLog = false; vm.logNote = "" },
        title = { Text("App log") },
        text = {
            Column {
                Text(
                    "The app writes down what it does (detection, SSH steps, errors) on this phone: ${vm.logSizeText()} " +
                        "now. When something goes wrong, save it to a file and send that file along. The VIN is hidden in it.",
                    fontSize = 13.sp,
                )
                if (vm.logNote.isNotBlank()) {
                    Text(vm.logNote, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { saver.launch(vm.suggestedLogName()) }) { Text("Save to file") } },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.clearLog() }) { Text("Clear") }
                TextButton(onClick = { vm.showLog = false; vm.logNote = "" }) { Text("Close") }
            }
        },
    )
}

/** Small corner control cycling Theme Auto (follows the phone) -> Theme White -> Theme Dark -> Theme Auto. */
@Composable
private fun ThemeToggle(vm: MainViewModel, modifier: Modifier) {
    val label = when (vm.themeMode) {
        ThemeMode.SYSTEM -> "Theme Auto"
        ThemeMode.LIGHT -> "Theme White"
        ThemeMode.DARK -> "Theme Dark"
    }
    // a soft backing, so text scrolling underneath it does not run into the label
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
    ) {
        TextButton(
            onClick = { vm.cycleTheme() },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp),
        ) {
            Text(label, fontSize = 12.sp)
        }
    }
}

// =========================================================================
// Shared with the Hub page (the app's home page)
// =========================================================================

/** The three dots at the top right, next to [ThemeToggle] - shown over every screen from [App], not just one
 *  platform's hub, the same tools regardless of whether EVO, the original NBT or MGU is the one connected. */
@Composable
internal fun MoreMenu(vm: MainViewModel, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val dot = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(width = 4.dp, height = 18.dp)) {
                val r = 2.dp.toPx()
                for (i in 0..2) drawCircle(dot, radius = r, center = Offset(size.width / 2f, r + i * (size.height - 2 * r) / 2f))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Detect HU") }, onClick = { open = false; vm.detectCarNow() })
            DropdownMenuItem(text = { Text("Connection status") }, onClick = { open = false; vm.connectionStatusDialog = true })
            DropdownMenuItem(text = { Text("App log") }, onClick = { open = false; vm.showLog = true })
            DropdownMenuItem(text = { Text("Manual IPs") }, onClick = { open = false; vm.manualDialog = true })
            DropdownMenuItem(text = { Text("Port probe") }, onClick = { open = false; vm.openProbe() })
            DropdownMenuItem(text = { Text("Reset") }, onClick = { open = false; vm.openResetWindow() })
        }
    }
}

/**
 * "Connection status" from the 3-dot menu: everything [MainViewModel.detect] knows right now, in one place, on
 * whatever screen that was needed from - not just the line each hub already shows for its own platform.
 */
@Composable
internal fun ConnectionStatusDialog(vm: MainViewModel) {
    val d = vm.detect
    AlertDialog(
        onDismissRequest = { vm.connectionStatusDialog = false },
        title = { Text("Connection status") },
        text = {
            Column {
                StatusRow("Vehicle found", if (d.carFound) "Yes" else "No")
                StatusRow("VIN", d.vin ?: "unknown")
                StatusRow("Gateway (ZGW)", d.zgw ?: "unknown")
                StatusRow("Head unit", d.hu ?: "unknown")
                StatusRow("SSH", if (d.ssh) "Open" else "Not open (or not checked yet)")
                if (d.viaCarWifi) StatusRow("Reached via", "the car's own Android Auto WiFi (no gateway on that network)")
                if (d.pfBlocked) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Android Auto answers on the car's own WiFi, but the head unit's packet filter is blocking SSH there.",
                        fontSize = 12.sp,
                        color = Amber,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.connectionStatusDialog = false }) { Text("Close") } },
    )
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(value, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.4f))
    }
}

/**
 * Reset, from the 3-dot menu: the same gateway-only reset as the buttons elsewhere in the app, but with each step
 * listed as its own console line (red dot when it did not work) - see [MainViewModel.resetHeadUnitWindow]. This is
 * the place to see exactly what was found and sent, instead of only the last status line.
 */
@Composable
internal fun ResetWindowDialog(vm: MainViewModel) {
    AlertDialog(
        onDismissRequest = { vm.closeResetWindow() },
        title = { Text("Reset head unit") },
        text = {
            Column {
                Text(
                    "Looks for the vehicle, then resets it through its gateway (ZGW). If there is no gateway to " +
                        "send it to, nothing is tried - asking the head unit's own shell to restart has been " +
                        "retired as too risky. What was found and done is listed below.",
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { vm.resetHeadUnitWindow() }, enabled = !vm.resetWindowBusy) {
                    Text(if (vm.resetWindowBusy) "RESETTING…" else "RESET HU")
                }
                Spacer(Modifier.height(10.dp))
                WriteLogConsole(vm.resetWindowLog, maxHeight = 260.dp)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.closeResetWindow() }, enabled = !vm.resetWindowBusy) { Text("Close") }
        },
    )
}

/**
 * The port probe: with Android Auto running, which ports of the head unit answer on the phone's WiFi? It only tries to
 * open connections and closes them again. The result is shown here and written to the app log (Probe).
 */
@Composable
internal fun ProbeDialog(vm: MainViewModel) {
    AlertDialog(
        onDismissRequest = { if (!vm.probeBusy) vm.closeProbe() },
        title = { Text("Port probe", fontSize = 18.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (vm.probeText.isEmpty()) {
                    Text(
                        "Start Android Auto first, so the vehicle's screen shows it and the phone is on the vehicle's WiFi. " +
                            "Then press QUICK (ports up to 10000, about a minute) or FULL (every port, a few minutes).\n\n" +
                            "It only looks: it tries to open connections to the head unit and closes them again. " +
                            "It sends nothing and changes nothing. Android Auto may reconnect once while it runs.",
                        fontSize = 12.sp,
                    )
                } else {
                    Text(vm.probeText, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                if (vm.probeBusy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = {
            if (vm.probeBusy) {
                TextButton(onClick = { vm.stopProbe() }) { Text("STOP") }
            } else {
                Row {
                    TextButton(onClick = { vm.startProbe(false) }) { Text("QUICK") }
                    TextButton(onClick = { vm.startProbe(true) }) { Text("FULL") }
                }
            }
        },
        dismissButton = { TextButton(onClick = { vm.closeProbe() }) { Text("CLOSE") } },
    )
}

/** Is there a newer version of this app on GitHub? One tap downloads it and hands it to Android's installer. */
@Composable
internal fun UpdateBanner(vm: MainViewModel) {
    val offer = vm.updateOffer
    val installNote = vm.installMessage
    val msg = installNote ?: vm.updateMessage
    val updated = vm.updatedNote
    if (msg.isBlank() && offer == null && updated.isBlank()) return
    val busy = vm.updatePhase == UpdatePhase.DOWNLOADING
    val color = when {
        installNote != null || vm.updatePhase == UpdatePhase.FAILED -> Amber
        vm.updatePhase == UpdatePhase.AVAILABLE || busy -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Spacer(Modifier.height(6.dp))
    if (updated.isNotBlank()) {
        // shown for a few minutes after the app was replaced by a newer version: the update worked
        Text(
            updated,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
    Text(
        msg,
        fontSize = 12.sp,
        color = color,
        fontWeight = if (offer != null) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = TextAlign.Center,
    )
    if (busy) {
        LinearProgressIndicator(
            progress = { vm.updateProgress },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
    if (offer != null && !busy) {
        if (offer.notes.isNotBlank()) {
            Text(
                offer.notes,
                fontSize = 11.sp,
                maxLines = 7,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text(
            "While it updates, the app closes. Open it again afterwards, the new version is then ready.",
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
        Button(onClick = { vm.startUpdate() }, modifier = Modifier.padding(top = 4.dp)) { Text("Update App") }
    }
}

/**
 * A new version is ready: shown as a popup (gated by [MainViewModel.showUpdateDialog]) so it is not missed on the Hub
 * page further down, instead of only the quiet [UpdateBanner] down there. Stays up through the download and a failed
 * attempt, so pressing UPDATE does not look like it closed the dialog for no reason; "Later" leaves it for next time,
 * in the banner.
 */
@Composable
internal fun UpdateAvailableDialog(vm: MainViewModel) {
    val offer = vm.updateOffer ?: return
    val busy = vm.updatePhase == UpdatePhase.DOWNLOADING
    val failed = vm.updatePhase == UpdatePhase.FAILED
    AlertDialog(
        onDismissRequest = { if (!busy) vm.dismissUpdateDialog() },
        title = { Text("Update available") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(
                    offer.title.takeIf { it.isNotBlank() && it != offer.tag }?.let { "${offer.tag} — $it" } ?: offer.tag,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Installed: v${vm.appVersion}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (offer.notes.isNotBlank()) {
                    Text(offer.notes, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Text(vm.updateMessage, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    LinearProgressIndicator(progress = { vm.updateProgress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                } else if (failed) {
                    Text(vm.updateMessage, fontSize = 12.sp, color = Amber, modifier = Modifier.padding(top = 10.dp))
                } else {
                    Text(
                        "While it updates, the app closes. Open it again afterwards, the new version is then ready.",
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            if (!busy) TextButton(onClick = { vm.startUpdate() }) { Text(if (failed) "Try again" else "Update") }
        },
        dismissButton = {
            if (!busy) TextButton(onClick = { vm.dismissUpdateDialog() }) { Text("Later") }
        },
    )
}

@Composable
internal fun ManualDialog(vm: MainViewModel) {
    var zgw by remember { mutableStateOf(vm.detect.zgw ?: "") }
    var hu by remember { mutableStateOf(vm.detect.hu ?: "") }
    AlertDialog(
        onDismissRequest = { vm.manualDialog = false },
