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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
 * A new user's way to the dashboard: choose countries, allow SMS, wait for the first scan. One idea and one button per
 * step. The buttons stay put while the content above them scrolls. Dark in both themes.
 */
@Composable
fun OnboardingScreen(
    step: OnboardingStep,
    countries: List<CountryOption>,
    initialCountries: Set<String>,
    /** Android no longer shows the permission prompt: [onGrant] opens the phone's settings instead. */
    smsBlocked: Boolean,
    /** Messages done and their total, or null while the inbox is being read. */
    progress: () -> Pair<Int, Int>?,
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
                    // Centred when it fits, scrolls when it doesn't.
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when (s) {
                            OnboardingStep.COUNTRIES -> CountriesStep(countries.filter { it.code in chosen }) { showCountries = true }
                            OnboardingStep.SMS -> SmsStep(smsBlocked)
                            OnboardingStep.SYNC -> SyncStep(progress)
                        }
                    }
                }
                when (step) {
                    OnboardingStep.COUNTRIES ->
                        if (chosen.isEmpty()) MainButton("Choose a country") { showCountries = true }
                        else MainButton("Continue") { onCountries(chosen.toSet()) }
                    OnboardingStep.SMS -> {
                        MainButton(if (smsBlocked) "Open settings" else "Allow SMS access", onClick = onGrant)
                        TextButton(onClick = onPaste, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) {
                            Text("Paste a message", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp).semantics { contentDescription = "Step ${step.ordinal + 1} of $count" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(count) { i ->
            Box(
                Modifier.weight(1f).height(4.dp).clip(CircleShape)
                    .background(if (i <= step.ordinal) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .16f))
            )
        }
    }
    // Keeps its height on every step, so the content doesn't jump.
    Box(Modifier.height(56.dp), contentAlignment = Alignment.CenterStart) {
        if (step == OnboardingStep.SMS) {
            IconButton(onClick = onBack, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to countries") }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)

@Composable
private fun Body(text: String) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

@Composable
private fun MainButton(label: String, onClick: () -> Unit) {
    Button(
        onClick, Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun CountriesStep(chosen: List<CountryOption>, onChoose: () -> Unit) {
    MomoLogo(size = 72.dp)
    Spacer(Modifier.height(24.dp))
    Title("See where your money goes")
    Spacer(Modifier.height(12.dp))
    Body("Add every country you have a SIM or bank account in.")
    Spacer(Modifier.height(24.dp))
    Surface(onClick = onChoose, shape = RoundedCornerShape(18.dp), color = Color.White.copy(alpha = .08f)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                chosen.joinToString { it.name }.ifEmpty { "Choose a country" },
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.width(12.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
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
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .08f)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Sms, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary) }
    Spacer(Modifier.height(24.dp))
    Title("Your transactions, organised")
    Spacer(Modifier.height(12.dp))
    Body(
        if (blocked) "SMS access is off. In settings, open Permissions and allow SMS."
        else "MomoBook reads the messages your network and bank send you. Nothing leaves your phone."
    )
}

@Composable
private fun SyncStep(progress: () -> Pair<Int, Int>?) {
    val done = progress()?.let { (n, total) -> n.toFloat() / total }
    val bar = Modifier.fillMaxWidth().height(8.dp)
    // Blank, not missing, while the inbox is read: the bar stays where it is.
    Text(done?.let { "${(it * 100).toInt()}%" } ?: " ", style = MaterialTheme.typography.displaySmall)
    Spacer(Modifier.height(16.dp))
    if (done == null) LinearProgressIndicator(bar) else LinearProgressIndicator({ done }, bar)
    Spacer(Modifier.height(24.dp))
    Title("Building your journal")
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
