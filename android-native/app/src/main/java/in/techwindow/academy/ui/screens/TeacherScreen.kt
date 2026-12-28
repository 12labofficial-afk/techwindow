package `in`.techwindow.academy.ui.screens

import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import `in`.techwindow.academy.auth.AuthManager
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.data.CourseLesson
import `in`.techwindow.academy.data.SupabaseApi
import `in`.techwindow.academy.data.Teacher
import `in`.techwindow.academy.data.TeacherPayout
import `in`.techwindow.academy.data.TeacherSale
import `in`.techwindow.academy.ui.theme.LocalTwPalette
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwGreen
import `in`.techwindow.academy.ui.theme.TwRed
import `in`.techwindow.academy.ui.theme.TwYellow
import kotlinx.coroutines.launch

private val COURSE_CATS = listOf("Animation Courses", "YouTube Mastery", "Website Design", "Tailoring Courses")

private sealed class TeacherState {
    data object Loading : TeacherState()
    data class NeedsApply(val existing: Teacher?) : TeacherState()
    data class Pending(val t: Teacher) : TeacherState()
    data class Approved(val t: Teacher) : TeacherState()
    data class Error(val message: String) : TeacherState()
}

@Composable
fun TeacherScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalTwPalette.current
    var state by remember { mutableStateOf<TeacherState>(TeacherState.Loading) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(reloadKey) {
        state = TeacherState.Loading
        try {
            val token = AuthManager.ensureFreshToken(context)
            if (token == null) { state = TeacherState.Error("Please sign in first."); return@LaunchedEffect }
            val t = SupabaseApi.myTeacher(token)
            state = when {
                t == null -> TeacherState.NeedsApply(null)
                t.status == "pending" -> TeacherState.Pending(t)
                t.status == "rejected" -> TeacherState.NeedsApply(t)
                else -> TeacherState.Approved(t)
            }
        } catch (e: Exception) {
            state = TeacherState.Error(e.message ?: "Could not load teacher account")
        }
    }

    Column(Modifier.fillMaxSize().background(palette.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = palette.ink) }
            Text("Teacher Dashboard", fontWeight = FontWeight.Black, color = palette.ink, style = MaterialTheme.typography.titleLarge)
        }
        when (val s = state) {
            TeacherState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is TeacherState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(s.message, color = palette.muted)
            }
            is TeacherState.NeedsApply -> ApplyForm(existing = s.existing, onSubmitted = { reloadKey++ })
            is TeacherState.Pending -> PendingView(s.t)
            is TeacherState.Approved -> TeacherDashboard(s.t)
        }
    }
}

