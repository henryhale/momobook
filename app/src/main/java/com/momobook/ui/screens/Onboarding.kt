package com.momobook.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.momobook.security.findFragmentActivity
import com.momobook.ui.components.EmptyState
import com.momobook.ui.components.MomoLogo
import com.momobook.ui.components.SearchField
import com.momobook.ui.theme.Brand
import com.momobook.ui.theme.MomoTheme
import kotlinx.coroutines.launch

enum class OnboardingStep { COUNTRIES, SMS, SYNC }

/**
 * A new user's way to the dashboard: choose countries, allow SMS, wait for the first scan. One screen whose header and
 * button stay put while the step in the middle slides. Dark in both themes.
 */
@Composable
fun OnboardingScreen(
    step: OnboardingStep,
    countries: List<CountryOption>,
    initialCountries: Set<String>,
    /** Android no longer shows the permission prompt: [onGrant] opens the phone's settings instead. */
    smsBlocked: Boolean,
    onCountries: (Set<String>) -> Unit,
    onBack: () -> Unit,
    onGrant: () -> Unit,
    onPaste: () -> Unit,
) {
    LightBarIcons()
    var chosen by rememberSaveable { mutableStateOf(initialCountries.toList()) }
    var showCountries by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = step == OnboardingStep.SMS, onBack = onBack)

    MomoTheme(dark = true) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Brand.Navy, MaterialTheme.colorScheme.background)))
                    .safeDrawingPadding().padding(horizontal = 24.dp),
            ) {
                Header(step, onBack)
                AnimatedContent(
                    step, Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir } + fadeOut())
                    },
                    label = "onboarding",
                ) { s ->
                    when (s) {
                        OnboardingStep.COUNTRIES -> CountriesStep(countries.filter { it.code in chosen }) { showCountries = true }
                        OnboardingStep.SMS -> SmsStep(smsBlocked)
                        OnboardingStep.SYNC -> SyncStep()
                    }
                }
                when (step) {
                    OnboardingStep.COUNTRIES ->
                        if (chosen.isEmpty()) MainButton("Choose a country") { showCountries = true }
                        else MainButton("Continue") { onCountries(chosen.toSet()) }
                    OnboardingStep.SMS -> {
                        MainButton(if (smsBlocked) "Open settings" else "Allow SMS access", onClick = onGrant)
                        TextButton(onClick = onPaste, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) {
                            Text("Paste a message instead", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OnboardingStep.SYNC -> Unit
                }
            }
            if (showCountries) CountrySheet(countries, initialCountries, chosen, onChange = { chosen = it }, onDismiss = { showCountries = false })
        }
    }
}

@Composable
private fun Header(step: OnboardingStep, onBack: () -> Unit) {
    val count = OnboardingStep.entries.size
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (step == OnboardingStep.SMS) {
            IconButton(onClick = onBack, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to countries") }
        } else {
            MomoLogo(size = 36.dp)
        }
        Spacer(Modifier.weight(1f))
        Text("Step ${step.ordinal + 1} of $count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(
                Modifier.weight(1f).height(4.dp).clip(CircleShape)
                    .background(if (i <= step.ordinal) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .16f))
            )
        }
    }
}

@Composable
private fun Heading(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(8.dp))
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun MainButton(label: String, onClick: () -> Unit) {
    Button(
        onClick, Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun CountriesStep(chosen: List<CountryOption>, onChoose: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
        Text("Welcome to MomoBook", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        Heading("Where do you use mobile money or a bank?", "Add every country you have a SIM or bank account in.")
        Surface(onClick = onChoose, shape = RoundedCornerShape(18.dp), color = Color.White.copy(alpha = .08f)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Public, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(16.dp))
                Text(
                    chosen.joinToString { it.name }.ifEmpty { "Choose a country" },
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground,
                )
                if (chosen.isNotEmpty()) {
                    Spacer(Modifier.width(12.dp))
                    Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** Every supported country, searchable. Ticks apply right away, so swiping the sheet down keeps them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountrySheet(
    countries: List<CountryOption>, first: Set<String>, chosen: List<String>,
    onChange: (List<String>) -> Unit, onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    // The SIM's country on top.
    val found = remember(countries, first, query) { countries.sortedByDescending { it.code in first }.search(query) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        // A fixed height, so the sheet doesn't jump as the results change.
        Column(Modifier.fillMaxHeight(.9f).imePadding().padding(horizontal = 20.dp)) {
            Text("Choose countries", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, "Search country or bank")
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f)) {
                if (found.isEmpty()) EmptyState(Icons.Rounded.SearchOff, "Nothing found", "Try another country, network or bank.")
                else LazyColumn { items(found, key = { it.code }) { c ->
                    val on = c.code in chosen
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .toggleable(on, role = Role.Checkbox) { onChange(if (it) chosen + c.code else chosen - c.code) }
                            .padding(horizontal = 4.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                c.providers, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Checkbox(on, onCheckedChange = null)
                    }
                } }
            }
            MainButton("Done") { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
        }
    }
}

@Composable
private fun SmsStep(blocked: Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
        Heading("Let MomoBook read your money SMS", "Your journal is made from the messages your network and bank send you.")
        Feature(Icons.Rounded.Sms, "Only money messages", "Personal messages are skipped and never saved.")
        Feature(Icons.Rounded.Lock, "Stays on your phone", "Your messages and journal are never uploaded.")
        Feature(Icons.Rounded.History, "Keeps your history", "Entries stay in your journal even if you delete the SMS.")
        if (blocked) {
            Spacer(Modifier.height(12.dp))
            Text(
                "SMS access is turned off. Open settings, then tap Permissions, SMS and Allow.",
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun SyncStep() {
    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Heading("Building your journal", "Reading your money SMS. This can take a moment the first time.")
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(56.dp)) }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .08f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** White status and navigation bar icons while a screen that is dark in both themes is shown. */
@Composable
private fun LightBarIcons() {
    val view = LocalView.current
    val window = LocalContext.current.findFragmentActivity()?.window ?: return
    val lightTheme = MaterialTheme.colorScheme.background.luminance() > .5f
    fun darkIcons(on: Boolean) = WindowCompat.getInsetsController(window, view).run {
        isAppearanceLightStatusBars = on
        isAppearanceLightNavigationBars = on
    }
    // Not in the DisposableEffect: that would run before MainActivity's LaunchedEffect, which sets the theme's icons.
    LaunchedEffect(lightTheme) { darkIcons(false) }
    DisposableEffect(lightTheme) { onDispose { darkIcons(lightTheme) } }
}
