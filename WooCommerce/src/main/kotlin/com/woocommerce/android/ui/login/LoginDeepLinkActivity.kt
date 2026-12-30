package com.woocommerce.android.ui.login

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

class LoginDeepLinkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uri = intent?.data
        if (isAllowedLoginDeepLink(intent?.action, uri?.scheme, uri?.authority)) {
            startActivity(
                Intent(this, LoginActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = uri
                }
            )
        }

        finish()
    }
}

internal fun isAllowedLoginDeepLink(action: String?, scheme: String?, authority: String?): Boolean =
    action == Intent.ACTION_VIEW &&
        scheme == WOOCOMMERCE_SCHEME &&
        authority in ALLOWED_AUTHORITIES

private const val WOOCOMMERCE_SCHEME = "woocommerce"
private val ALLOWED_AUTHORITIES = setOf(LoginActivity.APP_LOGIN_AUTHORITY, LoginActivity.QR_LOGIN_AUTHORITY)
