package `in`.techwindow.academy.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

@Serializable
data class Course(
    val id: String,
    val title: String = "",
    val description: String = "",
    @SerialName("image_url") val imageUrl: String? = null,
    val price: Double = 0.0,
    @SerialName("original_price") val originalPrice: Double = 0.0,
    val category: String = "",
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class Banner(
    val id: String,
    @SerialName("image_url") val imageUrl: String = "",
    @SerialName("link_url") val linkUrl: String? = null,
    val title: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
data class VideoRow(
    val id: String,
    val url: String = "",
    val title: String? = null,
    @SerialName("is_master") val isMaster: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
data class SettingRow(
    val key: String,
    val value: String? = null,
)

data class Settings(val map: Map<String, String> = emptyMap()) {
    operator fun get(key: String): String? = map[key]
}

@Serializable
data class OrderItemRow(
    val id: String,
    val title: String = "",
    val price: Double = 0.0,
)

@Serializable
data class OrderRow(
    val id: String,
    val total: Double = 0.0,
    val status: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("order_items") val items: List<OrderItemRow> = emptyList(),
)

const val SUPABASE_URL = "https://nynjkqkxvoqieobmndyi.supabase.co"
const val SUPABASE_ANON_KEY = "sb_publishable_1XtdYsv37aJz18WaGLq0fg_RMr4Z-M9"
