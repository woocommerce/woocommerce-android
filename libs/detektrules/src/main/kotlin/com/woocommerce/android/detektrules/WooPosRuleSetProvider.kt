package com.woocommerce.android.detektrules

import com.woocommerce.android.detektrules.woopos.WooPosAuthenticatedWebViewRule
import com.woocommerce.android.detektrules.woopos.WooPosDesignSystemButtonUsageRule
import com.woocommerce.android.detektrules.woopos.WooPosDesignSystemColorUsageRule
import com.woocommerce.android.detektrules.woopos.WooPosDesignSystemComponentSizeUsageRule
import com.woocommerce.android.detektrules.woopos.WooPosDesignSystemCornerRadiusUsageRule
import com.woocommerce.android.detektrules.woopos.WooPosDesignSystemElevationUsageRule
import com.woocommerce.android.detektrules.woopos.WooPosDesignSystemSpacingUsageRule
import com.woocommerce.android.detektrules.woopos.WooPosDesignSystemTextUsageRule
import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.RuleSet
import io.gitlab.arturbosch.detekt.api.RuleSetProvider

class WooPosRuleSetProvider : RuleSetProvider {
    override val ruleSetId: String = "WooPosRules"

    override fun instance(config: Config) = RuleSet(
        ruleSetId,
        listOf(
            WooPosAuthenticatedWebViewRule(config),
            WooPosDesignSystemSpacingUsageRule(config),
            WooPosDesignSystemCornerRadiusUsageRule(config),
            WooPosDesignSystemComponentSizeUsageRule(config),
            WooPosDesignSystemElevationUsageRule(config),
            WooPosDesignSystemColorUsageRule(config),
            WooPosDesignSystemTextUsageRule(config),
            WooPosDesignSystemButtonUsageRule(config),
        )
    )
}
