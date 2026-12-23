package `in`.techwindow.academy.checkout

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Box
import `in`.techwindow.academy.auth.AuthManager
import `in`.techwindow.academy.data.Course
import `in`.techwindow.academy.data.SupabaseApi
import `in`.techwindow.academy.ui.theme.LocalTwPalette
import `in`.techwindow.academy.ui.theme.TwBlue
import `in`.techwindow.academy.ui.theme.TwGreen
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Everything needed to show Razorpay's own Checkout UI inside our app (no Chrome tab):
 *  same flow the website uses (place_order RPC -> Edge Function "razorpay" create/verify),
 *  but the actual payment UI runs in a WebView we host, so the user never leaves the app. */
sealed class CheckoutState {
    data object Idle : CheckoutState()
    data object CreatingOrder : CheckoutState()
    data class AwaitingPayment(
        val orderId: String, val keyId: String, val rzOrderId: String,
        val amount: Long, val currency: String, val name: String, val email: String,
    ) : CheckoutState()
    data object Verifying : CheckoutState()
    data class Success(val orderId: String) : CheckoutState()
    data class Failed(val message: String) : CheckoutState()
}

private fun checkoutHtml(p: CheckoutState.AwaitingPayment): String = """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<meta charset="utf-8"></head><body style="margin:0;background:#fff">
<script src="https://checkout.razorpay.com/v1/checkout.js"></script>
<script>
  var options = {
    key: ${JSONObject.quote(p.keyId)},
    order_id: ${JSONObject.quote(p.rzOrderId)},
    amount: ${p.amount},
    currency: ${JSONObject.quote(p.currency)},
    name: "Tech Window",
    description: ${JSONObject.quote("Order #" + p.orderId.take(8).uppercase())},
    prefill: { name: ${JSONObject.quote(p.name)}, email: ${JSONObject.quote(p.email)} },
    theme: { color: "#1d4ed8" },
    handler: function (response) {
      AndroidBridge.onPaymentSuccess(JSON.stringify(response));
    },
    modal: {
      ondismiss: function () { AndroidBridge.onPaymentDismiss(); }
    }
  };
  var rzp = new Razorpay(options);
  rzp.on('payment.failed', function (response) {
    AndroidBridge.onPaymentFailed(JSON.stringify(response));
  });
  rzp.open();
</script>
</body></html>
""".trimIndent()

private class JsBridge(
    private val onPaid: (orderId: String, paymentId: String, signature: String) -> Unit,
    private val onDismissed: () -> Unit,
    private val onFail: (String) -> Unit,
) {
    @JavascriptInterface
    fun onPaymentSuccess(json: String) {
        runCatching {
            val o = JSONObject(json)
            onPaid(o.getString("razorpay_order_id"), o.getString("razorpay_payment_id"), o.getString("razorpay_signature"))
        }.onFailure { onFail("Could not read payment response") }
    }

    @JavascriptInterface
    fun onPaymentDismiss() = onDismissed()

    @JavascriptInterface
    fun onPaymentFailed(json: String) {
        val reason = runCatching { JSONObject(json).optJSONObject("error")?.optString("description") }.getOrNull()
        onFail(reason?.takeIf { it.isNotBlank() } ?: "Payment failed. Please try again.")
    }
}

/** Hosts Razorpay's checkout inside our own window — handles upi://, intent:// etc. links
 *  (for UPI apps) by launching them via Intent, same as Razorpay's own WebView integration guide. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RazorpayWebView(
    context: Context,
    state: CheckoutState.AwaitingPayment,
    onPaid: (rzOrderId: String, rzPaymentId: String, rzSignature: String) -> Unit,
    onDismiss: () -> Unit,
    onFailed: (String) -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val loading = remember { mutableStateOf(true) }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    addJavascriptInterface(JsBridge(onPaid, onDismiss, onFailed), "AndroidBridge")
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                            val url = request.url.toString()
                            if (url.startsWith("http://") || url.startsWith("https://")) return false
                            return try {
                                val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                                context.startActivity(intent)
                                true
                            } catch (_: ActivityNotFoundException) {
                                true // no UPI app installed for this link — just swallow it
                            } catch (_: Exception) {
                                true
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            loading.value = false
                        }
                    }
                    loadDataWithBaseURL("https://checkout.razorpay.com", checkoutHtml(state), "text/html", "utf-8", null)
                }
            }
        )
        if (loading.value) CircularProgressIndicator()
    }
}

/** Full-screen in-app checkout for one course — replaces the old "open the website in Chrome"
 *  Enroll Now button. Creates the order, then hosts Razorpay's own checkout UI in a WebView we
 *  own, so the user never leaves the app. */
@Composable
fun EnrollDialog(course: Course, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalTwPalette.current
    var state by remember { mutableStateOf<CheckoutState>(CheckoutState.Idle) }
    var retryKey by remember { mutableStateOf(0) }

    LaunchedEffect(course.id, retryKey) {
        state = CheckoutState.CreatingOrder
        try {
            val token = AuthManager.accessToken(context)
                ?: run { state = CheckoutState.Failed("Please sign in first (Account tab) to enroll."); return@LaunchedEffect }
            val orderId = SupabaseApi.placeOrder(token, course.id)
            val rz = SupabaseApi.razorpayCreate(token, orderId)
            state = CheckoutState.AwaitingPayment(orderId, rz.keyId, rz.rzOrderId, rz.amount, rz.currency, rz.name, rz.email)
        } catch (e: Exception) {
            state = CheckoutState.Failed(e.message ?: "Could not start checkout")
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = palette.card) {
            when (val s = state) {
                CheckoutState.Idle, CheckoutState.CreatingOrder -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                is CheckoutState.AwaitingPayment -> {
                    RazorpayWebView(
                        context = context, state = s,
                        onPaid = { rzOrderId, rzPaymentId, rzSignature ->
                            scope.launch {
                                state = CheckoutState.Verifying
                                try {
                                    val token = AuthManager.accessToken(context) ?: throw Exception("Session expired, please sign in again")
                                    val status = SupabaseApi.razorpayVerify(token, s.orderId, rzOrderId, rzPaymentId, rzSignature)
                                    state = if (status == "paid") CheckoutState.Success(s.orderId)
                                    else CheckoutState.Failed("Payment received — confirming it, check My Orders in a minute.")
                                } catch (e: Exception) {
                                    state = CheckoutState.Failed(e.message ?: "Could not verify payment")
                                }
                            }
                        },
                        onDismiss = onClose,
                        onFailed = { msg -> state = CheckoutState.Failed(msg) }
                    )
                }
                CheckoutState.Verifying -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text("Confirming your payment…", color = palette.muted)
                        }
                    }
                }
                is CheckoutState.Success -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🎉", style = MaterialTheme.typography.displayMedium)
                            Spacer(Modifier.height(10.dp))
                            Text("Payment successful!", fontWeight = FontWeight.Black, color = palette.ink, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            Text("Your course is unlocked — check it anytime in Account › My Orders.", color = palette.muted, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(20.dp))
                            Button(onClick = onClose, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = TwGreen), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                Text("Done", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                is CheckoutState.Failed -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Could not complete enrollment", fontWeight = FontWeight.Black, color = palette.ink, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(s.message, color = palette.muted, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onClose, modifier = Modifier.height(48.dp)) { Text("Close") }
                                Button(
                                    onClick = { retryKey++ },
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = TwBlue),
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Try again", fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }
    }
}
