package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.ui.COURSE_CATS
import `in`.techwindow.academy.ui.HomeViewModel
import `in`.techwindow.academy.ui.theme.LocalTwPalette

@Composable
fun CoursesScreen(vm: HomeViewModel, onOpenCourse: (Course) -> Unit) {
    val palette = LocalTwPalette.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("All Courses", style = MaterialTheme.typography.headlineMedium, color = palette.ink, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(10.dp))
        }
        COURSE_CATS.forEach { cat ->
            val list = vm.coursesFor(cat)
            item {
                Text(cat, style = MaterialTheme.typography.titleMedium, color = palette.ink, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
            }
            if (list.isNotEmpty()) {
                items(list) { c -> CourseCard(c, onClick = { onOpenCourse(c) }) }
            } else if (!vm.loading) {
                item {
                    Surface(
                        color = palette.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, palette.line)
                    ) {
                        Text(
                            "Coming soon",
                            color = palette.muted,
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}
