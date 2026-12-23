package `in`.techwindow.academy.ui.screens

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailScreen(course: Course, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val palette = LocalTwPalette.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Course details", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg)
            )
        },
        containerColor = palette.bg,
        bottomBar = {
            Surface(shadowElevation = 12.dp, color = palette.card) {
                Button(
                    onClick = {
                        CustomTabsIntent.Builder().build()
                            .launchUrl(ctx, Uri.parse("https://academy.techwindow.in/#courses"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TwBlue),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp)
                ) { Text("Enroll Now ›", fontWeight = FontWeight.ExtraBold) }
            }
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(18.dp)
        ) {
            if (!course.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = course.imageUrl,
                    contentDescription = course.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp))
                )
                Spacer(Modifier.height(18.dp))
            }
            Surface(color = TwYellow, shape = RoundedCornerShape(8.dp)) {
                Text(course.category, fontWeight = FontWeight.ExtraBold, color = LightTwPalette.ink, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(course.title, style = MaterialTheme.typography.headlineMedium, color = palette.ink, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("₹${course.price.toInt()}", color = TwBlue, fontWeight = FontWeight.Black, style = MaterialTheme.typography.headlineMedium)
                if (course.originalPrice > course.price) {
                    Spacer(Modifier.width(10.dp))
                    Text("₹${course.originalPrice.toInt()}", color = palette.muted, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (course.description.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(course.description, color = palette.muted, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(80.dp))
        }
    }
}
