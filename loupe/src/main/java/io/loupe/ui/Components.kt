@file:OptIn(ExperimentalMaterial3Api::class)

package io.loupe.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.loupe.internal.HttpTransaction

/** Loupe's own colour (bubble, launcher icon), used here for things that can be tapped. */
private val Indigo = Color(0xFF4F46E5)

// Status colours. Everything else stays neutral, so a failed request is what stands out on a screen.
// Each has a lighter variant for dark mode: the light ones are too dim to read there.
internal val Green: Color @Composable @ReadOnlyComposable get() = if (isSystemInDarkTheme()) Color(0xFF7BD196) else Color(0xFF15803D)
internal val Blue: Color @Composable @ReadOnlyComposable get() = if (isSystemInDarkTheme()) Color(0xFF8AB4F8) else Color(0xFF1D5FD0)
internal val Orange: Color @Composable @ReadOnlyComposable get() = if (isSystemInDarkTheme()) Color(0xFFF5A15E) else Color(0xFFC2410C)
internal val Red: Color @Composable @ReadOnlyComposable get() = if (isSystemInDarkTheme()) Color(0xFFFF8A80) else Color(0xFFC81E1E)
internal val Gray: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant

private val LightColors = lightColorScheme(
    primary = Indigo, onPrimary = Color.White, secondary = Color(0xFF5B616B), error = Color(0xFFC81E1E),
    secondaryContainer = Color(0xFFE4E6EA), onSecondaryContainer = Color(0xFF16181D),
    background = Color.White, onBackground = Color(0xFF16181D), surface = Color.White, onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFF1F2F4), onSurfaceVariant = Color(0xFF5B616B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F8F9), surfaceContainer = Color(0xFFF4F5F6),
    surfaceContainerHigh = Color(0xFFF1F2F4), surfaceContainerHighest = Color(0xFFE9EBEE), surfaceTint = Color.Transparent,
    outline = Color(0xFF8A909B), outlineVariant = Color(0xFFE4E6EA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA5A0FF), onPrimary = Color(0xFF17124F), secondary = Color(0xFFA3A9B3), error = Color(0xFFFF8A80),
    secondaryContainer = Color(0xFF353941), onSecondaryContainer = Color(0xFFE8EAED),
    background = Color(0xFF131417), onBackground = Color(0xFFE8EAED), surface = Color(0xFF131417), onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF22252A), onSurfaceVariant = Color(0xFFA3A9B3),
    surfaceContainerLowest = Color(0xFF0E0F11), surfaceContainerLow = Color(0xFF191B1F), surfaceContainer = Color(0xFF1D1F23),
    surfaceContainerHigh = Color(0xFF22252A), surfaceContainerHighest = Color(0xFF2B2E34), surfaceTint = Color.Transparent,
    outline = Color(0xFF747A86), outlineVariant = Color(0xFF2B2E34),
)

/** Material's defaults without the extra letter spacing, which makes dense lists of paths and log lines harder to read. */
private val LoupeTypography = Typography().run {
    copy(
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = bodyMedium.copy(letterSpacing = 0.sp), bodySmall = bodySmall.copy(letterSpacing = 0.sp),
        titleMedium = titleMedium.copy(letterSpacing = 0.sp), titleSmall = titleSmall.copy(letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(letterSpacing = 0.sp), labelMedium = labelMedium.copy(letterSpacing = 0.sp),
    )
}

@Composable
internal fun LoupeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, typography = LoupeTypography, content = content)
}

/** Standard screen: top bar with back button, optional subtitle and actions. */
@Composable
internal fun LoupeScreen(
    title: String,
    onBack: (() -> Unit)?,
    subtitle: String? = null,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = actions,
            )
        },
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        // Edge-to-edge: keep bottom buttons above the navigation bar and the keyboard.
        bottomBar = { Surface(color = MaterialTheme.colorScheme.surface) { Box(Modifier.navigationBarsPadding().imePadding()) { bottomBar() } } },
        content = content,
    )
}

@Composable
@ReadOnlyComposable
internal fun statusColor(t: HttpTransaction): Color = when {
    t.isFailed -> Red
    t.isPending -> Gray
    (t.responseCode ?: 0) >= 500 -> Red
    (t.responseCode ?: 0) >= 400 -> Orange
    (t.responseCode ?: 0) >= 300 -> Blue
    else -> Green
}

/** A short coloured word in a list: a status code, a log level, "SIM". */
@Composable
internal fun Tag(text: String, color: Color, modifier: Modifier = Modifier, fontFamily: FontFamily? = null) {
    Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 20.sp, maxLines = 1, softWrap = false, fontFamily = fontFamily, modifier = modifier)
}

/** A row that opens or runs something, with a one-line explanation when the title is not enough. */
@Composable
internal fun ActionRow(title: String, description: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, color = if (danger) Red else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium) },
        supportingContent = description?.let { { Text(it) } },
        modifier = Modifier.clickableRow(onClick),
    )
}

internal fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
internal fun KeyValue(key: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(132.dp))
        SelectionContainer(Modifier.weight(1f)) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
        }
    }
}

@Composable
internal fun CodeBlock(text: String, modifier: Modifier = Modifier) {
    val shown = if (text.length > 120_000) text.take(120_000) + "\n… (${text.length - 120_000} more characters, use Share to get everything)" else text
    SelectionContainer(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .padding(10.dp),
    ) {
        Text(shown, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
internal fun EmptyState(title: String, hint: String? = null) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (hint != null) Text(
            hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).widthIn(max = 360.dp),
        )
    }
}

@Composable
internal fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Clear search") } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
internal fun rememberSnackbar() = remember { SnackbarHostState() }

internal fun copy(context: Context, label: String, text: String) {
    // The clipboard refuses texts of about 1 MB and more with an exception.
    val copied = runCatching { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text)) }.isSuccess
    Toast.makeText(context, if (copied) "$label copied" else "Too large to copy, use Share instead", Toast.LENGTH_SHORT).show()
}

internal fun plural(n: Int, one: String, many: String) = if (n == 1) one else many
