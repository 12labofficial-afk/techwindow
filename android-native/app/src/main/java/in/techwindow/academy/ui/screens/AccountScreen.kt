package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import `in`.techwindow.academy.auth.AuthManager
import `in`.techwindow.academy.auth.AuthUser
import `in`.techwindow.academy.data.OrderRow
import `in`.techwindow.academy.data.SupabaseApi
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwGreen
import `in`.techwindow.academy.ui.theme.TwInk
import `in`.techwindow.academy.ui.theme.TwLine
import `in`.techwindow.academy.ui.theme.TwMuted
import `in`.techwindow.academy.ui.theme.TwYellow
import kotlinx.coroutines.launch

@Composable
fun AccountScreen() {
    val context = LocalContext.current
    val user by AuthManager.user.collectAsState()
    val loading by AuthManager.loading.collectAsState()

    if (user == null) {
        SignInPrompt(loading = loading, onSignIn = { AuthManager.startSignIn(context) })
    } else {
        SignedInAccount(user = user!!, onSignOut = { AuthManager.signOut(context) })
    }
}

@Composable
private fun SignInPrompt(loading: Boolean, onSignIn: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(color = TwBlue.copy(alpha = 0.08f), shape = RoundedCornerShape(24.dp)) {
            Text("👤", modifier = Modifier.padding(28.dp), style = MaterialTheme.typography.displayMedium)
        }
        Spacer(Modifier.height(16.dp))
        Text("Sign in to Tech Window", fontWeight = FontWeight.Bold, color = TwInk)
        Spacer(Modifier.height(6.dp))
        Text(
            "See your orders, courses and account details.",
            color = TwMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onSignIn,
            enabled = !loading,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TwInk),
            elevation = ButtonDefaults.buttonElevation(4.dp),
            modifier = Modifier.height(52.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text("G", color = TwBlue, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(10.dp))
                Text("Continue with Google", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SignedInAccount(user: AuthUser, onSignOut: () -> Unit) {
    var orders by remember { mutableStateOf<List<OrderRow>>(emptyList()) }
    var loadingOrders by remember { mutableStateOf(true) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(user.id) {
        loadingOrders = true
        try {
            val token = AuthManager.accessToken(context)
            if (token != null) orders = SupabaseApi.myOrders(token)
        } catch (e: Exception) {
            // leave orders empty; the screen still shows the profile
        }
        loadingOrders = false
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item {
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (user.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = user.avatarUrl, contentDescription = null,
                        modifier = Modifier.size(56.dp).clip(CircleShape)
                    )
                } else {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(TwBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            user.fullName.take(1).uppercase(),
                            color = Color.White, fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(user.fullName, fontWeight = FontWeight.Bold, color = TwInk)
                    Text(user.email, color = TwMuted, style = MaterialTheme.typography.bodySmall)
                    if (user.role == "admin") {
                        Spacer(Modifier.height(4.dp))
                        Surface(color = TwYellow.copy(alpha = 0.25f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "ADMIN", color = TwInk, fontWeight = FontWeight.Black,
                                fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("My Orders", fontWeight = FontWeight.Bold, color = TwInk, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
        }

        if (loadingOrders) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }
        } else if (orders.isEmpty()) {
            item {
                Surface(
                    color = Color.White, shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TwLine)
                ) {
                    Text(
                        "No orders yet. Enroll in a course from Home to see it here.",
                        color = TwMuted, modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            items(orders) { order -> OrderCard(order) }
        }

        item {
            Spacer(Modifier.height(28.dp))
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Sign out", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun OrderCard(order: OrderRow) {
    val statusColor = when (order.status) {
        "paid" -> TwGreen
        "pending" -> TwYellow
        else -> TwMuted
    }
    Surface(
        color = Color.White, shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, TwLine),
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    order.items.joinToString(", ") { it.title }.ifBlank { "Order" },
                    fontWeight = FontWeight.Bold, color = TwInk,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Surface(color = statusColor.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        order.status.replaceFirstChar { it.uppercase() }, color = statusColor,
                        fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("₹${order.total.toInt()}", color = TwBlue, fontWeight = FontWeight.Black)
        }
    }
}
