package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Receipt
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import `in`.techwindow.academy.auth.AuthManager
import `in`.techwindow.academy.auth.AuthUser
import `in`.techwindow.academy.data.CourseLesson
import `in`.techwindow.academy.data.OrderRow
import `in`.techwindow.academy.data.PaymentRow
import `in`.techwindow.academy.data.SupabaseApi
import `in`.techwindow.academy.ui.theme.LocalTwPalette
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwGreen
import `in`.techwindow.academy.ui.theme.TwPalette
import `in`.techwindow.academy.ui.theme.TwRed
import kotlinx.coroutines.launch
import `in`.techwindow.academy.ui.theme.TwYellow

@Composable
fun AccountScreen(onOpenTeacher: () -> Unit = {}) {
    val context = LocalContext.current
    val user by AuthManager.user.collectAsState()
    val loading by AuthManager.loading.collectAsState()
    val error by AuthManager.error.collectAsState()

    Box(Modifier.fillMaxSize()) {
        if (user == null) {
            SignInPrompt(loading = loading, onSignIn = { AuthManager.clearError(); AuthManager.startSignIn(context) })
        } else {
            SignedInAccount(user = user!!, onSignOut = { AuthManager.signOut(context) }, onOpenTeacher = onOpenTeacher)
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
private fun SignedInAccount(user: AuthUser, onSignOut: () -> Unit, onOpenTeacher: () -> Unit = {}) {
    val palette = LocalTwPalette.current
    var orders by remember { mutableStateOf<List<OrderRow>>(emptyList()) }
    var loadingOrders by remember { mutableStateOf(true) }
    var detailOrder by remember { mutableStateOf<OrderRow?>(null) }
    val context = LocalContext.current

    suspend fun loadOrders() {
        loadingOrders = true
        try {
            val token = AuthManager.accessToken(context)
            if (token != null) orders = SupabaseApi.myOrders(token)
        } catch (e: Exception) {
            // leave orders empty; the screen still shows the profile
        }
        loadingOrders = false
    }

    LaunchedEffect(user.id) { loadOrders() }

    // Orders only loaded once above, so an order the admin marks "paid" while this screen
    // was already open (e.g. in another tab or on the admin panel) wouldn't show up until
    // the app restarted. Re-fetch whenever the user comes back to this screen/app.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) scope.launch { loadOrders() }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    detailOrder?.let { OrderDetailDialog(it, onClose = { detailOrder = null }) }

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
            Text("Tap any order to see the full receipt", color = palette.muted, style = MaterialTheme.typography.bodySmall)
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
            items(orders) { order -> OrderCard(order, onClick = { detailOrder = order }) }
        }

        item {
            Spacer(Modifier.height(24.dp))
            Surface(
                color = palette.card, shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, palette.line),
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenTeacher)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("🧑\u200D🏫 Teacher Dashboard", fontWeight = FontWeight.Bold, color = palette.ink)
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.muted)
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Sign out", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private fun statusColorFor(status: String, palette: TwPalette) = when (status) {
    "paid" -> TwGreen
    "pending" -> TwYellow
    "cancelled", "refunded" -> TwRed
    else -> palette.muted
}

@Composable
private fun OrderCard(order: OrderRow, onClick: () -> Unit) {
    val palette = LocalTwPalette.current
    val statusColor = statusColorFor(order.status, palette)
    val payment = order.payments.firstOrNull { it.status == "captured" || it.status == "paid" || it.status == "success" } ?: order.payments.firstOrNull()

    Surface(
        color = palette.card, shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, palette.line),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(statusColor))
            Column(Modifier.weight(1f).padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(TwBlue.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Filled.Receipt, contentDescription = null, tint = TwBlue, modifier = Modifier.size(18.dp)) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                order.items.joinToString(", ") { it.title }.ifBlank { "Order" },
                                fontWeight = FontWeight.Bold, color = palette.ink,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(formatDate(order.createdAt), color = palette.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.muted)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("₹${order.total.toInt()}", color = TwBlue, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                    Surface(color = statusColor.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            order.status.replaceFirstChar { it.uppercase() }, color = statusColor,
                            fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (payment != null && order.status == "paid") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Paid via ${payment.provider.ifBlank { "Razorpay" }.replaceFirstChar { it.uppercase() }}",
                        color = TwGreen, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall, maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderDetailDialog(order: OrderRow, onClose: () -> Unit) {
    val palette = LocalTwPalette.current
    val statusColor = statusColorFor(order.status, palette)
    val payment = order.payments.firstOrNull { it.status == "captured" || it.status == "paid" || it.status == "success" } ?: order.payments.firstOrNull()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = palette.card, shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(0.94f).padding(vertical = 24.dp)
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column {
                        Text("Order receipt", fontWeight = FontWeight.Black, color = palette.ink, style = MaterialTheme.typography.titleLarge)
                        Text("#${order.id.take(8).uppercase()}", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = palette.muted) }
                }
                Spacer(Modifier.height(14.dp))
                Surface(color = statusColor.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp)) {
                    Text(
                        order.status.replaceFirstChar { it.uppercase() }, color = statusColor,
                        fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(18.dp))

                SectionLabel("ORDER DETAILS")
                DetailRow("Order date & time", formatDate(order.createdAt))
                DetailRow("Order ID", order.id)
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = palette.line)
                Spacer(Modifier.height(10.dp))

                var lessonsFor by remember { mutableStateOf<Pair<String, String>?>(null) }
                SectionLabel("COURSES PURCHASED")
                order.items.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(item.title, color = palette.ink, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        if (order.status == "paid" && item.productId != null) {
                            TextButton(onClick = { lessonsFor = item.productId to item.title }) { Text("▶ Watch") }
                        } else {
                            Text("₹${item.price.toInt()}", color = palette.ink, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                lessonsFor?.let { (productId, title) ->
                    LessonsListDialog(productId, title, onClose = { lessonsFor = null })
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = palette.line)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total paid", color = palette.ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                    Text("₹${order.total.toInt()}", color = TwBlue, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                }

                if (payment != null) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = palette.line)
                    Spacer(Modifier.height(10.dp))
                    SectionLabel("PAYMENT DETAILS")
                    DetailRow("Payment mode", payment.provider.ifBlank { "—" }.replaceFirstChar { it.uppercase() })
                    DetailRow("Payment status", payment.status.ifBlank { "—" }.replaceFirstChar { it.uppercase() })
                    DetailRow("Amount", "₹${payment.amount.toInt()}")
                    payment.paidAt?.takeIf { it.isNotBlank() }?.let { DetailRow("Paid on", formatDate(it)) }
                    payment.createdAt?.takeIf { it.isNotBlank() }?.let { DetailRow("Payment initiated", formatDate(it)) }
                    payment.razorpayOrderId?.takeIf { it.isNotBlank() }?.let { DetailRow("Razorpay order ID", it) }
                    payment.razorpayPaymentId?.takeIf { it.isNotBlank() }?.let { DetailRow("Razorpay payment ID", it) }
                    payment.txnRef?.takeIf { it.isNotBlank() }?.let { DetailRow("Transaction ref", it) }
                } else {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = palette.line)
                    Spacer(Modifier.height(10.dp))
                    Text("No payment record found for this order.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onClose, modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TwBlue), shape = RoundedCornerShape(14.dp)
                ) { Text("Close", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun LessonsListDialog(productId: String, title: String, onClose: () -> Unit) {
    val palette = LocalTwPalette.current
    val context = LocalContext.current
    var lessons by remember { mutableStateOf<List<CourseLesson>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var playingUrl by remember { mutableStateOf<String?>(null) }

    playingUrl?.let { url -> SecureVideoPlayerDialog(url = url, onClose = { playingUrl = null }) }

    LaunchedEffect(productId) {
        try {
            val token = AuthManager.ensureFreshToken(context)
            if (token != null) lessons = SupabaseApi.courseLessons(token, productId)
        } catch (e: Exception) {
            error = e.message ?: "Lessons load nahi hue"
        }
        loading = false
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = palette.card, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(0.94f).padding(vertical = 24.dp)) {
            Column(Modifier.padding(22.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Text(title, fontWeight = FontWeight.Black, color = palette.ink, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = palette.muted) }
                }
                Spacer(Modifier.height(10.dp))
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = TwBlue) }
                    error != null -> Text(error!!, color = TwRed, style = MaterialTheme.typography.bodySmall)
                    lessons.isEmpty() -> Text("Teacher ne abhi tak koi video upload nahi kiya.", color = palette.muted, style = MaterialTheme.typography.bodyMedium)
                    else -> lessons.forEachIndexed { i, lesson ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${i + 1}. ${lesson.title.ifBlank { "Lesson" }}", color = palette.ink, modifier = Modifier.weight(1f))
                            val scope = rememberCoroutineScope()
                            var playing by remember { mutableStateOf(false) }
                            TextButton(enabled = !playing, onClick = {
                                playing = true
                                scope.launch {
                                    try {
                                        val token = AuthManager.ensureFreshToken(context)
                                        if (token != null) {
                                            val signedUrl = SupabaseApi.lessonVideoUrl(token, lesson)
                                            playingUrl = if (lesson.encKey != null) {
                                                val encBytes = SupabaseApi.fetchBytes(signedUrl)
                                                val plainBytes = SupabaseApi.decryptVideoBytes(encBytes, lesson.encKey)
                                                val tmp = java.io.File.createTempFile("lesson_", ".mp4", context.cacheDir)
                                                tmp.writeBytes(plainBytes)
                                                android.net.Uri.fromFile(tmp).toString()
                                            } else signedUrl
                                        }
                                    } catch (e: Exception) {
                                        android.widget.Toast.makeText(context, e.message ?: "Video load nahi hua", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    playing = false
                                }
                            }) { Text(if (playing) "Loading…" else "▶ Play") }
                        }
                        if (i < lessons.lastIndex) HorizontalDivider(color = palette.line)
                    }
                }
            }
        }
    }
}

/** Plays a lesson video inside our own ExoPlayer view, in a full-screen Dialog with its own
 *  Android Window flagged FLAG_SECURE — Android then shows a black frame to any screenshot or
 *  screen-recording attempt of this window, and the video never leaves the app as a URL handed
 *  to Chrome/a download manager/another video app. Not real DRM (a rooted device or an external
 *  camera can still capture it), but it blocks every ordinary "save/record this" path. */
@Composable
private fun SecureVideoPlayerDialog(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            player.release()
            // a decrypted lesson plays from a temp file in cacheDir (file://...) — clean it up
            if (url.startsWith("file://")) runCatching { java.io.File(android.net.Uri.parse(url).path ?: "").delete() }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(Unit) {
            val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { androidx.media3.ui.PlayerView(it).apply { this.player = player; useController = true } },
                modifier = Modifier.fillMaxSize()
            )
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = TwBlue, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelMedium)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun DetailRow(label: String, value: String) {
    val palette = LocalTwPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = palette.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.42f))
        Text(
            value, color = palette.ink, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(0.58f)
        )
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
