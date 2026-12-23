package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.ui.COURSE_CATS
import `in`.techwindow.academy.ui.HomeViewModel
import `in`.techwindow.academy.ui.theme.TwInk

@Composable
fun CoursesScreen(vm: HomeViewModel, onOpenCourse: (Course) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("All Courses", style = MaterialTheme.typography.headlineMedium, color = TwInk, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(10.dp))
        }
        COURSE_CATS.forEach { cat ->
            val list = vm.coursesFor(cat)
            if (list.isNotEmpty()) {
                item {
                    Text(cat, style = MaterialTheme.typography.titleMedium, color = TwInk, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(8.dp))
                }
                items(list) { c -> CourseCard(c, onClick = { onOpenCourse(c) }) }
                item { Spacer(Modifier.height(6.dp)) }
            }
        }
        if (vm.courses.isEmpty() && !vm.loading) {
            item { EmptyNote("No courses yet", "Please check back soon.") }
        }
    }
}
