package com.nbtaad.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// =========================================================================
// Platform: the app's own front door. Nothing else needs to know which head unit generation this is
// until this page has decided - NBT EVO opens today's full hub (Screen.HUB, unchanged: Prepare headunit,
// Install, Change a setting, Add-ons and the community page are all EVO/NBT-AAD-specific), the older,
// original NBT opens a small hub of its own (Screen.HUB_NBT1) with just its one relevant feature,
// installing Android Auto / CarPlay.
//
// CHECK PLATFORM reads the head unit's live bootloader id over UDS (see net/PlatformCheck.kt); if that
// can't be read (no gateway, no answer), the person picks by hand instead.
// =========================================================================

@Composable
fun PlatformScreen(vm: MainViewModel) {
    // Only the app's first launch jumps straight into the matching hub on its own; a later visit to this page -
    // "switch platform", basically - still scans, but only blinks the answer (see suggestedPlatform) and leaves
    // the actual choice to a tap, so coming back here to change platforms never immediately bounces you back out.
    LaunchedEffect(Unit) {
        if (!vm.platformBusy) vm.checkPlatform()
    }
    var blinkOn by remember { mutableStateOf(false) }
    LaunchedEffect(vm.suggestedPlatform) {
        if (vm.suggestedPlatform == null) return@LaunchedEffect
        val until = System.currentTimeMillis() + 2000
        while (System.currentTimeMillis() < until) {
            blinkOn = !blinkOn
            delay(250)
        }
        blinkOn = false
        vm.clearSuggestedPlatform()
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(72.dp))
        Text("NBT AAD Tool", fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            "Works for NBT EVO (2015.09+), the older, original NBT (2012/07-2015/09), and - newly, early support - " +
                "iDrive 7/8 (MGU) - from different projects, since these head units are not compatible with each other.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Check platform", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                if (vm.platformMessage.isNotEmpty()) {
                    Text(
                        vm.platformMessage,
                        fontSize = 12.sp,
                        color = if (vm.platformError) Red else Color.Unspecified,
                    )
                }
                if (vm.platformBusy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { vm.checkPlatform() },
                    enabled = !vm.platformBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("CHECK PLATFORM") }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Or pick it yourself, if you already know which you have:",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    PlatformPickButton(
                        label = "NBT EVO",
                        lit = blinkOn && vm.suggestedPlatform == Platform.EVO,
                        enabled = !vm.platformBusy,
                        onClick = { vm.choosePlatform(Platform.EVO) },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    PlatformPickButton(
                        label = "Original NBT",
                        lit = blinkOn && vm.suggestedPlatform == Platform.ORIGINAL_NBT,
                        enabled = !vm.platformBusy,
                        onClick = { vm.choosePlatform(Platform.ORIGINAL_NBT) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                PlatformPickButton(
                    label = "iDrive 7/8 (MGU)",
                    lit = blinkOn && vm.suggestedPlatform == Platform.MGU,
                    enabled = !vm.platformBusy,
                    onClick = { vm.choosePlatform(Platform.MGU) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** One of the three manual picks. [lit] is the 2-second blink (see [PlatformScreen]) saying "this is what the
 * unrequested scan found" - a hint, not a selection; tapping any of the three is still what actually chooses. */
@Composable
private fun PlatformPickButton(label: String, lit: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = if (lit) {
            ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
        } else {
            ButtonDefaults.outlinedButtonColors()
        },
    ) { Text(label, fontSize = 13.sp, fontWeight = if (lit) FontWeight.Bold else FontWeight.Normal) }
}

// =========================================================================
// The original (non-Evo) NBT's own small hub: one feature, Install Android Auto / CarPlay.
// =========================================================================

@Composable
fun HubNbt1Screen(vm: MainViewModel) {
    BackHandler { vm.switchPlatform() } // back = the platform choice, not out of the app
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(64.dp))
        Text("NBT Android Auto", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            "The original, non-Evo NBT (2012/07-2015/09)",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConnectionStatusLine(vm)
        TextButton(onClick = { vm.switchPlatform() }, contentPadding = PaddingValues(0.dp)) {
            Text("Not this? Switch platform", fontSize = 11.sp)
        }
        Spacer(Modifier.height(20.dp))
        NbtOneTile(
            title = "Install Android Auto / CarPlay",
            subtitle = "JayJay3071's package",
            info = "Gets its releases from GitHub (or a file already on the phone) and installs over SSH, the same " +
                "way its own installer does.",
        ) { vm.chooseJjAa() }
        Spacer(Modifier.height(8.dp))
        AppLogButton(vm)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun NbtOneTile(title: String, subtitle: String, info: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        Column {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
            Spacer(Modifier.height(8.dp))
            Text(info, fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
        }
    }
}
