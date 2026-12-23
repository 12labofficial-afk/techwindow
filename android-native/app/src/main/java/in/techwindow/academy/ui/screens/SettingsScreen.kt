package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.techwindow.academy.ui.theme.AppTheme
import `in`.techwindow.academy.ui.theme.LocalTwPalette
import `in`.techwindow.academy.ui.theme.ThemeManager
import `in`.techwindow.academy.ui.theme.TwBlue

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val palette = LocalTwPalette.current
    val current by ThemeManager.theme.collectAsState()

    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, color = palette.ink, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(18.dp))
        Text("APPEARANCE", color = TwBlue, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(10.dp))
        Surface(
            color = palette.card, shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, palette.line)
        ) {
            Column(Modifier.padding(6.dp)) {
                ThemeRow(
                    icon = Icons.Filled.LightMode, label = "Light mode",
                    selected = current == AppTheme.LIGHT,
                    onClick = { ThemeManager.set(context, AppTheme.LIGHT) }
                )
                ThemeRow(
                    icon = Icons.Filled.DarkMode, label = "Dark mode",
                    selected = current == AppTheme.DARK,
                    onClick = { ThemeManager.set(context, AppTheme.DARK) }
                )
                ThemeRow(
                    icon = Icons.Filled.PhoneAndroid, label = "Use device setting",
                    selected = current == AppTheme.SYSTEM,
                    onClick = { ThemeManager.set(context, AppTheme.SYSTEM) }
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("ABOUT", color = TwBlue, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(10.dp))
        Surface(
            color = palette.card, shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, palette.line)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Tech Window Academy", color = palette.ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                val versionName = runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: ""
                Text("Version $versionName", color = palette.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ThemeRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalTwPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) TwBlue else palette.muted)
        Spacer(Modifier.width(14.dp))
        Text(label, color = palette.ink, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = TwBlue)
    }
}
