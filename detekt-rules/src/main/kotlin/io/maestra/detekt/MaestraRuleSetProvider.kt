package io.maestra.detekt

import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.RuleSet
import io.gitlab.arturbosch.detekt.api.RuleSetProvider

class MaestraRuleSetProvider : RuleSetProvider {

    override val ruleSetId: String = "maestra"

    override fun instance(config: Config): RuleSet {
        return RuleSet(
            id = ruleSetId,
            rules = listOf(
                GsonSerializedNameRule(config = config),
                UnjustifiedReflectionRule(config = config),
                RuntimeTypeAdapterSubtypeWithoutLabelRule(config = config),
            )
        )
    }
}
