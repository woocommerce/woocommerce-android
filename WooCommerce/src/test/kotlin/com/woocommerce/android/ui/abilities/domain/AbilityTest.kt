package com.woocommerce.android.ui.abilities.domain

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class AbilityTest {
    @Test
    fun `when parse, then picks the method WordPress expects`() {
        // GIVEN
        val methods = mapOf(
            """{ "readonly": true, "destructive": false, "idempotent": true }""" to Ability.RunMethod.GET,
            """{ "readonly": false, "destructive": true, "idempotent": true }""" to Ability.RunMethod.DELETE,
            """{ "readonly": false, "destructive": true, "idempotent": false }""" to Ability.RunMethod.POST,
            """{ "readonly": null, "destructive": null, "idempotent": null }""" to Ability.RunMethod.POST,
            "[]" to Ability.RunMethod.POST,
        )

        methods.forEach { (annotations, method) ->
            // WHEN
            val json = """{ "name": "gift/wrap", "meta": { "annotations": $annotations } }"""
            val ability = Ability.parse(AbilitiesFixtures.json(json))

            // THEN
            assertThat(ability?.runMethod).describedAs(annotations).isEqualTo(method)
        }
    }

    @Test
    fun `given the store's abilities, when parse, then marks only the destructive ones`() {
        val destructive = listOf("add-tracking", "delete-tracking", "issue-invoice", "cancel-invoice")
            .filter { AbilitiesFixtures.ability(it).isDestructive }

        assertThat(destructive).containsExactly("delete-tracking", "cancel-invoice")
    }

    @Test
    fun `given no name, when parse, then returns null`() {
        assertThat(Ability.parse(AbilitiesFixtures.json("{}"))).isNull()
    }
}
