package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwInk
import `in`.techwindow.academy.ui.theme.TwMuted

@Composable
fun AccountScreen() {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(color = TwBlue.copy(alpha = 0.08f), shape = RoundedCornerShape(24.dp)) {
            Text("👤", modifier = Modifier.padding(28.dp), style = MaterialTheme.typography.displayMedium)
        }
        Spacer(Modifier.height(16.dp))
        Text("Sign-in is coming here next", fontWeight = FontWeight.Bold, color = TwInk)
        Spacer(Modifier.height(6.dp))
        Text(
            "My Orders and account details will show once Google sign-in is wired up in a future update.",
            color = TwMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}
