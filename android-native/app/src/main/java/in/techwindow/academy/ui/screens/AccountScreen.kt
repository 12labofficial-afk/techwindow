package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import `in`.techwindow.academy.auth.AuthManager
import `in`.techwindow.academy.auth.AuthUser
import `in`.techwindow.academy.data.OrderRow
import `in`.techwindow.academy.data.SupabaseApi
import `in`.techwindow.academy.ui.theme.LocalTwPalette
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwGreen
import `in`.techwindow.academy.ui.theme.TwYellow

@Composable
fun AccountScreen() {
    val context = LocalContext.current
    val user by AuthManager.user.collectAsState()
    val loading by AuthManager.loading.collectAsState()
    val error by AuthManager.error.collectAsState()

    Box(Modifier.fillMaxSize()) {
        if (user == null) {
            SignInPrompt(loading = loading, onSignIn = { AuthManager.clearError(); AuthManager.startSignIn(context) })
        } else {
            SignedInAccount(user = user!!, onSignOut = { AuthManager.signOut(context) })
        }
        error?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.error,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { AuthManager.clearError() }) { Text("Dismiss", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun SignInPrompt(loading: Boolean, onSignIn: () -> Unit) {
    val palette = LocalTwPalette.current
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(color = TwBlue.copy(alpha = 0.08f), shape = RoundedCornerShape(24.dp)) {
            Text("👤", modifier = Modifier.padding(28.dp), style = MaterialTheme.typography.displayMedium)
        }
        Spacer(Modifier.height(16.dp))
        Text("Sign in to Tech Window", fontWeight = FontWeight.Bold, color = palette.ink)
        Spacer(Modifier.height(6.dp))
        Text(
            "See your orders, courses and account details.",
            color = palette.muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onSignIn,
            enabled = !loading,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.card, contentColor = palette.ink),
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
    val palette = LocalTwPalette.current
    var orders by remember { mutableStateOf<List<OrderRow>>(emptyList()) }
    var loadingOrders by remember { mutableStateOf(true) }
    val context = LocalContext.current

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
                Column(Modifier.weight(1f)) {
                    Text(user.fullName, fontWeight = FontWeight.Bold, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(user.email, color = palette.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (user.role == "admin") {
                        Spacer(Modifier.height(4.dp))
                        Surface(color = TwYellow.copy(alpha = 0.25f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "ADMIN", color = palette.ink, fontWeight = FontWeight.Black,
                                fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("My Orders & Payment History", fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.titleMedium)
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
                    color = palette.card, shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, palette.line)
                ) {
                    Text(
                        "No orders yet. Enroll in a course from Home to see it here.",
                        color = palette.muted, modifier = Modifier.padding(16.dp),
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
    val palette = LocalTwPalette.current
    val statusColor = when (order.status) {
        "paid" -> TwGreen
        "pending" -> TwYellow
        else -> palette.muted
    }
    val payment = order.payments.firstOrNull { it.status == "captured" || it.status == "paid" } ?: order.payments.firstOrNull()
    Surface(
        color = palette.card, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.line),
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    order.items.joinToString(", ") { it.title }.ifBlank { "Order" },
                    fontWeight = FontWeight.Bold, color = palette.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(color = statusColor.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        order.status.replaceFirstChar { it.uppercase() }, color = statusColor,
                        fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                formatDate(order.createdAt), color = palette.muted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(6.dp))
            Text("₹${order.total.toInt()}", color = TwBlue, fontWeight = FontWeight.Black)
            if (payment != null && order.status == "paid") {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = palette.line)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Paid via ${payment.provider.ifBlank { "Razorpay" }.replaceFirstChar { it.uppercase() }}" +
                        (payment.paidAt?.let { " · ${formatDate(it)}" } ?: ""),
                    color = TwGreen, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall
                )
                payment.razorpayPaymentId?.takeIf { it.isNotBlank() }?.let { txn ->
                    Text("Txn ID: $txn", color = palette.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// java.time needs API 26+ (or desugaring, which isn't set up here); minSdk is 24, so
// parse with SimpleDateFormat instead, which has always been available.
private fun formatDate(iso: String): String = runCatching {
    val inFmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
        .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
    val date = inFmt.parse(iso.substringBefore('.').substringBefore('+').removeSuffix("Z")) ?: return iso
    java.text.SimpleDateFormat("d MMM yyyy, h:mm a", java.util.Locale.getDefault()).format(date)
}.getOrDefault(iso)
