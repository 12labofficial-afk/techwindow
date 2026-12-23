package `in`.techwindow.academy.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.techwindow.academy.data.Banner
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.data.Settings
import `in`.techwindow.academy.data.SupabaseApi
import `in`.techwindow.academy.data.VideoRow
import kotlinx.coroutines.launch

val COURSE_CATS = listOf("Animation Courses", "YouTube Mastery", "Website Design", "Tailoring Courses")

class HomeViewModel : ViewModel() {
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set
    var courses by mutableStateOf<List<Course>>(emptyList()); private set
    var banners by mutableStateOf<List<Banner>>(emptyList()); private set
    var videos by mutableStateOf<List<VideoRow>>(emptyList()); private set
    var settings by mutableStateOf(Settings()); private set
    var activeCategory by mutableStateOf(COURSE_CATS[0])

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                courses = SupabaseApi.courses()
                banners = SupabaseApi.banners()
                videos = SupabaseApi.videos()
                settings = SupabaseApi.settings()
            } catch (e: Exception) {
                error = e.message ?: "Could not load — check your internet connection"
            }
            loading = false
        }
    }

    fun coursesFor(category: String) = courses.filter { it.category == category }
}
