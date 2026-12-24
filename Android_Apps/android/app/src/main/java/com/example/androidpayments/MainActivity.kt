package com.example.androidpayments

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.CFSession
import com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback
import com.cashfree.pg.core.api.exception.CFException
import com.cashfree.pg.core.api.utils.CFErrorResponse
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutPayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutTheme
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity(), PaymentResultWithDataListener, CFCheckoutResponseCallback {
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private lateinit var nameInput: EditText
    private lateinit var emailInput: EditText
    private lateinit var phoneInput: EditText
    private lateinit var statusText: TextView
    private lateinit var razorpayButton: Button
    private lateinit var cashfreeButton: Button
    private var activeCashfreeOrderId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        nameInput = findViewById(R.id.customerName)
        emailInput = findViewById(R.id.customerEmail)
        phoneInput = findViewById(R.id.customerPhone)
        statusText = findViewById(R.id.paymentStatus)
        razorpayButton = findViewById(R.id.razorpayButton)
        cashfreeButton = findViewById(R.id.cashfreeButton)

        Checkout.preload(applicationContext)
        try {
            CFPaymentGatewayService.getInstance().setCheckoutCallback(this)
        } catch (error: CFException) {
            showStatus("Cashfree SDK setup failed: ${error.message}")
        }

        razorpayButton.setOnClickListener { startRazorpayPayment() }
        cashfreeButton.setOnClickListener { startCashfreePayment() }
    }

    private fun customerDetails(): JSONObject {
        return JSONObject()
            .put("name", nameInput.text.toString().trim())
            .put("email", emailInput.text.toString().trim())
            .put("phone", phoneInput.text.toString().trim())
    }

    private fun setLoading(loading: Boolean) {
        razorpayButton.isEnabled = !loading
        cashfreeButton.isEnabled = !loading
        if (loading) showStatus("Creating secure payment order…")
    }

    private fun startRazorpayPayment() {
        setLoading(true)
        postJson("/api/payments/razorpay/orders", JSONObject()) { result ->
            setLoading(false)
            result.onSuccess { order ->
                try {
                    val checkout = Checkout()
                    checkout.setKeyID(order.getString("keyId"))
                    val options = JSONObject()
                        .put("name", "Payments Demo")
                        .put("description", "Sandbox purchase")
                        .put("currency", order.getString("currency"))
                        .put("amount", order.getInt("amount"))
                        .put("order_id", order.getString("orderId"))
                        .put(
                            "prefill",
                            JSONObject()
                                .put("name", nameInput.text.toString().trim())
                                .put("email", emailInput.text.toString().trim())
                                .put("contact", phoneInput.text.toString().trim()),
                        )
                    checkout.open(this, options)
                    showStatus("Complete the payment in Razorpay Checkout.")
                } catch (error: Exception) {
                    showStatus("Could not open Razorpay Checkout: ${error.message}")
                }
            }.onFailure { error ->
                showStatus(error.message ?: "Could not create Razorpay order.")
            }
        }
    }

    private fun startCashfreePayment() {
        setLoading(true)
        val body = JSONObject().put("customer", customerDetails())
        postJson("/api/payments/cashfree/orders", body) { result ->
            setLoading(false)
            result.onSuccess { order ->
                activeCashfreeOrderId = order.getString("orderId")
                try {
                    val environment = if (order.getString("environment") == "SANDBOX") {
                        CFSession.Environment.SANDBOX
                    } else {
                        CFSession.Environment.PRODUCTION
                    }
                    val session = CFSession.CFSessionBuilder()
                        .setEnvironment(environment)
                        .setPaymentSessionID(order.getString("paymentSessionId"))
                        .setOrderId(order.getString("orderId"))
                        .build()
                    val theme = CFWebCheckoutTheme.CFWebCheckoutThemeBuilder()
                        .setNavigationBarBackgroundColor("#263238")
                        .setNavigationBarTextColor("#FFFFFF")
                        .build()
                    val payment = CFWebCheckoutPayment.CFWebCheckoutPaymentBuilder()
                        .setSession(session)
                        .setCFWebCheckoutUITheme(theme)
                        .build()
                    CFPaymentGatewayService.getInstance().doPayment(this, payment)
                    showStatus("Complete the payment in Cashfree Checkout.")
                } catch (error: Exception) {
                    showStatus("Could not open Cashfree Checkout: ${error.message}")
                }
            }.onFailure { error ->
                showStatus(error.message ?: "Could not create Cashfree order.")
            }
        }
    }

    override fun onPaymentSuccess(razorpayPaymentId: String?, data: PaymentData?) {
        val orderId = data?.orderId
        val paymentId = data?.paymentId ?: razorpayPaymentId
        val signature = data?.signature
        if (orderId.isNullOrBlank() || paymentId.isNullOrBlank() || signature.isNullOrBlank()) {
            showStatus("Razorpay returned incomplete payment details; contact support.")
            return
        }

        setLoading(true)
        val body = JSONObject()
            .put("orderId", orderId)
            .put("paymentId", paymentId)
            .put("signature", signature)
        postJson("/api/payments/razorpay/verify", body) { result ->
            setLoading(false)
            result.onSuccess { verification ->
                showStatus(
                    if (verification.optBoolean("verified")) {
                        "Razorpay payment verified."
                    } else {
                        "Razorpay payment is not captured yet (${verification.optString("status")})."
                    },
                )
            }.onFailure { error ->
                showStatus(error.message ?: "Could not verify Razorpay payment.")
            }
        }
    }

    override fun onPaymentError(code: Int, description: String?, data: PaymentData?) {
        showStatus("Razorpay checkout did not complete (code $code): ${description ?: "No details"}")
    }

    override fun onPaymentVerify(orderId: String) {
        if (orderId != activeCashfreeOrderId) {
            showStatus("Cashfree returned an unexpected order.")
            return
        }
        setLoading(true)
        postJson(
            "/api/payments/cashfree/verify",
            JSONObject().put("orderId", orderId),
        ) { result ->
            setLoading(false)
            result.onSuccess { verification ->
                showStatus(
                    if (verification.optBoolean("verified")) {
                        "Cashfree payment verified."
                    } else {
                        "Cashfree payment is not paid yet (${verification.optString("status")})."
                    },
                )
            }.onFailure { error ->
                showStatus(error.message ?: "Could not verify Cashfree payment.")
            }
        }
    }

    override fun onPaymentFailure(error: CFErrorResponse, orderId: String) {
        showStatus("Cashfree checkout did not complete: ${error.message}")
    }

    private fun postJson(
        path: String,
        body: JSONObject,
        onResult: (Result<JSONObject>) -> Unit,
    ) {
        networkExecutor.execute {
            val result = runCatching {
                val connection = (URL("${BuildConfig.PAYMENTS_API_BASE_URL}$path")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.useConnection {
                    connection.outputStream.bufferedWriter().use { writer ->
                        writer.write(body.toString())
                    }
                    val statusCode = connection.responseCode
                    val responseStream = if (statusCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }
                    val responseBody = responseStream?.bufferedReader()?.use { it.readText() }
                        ?: "{}"
                    val responseJson = JSONObject(responseBody)
                    if (statusCode !in 200..299) {
                        throw IllegalStateException(
                            responseJson.optString("error", "Payment API returned HTTP $statusCode."),
                        )
                    }
                    responseJson
                }
            }
            runOnUiThread { onResult(result) }
        }
    }

    private inline fun <T> HttpURLConnection.useConnection(block: () -> T): T {
        try {
            return block()
        } finally {
            disconnect()
        }
    }

    private fun showStatus(message: String) {
        if (!::statusText.isInitialized) return
        runOnUiThread {
            statusText.text = message
            statusText.visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        networkExecutor.shutdown()
        super.onDestroy()
    }
}
