package com.woocommerce.android.ui.login.unexpectedresponse

import com.woocommerce.android.viewmodel.MultiLiveEvent
import javax.inject.Inject

class LoginUnexpectedResponseSupport @Inject constructor() {
    fun contactSupportEvent(
        failure: LoginUnexpectedResponseFailure,
        siteAddress: String?
    ): MultiLiveEvent.Event = OpenAiSupportChat(failure, siteAddress)

    data class OpenAiSupportChat(
        val failure: LoginUnexpectedResponseFailure,
        val siteAddress: String?
    ) : MultiLiveEvent.Event()
}
