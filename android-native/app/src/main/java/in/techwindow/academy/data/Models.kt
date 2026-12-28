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
    val label: String = "",
    val points: List<String> = emptyList(),
    @SerialName("teacher_id") val teacherId: String? = null,
    @SerialName("approval_status") val approvalStatus: String = "approved",
    @SerialName("reject_reason") val rejectReason: String? = null,
)

@Serializable
data class Teacher(
    val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("full_name") val fullName: String = "",
    val email: String = "",
    val phone: String? = null,
    val category: String? = null,
    val bio: String? = null,
    val experience: String? = null,
    @SerialName("portfolio_url") val portfolioUrl: String? = null,
    val status: String = "pending",
    @SerialName("commission_pct") val commissionPct: Double? = null,
    @SerialName("reject_reason") val rejectReason: String? = null,
)

@Serializable
data class TeacherSale(
    @SerialName("order_date") val orderDate: String = "",
    @SerialName("order_status") val orderStatus: String = "",
    val title: String = "",
    val price: Double = 0.0,
    @SerialName("teacher_share") val teacherShare: Double = 0.0,
)

@Serializable
data class TeacherPayout(
    val id: String,
    val amount: Double = 0.0,
    val note: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class CourseLesson(
    val id: String,
    val title: String = "",
    @SerialName("storage_path") val storagePath: String = "",
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("storage_provider") val storageProvider: String = "supabase",
    @SerialName("enc_key") val encKey: String? = null,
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
    @SerialName("product_id") val productId: String? = null,
)

@Serializable
data class PaymentRow(
    val id: String,
    val amount: Double = 0.0,
    val provider: String = "",
    val status: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("paid_at") val paidAt: String? = null,
    @SerialName("txn_ref") val txnRef: String? = null,
    @SerialName("razorpay_order_id") val razorpayOrderId: String? = null,
    @SerialName("razorpay_payment_id") val razorpayPaymentId: String? = null,
)

@Serializable
data class OrderRow(
    val id: String,
    val total: Double = 0.0,
    val status: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("order_items") val items: List<OrderItemRow> = emptyList(),
    val payments: List<PaymentRow> = emptyList(),
)

@Serializable
data class RzpCreateResponse(
    @SerialName("key_id") val keyId: String = "",
    @SerialName("rz_order_id") val rzOrderId: String = "",
    val amount: Long = 0,
    val currency: String = "INR",
    val email: String = "",
    val name: String = "",
    val error: String? = null,
)

@Serializable
data class RzpVerifyResponse(
    val status: String? = null,
    val error: String? = null,
)

const val SUPABASE_URL = "https://nynjkqkxvoqieobmndyi.supabase.co"
const val SUPABASE_ANON_KEY = "sb_publishable_1XtdYsv37aJz18WaGLq0fg_RMr4Z-M9"
// Supabase's Auth (GoTrue) endpoints — /auth/v1/user, /auth/v1/token — validate the
// apikey header as a JWT and reject the newer opaque "sb_publishable_..." key with a
// silent 401, even though that key works fine for /rest/v1 and /storage/v1. Auth calls
// must use this legacy anon JWT key instead.
const val SUPABASE_AUTH_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im55bmprcWt4dm9xaWVvYm1uZHlpIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY0ODcxNzQsImV4cCI6MjExMjA2MzE3NH0.xn4sxtLQ3FBrOXj-qud4_Hv6Rj4NbEH6O6YZx07_9Ik"
