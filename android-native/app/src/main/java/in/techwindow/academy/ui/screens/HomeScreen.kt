package `in`.techwindow.academy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import `in`.techwindow.academy.data.Banner
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.ui.COURSE_CATS
import `in`.techwindow.academy.ui.HomeViewModel
import `in`.techwindow.academy.ui.theme.*
import kotlinx.coroutines.delay
import androidx.browser.customtabs.CustomTabsIntent
import android.net.Uri

@Composable
fun HomeScreen(vm: HomeViewModel, onOpenCourse: (Course) -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScrollWorkaround()
    ) {
        HomeTopBar(vm)
        Spacer(Modifier.height(4.dp))
        HeroCard(vm)
        if (vm.banners.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            BannerCarousel(vm.banners) { b ->
                b.linkUrl?.takeIf { it.isNotBlank() }?.let { openLink(ctx, it) }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "POPULAR COURSES",
            color = TwRed,
            fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 18.dp)
        )
        Text(
            "Academic Programs",
            color = TwInk,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
        )
        Spacer(Modifier.height(10.dp))
        CategoryTabs(vm)
        Spacer(Modifier.height(14.dp))
        val list = vm.coursesFor(vm.activeCategory)
        if (vm.loading && vm.courses.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TwBlue)
            }
        } else if (list.isEmpty()) {
            EmptyNote("No courses here yet", "Check back soon, or explore another category above.")
        } else {
            Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                list.forEach { c -> CourseCard(c, onClick = { onOpenCourse(c) }) }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

/** Compose's Column has no built-in scroll by default at call sites that forget it — keep this
 *  explicit so Home always scrolls even as sections are added. */
@Composable
private fun Modifier.verticalScrollWorkaround(): Modifier {
    val scroll = androidx.compose.foundation.rememberScrollState()
    return this.then(androidx.compose.foundation.verticalScroll(scroll))
}

@Composable
private fun HomeTopBar(vm: HomeViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFFFF8A3D), TwRed))),
            contentAlignment = Alignment.Center
        ) {
            Text("TW", color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text("Tech Window", color = TwInk, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
            Surface(color = TwInk, shape = RoundedCornerShape(topStart = 3.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 8.dp)) {
                Text("Academy", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun HeroCard(vm: HomeViewModel) {
    val s = vm.settings
    Column(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEEF3FF))))
            .padding(22.dp)
    ) {
        Surface(color = TwYellow, shape = RoundedCornerShape(8.dp)) {
            Text(
                s["hero_badge"]?.takeIf { it.isNotBlank() } ?: "The Animation Academy",
                color = TwInk, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            s["hero_title"]?.takeIf { it.isNotBlank() }?.replace("**", "") ?: "Learn New Skills, Build Your Future",
            color = TwBlue, fontWeight = FontWeight.Black,
            style = MaterialTheme.typography.headlineLarge
        )
        Spacer(Modifier.height(8.dp))
        Text(
            s["hero_text"]?.takeIf { it.isNotBlank() }
                ?: "Animation, YouTube Mastery, Website Designing, Sewing & More",
            color = TwMuted, style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {},
            colors = ButtonDefaults.buttonColors(containerColor = TwYellow, contentColor = TwInk),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Start Learning ›", fontWeight = FontWeight.ExtraBold) }
    }
}

@Composable
private fun BannerCarousel(banners: List<Banner>, onClick: (Banner) -> Unit) {
    val pagerState = rememberPagerState(pageCount = { banners.size })
    LaunchedEffect(banners.size) {
        if (banners.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5000)
            val next = (pagerState.currentPage + 1) % banners.size
            pagerState.animateScrollToPage(next)
        }
    }
    Column(Modifier.padding(horizontal = 18.dp)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            val b = banners[page]
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFFEEF2F9))
                    .let { m -> if (b.linkUrl?.isNotBlank() == true) m.clickableNoRipple { onClick(b) } else m }
            ) {
                AsyncImage(
                    model = b.imageUrl,
                    contentDescription = b.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (banners.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(banners.size) { i ->
                    val active = i == pagerState.currentPage
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .height(8.dp)
                            .width(if (active) 22.dp else 8.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (active) TwBlue else TwLine)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryTabs(vm: HomeViewModel) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(COURSE_CATS) { cat ->
            val selected = cat == vm.activeCategory
            Surface(
                color = if (selected) TwBlue else Color.White,
                contentColor = if (selected) Color.White else TwMuted,
                shape = RoundedCornerShape(50),
                tonalElevation = if (selected) 0.dp else 1.dp,
                modifier = Modifier.clickableNoRipple { vm.activeCategory = cat }
            ) {
                Text(
                    cat,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun CourseCard(c: Course, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().clickableNoRipple(onClick)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFEEF2F9)),
                contentAlignment = Alignment.Center
            ) {
                if (!c.imageUrl.isNullOrBlank()) {
                    AsyncImage(model = c.imageUrl, contentDescription = c.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = TwBlue)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(c.title, fontWeight = FontWeight.Bold, color = TwInk, maxLines = 2, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("₹${c.price.toInt()}", color = TwBlue, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                    if (c.originalPrice > c.price) {
                        Spacer(Modifier.width(8.dp))
                        Text("₹${c.originalPrice.toInt()}", color = TwMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Surface(color = TwBlue, shape = RoundedCornerShape(12.dp)) {
                Text("View ›", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
    }
}

@Composable
fun EmptyNote(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = TwInk)
        Spacer(Modifier.height(4.dp))
        Text(body, color = TwMuted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun openLink(ctx: android.content.Context, url: String) {
    try {
        CustomTabsIntent.Builder().build().launchUrl(ctx, Uri.parse(url))
    } catch (_: Exception) { }
}

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick
)
