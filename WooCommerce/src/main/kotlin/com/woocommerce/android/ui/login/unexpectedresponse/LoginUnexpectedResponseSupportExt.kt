package com.woocommerce.android.ui.login.unexpectedresponse

import androidx.fragment.app.Fragment
import com.woocommerce.android.ui.aisupportchat.AiSupportChatActivity

fun Fragment.openAiSupportChat(event: LoginUnexpectedResponseSupport.OpenAiSupportChat) {
    startActivity(
        AiSupportChatActivity.createLoginUnexpectedResponseIntent(
            context = requireContext(),
            failure = event.failure,
            siteAddress = event.siteAddress
        )
    )
}