@Composable
private fun PendingView(t: Teacher) {
    val palette = LocalTwPalette.current
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Application under review", fontWeight = FontWeight.Black, color = TwBlue, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Thanks, ${t.fullName.substringBefore(' ')}! Our team is reviewing your teacher application.", color = palette.muted)
        Spacer(Modifier.height(16.dp))
        Surface(color = TwYellow.copy(alpha = 0.15f), shape = RoundedCornerShape(14.dp)) {
            Text("⏳ We usually review within 2 working days. You'll be able to upload courses once approved.",
                modifier = Modifier.padding(14.dp), color = palette.ink, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        Text("Submitted as", fontWeight = FontWeight.Bold, color = palette.ink)
        Text("${t.fullName} · ${t.category ?: "—"}", color = palette.muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ApplyForm(existing: Teacher?, onSubmitted: () -> Unit) {
    val palette = LocalTwPalette.current
    val context = LocalContext.current
    val user by AuthManager.user.collectAsState()
    val scope = rememberCoroutineScope()
    var fullName by remember { mutableStateOf(existing?.fullName ?: user?.fullName ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: user?.email ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: COURSE_CATS[0]) }
    var experience by remember { mutableStateOf(existing?.experience ?: "") }
    var portfolio by remember { mutableStateOf(existing?.portfolioUrl ?: "") }
    var bio by remember { mutableStateOf(existing?.bio ?: "") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var catMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text(if (existing != null) "Update & resubmit" else "Become a teacher", fontWeight = FontWeight.Black, color = TwBlue, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Tell us what you teach — our team reviews every application.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        if (existing?.status == "rejected" && !existing.rejectReason.isNullOrBlank()) {
            Surface(color = TwRed.copy(alpha = 0.1f), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text("Your previous application was rejected", fontWeight = FontWeight.Bold, color = TwRed, style = MaterialTheme.typography.bodySmall)
                    Text(existing.rejectReason, color = palette.ink, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        LabeledField("Full name *", fullName) { fullName = it }
        LabeledField("Email *", email) { email = it }
        LabeledField("Phone *", phone) { phone = it }
        Text("What will you teach? *", fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        Box {
            OutlinedButton(onClick = { catMenu = true }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(category, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Start)
            }
            DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                COURSE_CATS.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catMenu = false }) }
            }
        }
        Spacer(Modifier.height(12.dp))
        LabeledField("Your experience *", experience) { experience = it }
        LabeledField("Portfolio / sample work (optional)", portfolio) { portfolio = it }
        LabeledField("About yourself & what you plan to teach *", bio, multiline = true) { bio = it }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = TwRed, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                if (fullName.isBlank() || email.isBlank() || phone.isBlank() || experience.isBlank() || bio.isBlank()) {
                    error = "Please fill all required fields"; return@Button
                }
                error = null; submitting = true
                scope.launch {
                    try {
                        val token = AuthManager.ensureFreshToken(context) ?: throw Exception("Please sign in again")
                        if (existing != null) {
                            SupabaseApi.resubmitTeacher(token, existing.id, fullName, email, phone, category, experience, portfolio, bio)
                        } else {
                            SupabaseApi.applyTeacher(token, fullName, email, phone, category, experience, portfolio, bio)
                        }
                        onSubmitted()
                    } catch (e: Exception) {
                        error = e.message ?: "Could not submit"
                    } finally {
                        submitting = false
                    }
                }
            },
            enabled = !submitting,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TwBlue),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (submitting) CircularProgressIndicator(Modifier.size(20.dp), color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
            else Text(if (existing != null) "Resubmit application" else "Submit application", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun LabeledField(label: String, value: String, multiline: Boolean = false, onChange: (String) -> Unit) {
    val palette = LocalTwPalette.current
    Text(label, fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.labelMedium)
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = value, onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().then(if (multiline) Modifier.height(110.dp) else Modifier),
        singleLine = !multiline,
        shape = RoundedCornerShape(12.dp)
    )
    Spacer(Modifier.height(12.dp))
}

// ===================== APPROVED TEACHER DASHBOARD =====================

@Composable
private fun TeacherDashboard(t: Teacher) {
    val context = LocalContext.current
    val palette = LocalTwPalette.current
    var courses by remember { mutableStateOf<List<Course>>(emptyList()) }
    var sales by remember { mutableStateOf<List<TeacherSale>>(emptyList()) }
    var payouts by remember { mutableStateOf<List<TeacherPayout>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }
    var editCourse by remember { mutableStateOf<Course?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var lessonsFor by remember { mutableStateOf<Course?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true
        try {
            val token = AuthManager.ensureFreshToken(context)
            if (token != null) {
                courses = SupabaseApi.teacherCourses(token, t.id)
                sales = SupabaseApi.teacherSales(token)
                payouts = SupabaseApi.teacherPayouts(token, t.id)
            }
        } catch (e: Exception) { }
        loading = false
    }

    if (showAdd) CourseEditDialog(t.id, null, onClose = { showAdd = false }, onSaved = { showAdd = false; reloadKey++ })
    editCourse?.let { c -> CourseEditDialog(t.id, c, onClose = { editCourse = null }, onSaved = { editCourse = null; reloadKey++ }) }
    lessonsFor?.let { c -> LessonsDialog(c, onClose = { lessonsFor = null }) }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val earned = sales.filter { it.orderStatus == "paid" }.sumOf { it.teacherShare }
    val paid = payouts.sumOf { it.amount }
    val due = earned - paid
    val pendingCount = courses.count { it.approvalStatus == "pending" }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item {
            Text("Welcome, ${t.fullName.substringBefore(' ')} 👋", fontWeight = FontWeight.Black, color = TwBlue, style = MaterialTheme.typography.headlineSmall)
            Text("${t.commissionPct?.toInt() ?: 0}% of every sale is yours.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(14.dp))
            Surface(color = palette.card, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, palette.line)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatTile(courses.size.toString(), "Courses")
                    StatTile(pendingCount.toString(), "Pending")
                    StatTile("₹${earned.toInt()}", "Earned")
                    StatTile("₹${due.toInt()}", "Due")
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("My Courses", fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.titleMedium)
                Button(onClick = { showAdd = true }, colors = ButtonDefaults.buttonColors(containerColor = TwBlue), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("+ Upload", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (courses.isEmpty()) {
            item { EmptyNote("No courses yet — upload your first one.") }
        } else {
            items(courses) { c ->
                TeacherCourseCard(
                    c, context,
                    onEdit = { editCourse = c },
                    onLessons = { lessonsFor = c },
                    reloadKey = { reloadKey++ }
                )
            }
        }
        item {
            Spacer(Modifier.height(22.dp))
            Text("Earnings", fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
        }
        if (sales.isEmpty()) item { EmptyNote("No sales yet") }
        else items(sales.take(30)) { s ->
            Surface(color = palette.card, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, palette.line), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(s.title, fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.bodySmall)
                        Text("${formatDate2(s.orderDate)} · ${s.orderStatus}", color = palette.muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("₹${s.teacherShare.toInt()}", fontWeight = FontWeight.Black, color = TwGreen)
                }
            }
        }
        item {
            Spacer(Modifier.height(18.dp))
            Text("Payout History", fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
        }
        if (payouts.isEmpty()) item { EmptyNote("No payouts recorded yet") }
        else items(payouts) { p ->
            Surface(color = palette.card, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, palette.line), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("₹${p.amount.toInt()}", fontWeight = FontWeight.Black, color = palette.ink)
                    Text("${formatDate2(p.createdAt)}${if (!p.note.isNullOrBlank()) " · ${p.note}" else ""}", color = palette.muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

@Composable
private fun StatTile(value: String, label: String) {
    val palette = LocalTwPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Black, color = TwBlue, style = MaterialTheme.typography.titleMedium)
        Text(label, color = palette.muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EmptyNote(text: String) {
    val palette = LocalTwPalette.current
    Surface(color = palette.card, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, palette.line), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(text, color = palette.muted, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TeacherCourseCard(
    c: Course, context: android.content.Context,
    onEdit: () -> Unit, onLessons: () -> Unit, reloadKey: () -> Unit
) {
    val palette = LocalTwPalette.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val badgeColor = when (c.approvalStatus) { "approved" -> TwGreen; "rejected" -> TwRed; else -> TwYellow }

    Surface(color = palette.card, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, palette.line), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!c.imageUrl.isNullOrBlank()) {
                    AsyncImage(model = c.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(width = 60.dp, height = 44.dp).clip(RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.title, fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(6.dp))
                        Surface(color = badgeColor.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                            Text(c.approvalStatus, color = badgeColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    Text("${c.category} · ₹${c.price.toInt()}${if (!c.isActive) " · Hidden" else ""}", color = palette.muted, style = MaterialTheme.typography.labelSmall)
                    if (c.approvalStatus == "rejected" && !c.rejectReason.isNullOrBlank()) {
                        Text("Reason: ${c.rejectReason}", color = TwRed, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onLessons, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(32.dp)) { Text("🎬 Lessons", style = MaterialTheme.typography.labelSmall) }
                OutlinedButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(32.dp)) { Text("Edit", style = MaterialTheme.typography.labelSmall) }
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                val token = AuthManager.ensureFreshToken(context)
                                if (token != null) SupabaseApi.setCourseActive(token, c.id, !c.isActive)
                                reloadKey()
                            } catch (e: Exception) { } finally { busy = false }
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(32.dp)
                ) { Text(if (c.isActive) "Hide" else "Show", style = MaterialTheme.typography.labelSmall) }
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                val token = AuthManager.ensureFreshToken(context)
                                if (token != null) SupabaseApi.deleteCourse(token, c.id)
                                reloadKey()
                            } catch (e: Exception) { } finally { busy = false }
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TwRed),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(32.dp)
                ) { Text("Delete", style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}

@Composable
private fun CourseEditDialog(teacherId: String, existing: Course?, onClose: () -> Unit, onSaved: () -> Unit) {
    val palette = LocalTwPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: COURSE_CATS[0]) }
    var catMenu by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf(existing?.label ?: "") }
    var price by remember { mutableStateOf(if (existing != null) existing.price.toInt().toString() else "") }
    var originalPrice by remember { mutableStateOf(if (existing != null && existing.originalPrice > 0) existing.originalPrice.toInt().toString() else "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var points by remember { mutableStateOf(existing?.points?.joinToString("\n") ?: "") }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }
    var imageUrl by remember { mutableStateOf(existing?.imageUrl ?: "") }
    var uploading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        scope.launch {
            try {
                val token = AuthManager.ensureFreshToken(context) ?: throw Exception("Please sign in again")
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("Could not read file")
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
                imageUrl = SupabaseApi.uploadCourseImage(token, bytes, "cover.$ext", mime)
            } catch (e: Exception) {
                error = e.message ?: "Image upload failed"
            } finally { uploading = false }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = palette.card, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(0.96f).padding(vertical = 20.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (existing != null) "Edit course" else "Upload new course", fontWeight = FontWeight.Black, color = TwBlue, style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
                Text(
                    if (existing != null) "Editing sends this course back for admin review before it goes live again." else "New courses need admin approval before they appear on the site.",
                    color = palette.muted, style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp)).background(palette.line.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (imageUrl.isNotBlank()) AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (uploading) CircularProgressIndicator()
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { pickImage.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("Upload cover image") }
                Spacer(Modifier.height(12.dp))
                LabeledField("Title *", title) { title = it }
                Text("Category *", fontWeight = FontWeight.Bold, color = palette.ink, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Box {
                    OutlinedButton(onClick = { catMenu = true }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Text(category, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Start)
                    }
                    DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                        COURSE_CATS.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catMenu = false }) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    Column(Modifier.weight(1f)) { LabeledField("Price ₹ *", price) { price = it.filter { c -> c.isDigit() } } }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) { LabeledField("Original price ₹", originalPrice) { originalPrice = it.filter { c -> c.isDigit() } } }
                }
                LabeledField("Badge label", label) { label = it }
                LabeledField("Bullet points (one per line)", points, multiline = true) { points = it }
                LabeledField("Description", description, multiline = true) { description = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Visible on site (once approved)", color = palette.ink, style = MaterialTheme.typography.bodySmall)
                }
                error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = TwRed, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f).height(48.dp)) { Text("Cancel") }
                    Button(
                        enabled = !saving && !uploading,
                        onClick = {
                            val p = price.toIntOrNull()
                            if (title.isBlank() || p == null || p <= 0) { error = "Title and a valid price are required"; return@Button }
                            error = null; saving = true
                            scope.launch {
                                try {
                                    val token = AuthManager.ensureFreshToken(context) ?: throw Exception("Please sign in again")
                                    val pts = points.split("\n").map { it.trim() }.filter { it.isNotBlank() }
                                    val orig = originalPrice.toIntOrNull() ?: p
                                    if (existing != null) {
                                        SupabaseApi.updateCourse(token, existing.id, teacherId, title.trim(), category, label.trim(), description.trim(), pts, imageUrl, p, orig, isActive)
                                    } else {
                                        SupabaseApi.createCourse(token, teacherId, title.trim(), category, label.trim(), description.trim(), pts, imageUrl, p, orig, isActive)
                                    }
                                    onSaved()
                                } catch (e: Exception) {
                                    error = e.message ?: "Could not save"
                                } finally { saving = false }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TwBlue),
                        modifier = Modifier.weight(2f).height(48.dp)
                    ) {
                        if (saving) CircularProgressIndicator(Modifier.size(20.dp), color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
                        else Text("Save course", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonsDialog(course: Course, onClose: () -> Unit) {
    val palette = LocalTwPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lessons by remember { mutableStateOf<List<CourseLesson>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }
    var titleInput by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true
        try {
            val token = AuthManager.ensureFreshToken(context)
            if (token != null) lessons = SupabaseApi.courseLessons(token, course.id)
        } catch (e: Exception) { }
        loading = false
    }

    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (titleInput.isBlank()) { error = "Lesson title likhein pehle"; return@rememberLauncherForActivityResult }
        uploading = true; error = null
        scope.launch {
            try {
                val token = AuthManager.ensureFreshToken(context) ?: throw Exception("Please sign in again")
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("Could not read file")
                val mime = context.contentResolver.getType(uri) ?: "video/mp4"
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "mp4"
                val sort = (lessons.maxOfOrNull { it.sortOrder } ?: -1) + 1
                SupabaseApi.uploadLesson(token, course.id, titleInput.trim(), sort, bytes, "lesson.$ext", mime)
                titleInput = ""
                reloadKey++
            } catch (e: Exception) {
                error = e.message ?: "Upload failed"
            } finally { uploading = false }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = palette.card, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(0.96f).padding(vertical = 20.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Lessons — ${course.title}", fontWeight = FontWeight.Black, color = TwBlue, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
                Text("Uploaded video private rehta hai — sirf isko kharidne wale student ko, ek secure link se milta hai.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                if (loading) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else if (lessons.isEmpty()) {
                    EmptyNote("No lessons yet")
                } else {
                    lessons.forEachIndexed { i, l ->
                        Surface(color = palette.bg, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, palette.line), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}. ${l.title.ifBlank { "Untitled" }}", color = palette.ink, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    scope.launch {
                                        try {
                                            val token = AuthManager.ensureFreshToken(context)
                                            if (token != null) SupabaseApi.deleteLesson(token, l.id, l.storagePath)
                                            reloadKey++
                                        } catch (e: Exception) { }
                                    }
                                }) { Text("Delete", color = TwRed) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = palette.line)
                Spacer(Modifier.height(14.dp))
                LabeledField("Lesson title", titleInput) { titleInput = it }
                OutlinedButton(enabled = !uploading, onClick = { pickVideo.launch("video/*") }, modifier = Modifier.fillMaxWidth()) {
                    if (uploading) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Uploading…") }
                    else Text("Upload lesson video")
                }
                error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = TwRed, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

private fun formatDate2(iso: String): String = runCatching {
    val inFmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
        .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
    val date = inFmt.parse(iso.substringBefore('.').substringBefore('+').removeSuffix("Z")) ?: return iso
    java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(date)
}.getOrDefault(iso)
