package io.loupe.sample

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import io.loupe.Loupe
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Second screen with two fragments, to show screen/fragment tracking in the timeline. */
class CheckoutActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = R.id.checkout_container })
        if (savedInstanceState == null) supportFragmentManager.commit { replace(R.id.checkout_container, CartFragment()) }
    }
}

class CartFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        requireContext().column {
            header("CART")
            label("2 × Coffee beans — Rp 120.000")
            val status = label()
            button("Apply coupon SAVE50") {
                lifecycleScope.launch {
                    status.text = Api.run(Api.Sample("Apply coupon (422)") { Request.Builder().url("https://httpbin.org/status/422").build() })
                }
            }
            button("Continue to payment") {
                Loupe.event("Cart confirmed: 2 items")
                parentFragmentManager.commit { replace(R.id.checkout_container, PaymentFragment()); addToBackStack(null) }
            }
        }
}

class PaymentFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        requireContext().column {
            header("PAYMENT")
            label(if (DebugSettings.newCheckout.value) "New checkout flow (flag ON)" else "Old checkout flow (flag OFF)")
            val status = label()
            button("Pay Rp 120.000") {
                lifecycleScope.launch {
                    status.text = Api.run(Api.Sample("Pay order") {
                        Request.Builder().url(DebugSettings.baseUrl + "/post")
                            .post("""{"order_id":"ORD-77","amount":120000,"method":"ewallet"}""".toRequestBody("application/json".toMediaType()))
                            .build()
                    })
                }
            }
        }
}
