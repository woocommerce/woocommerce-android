package com.woocommerce.android.config

import com.google.gson.JsonParser
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class RemoteConfigKeyTest {
    @Test
    fun `when decoding a string key, then only JSON strings pass so a number is never read as text`() {
        val key = RemoteConfigKey.string("key", "default")

        assertThat(key.decode(json("\"11.0\""))).isEqualTo("11.0")
        assertThat(key.decode(json("7"))).isNull()
        assertThat(key.decode(json("true"))).isNull()
    }

    @Test
    fun `when decoding an int key, then only whole numbers in the signed 32-bit range pass, as on iOS`() {
        val key = RemoteConfigKey.int("key", -1)

        assertThat(key.decode(json("5"))).isEqualTo(5)
        assertThat(key.decode(json("5.0"))).isEqualTo(5)
        assertThat(key.decode(json("2147483647"))).isEqualTo(Int.MAX_VALUE)
        assertThat(key.decode(json("-2147483648"))).isEqualTo(Int.MIN_VALUE)
        assertThat(key.decode(json("5.5"))).isNull()
        assertThat(key.decode(json("2147483648"))).isNull()
        assertThat(key.decode(json("3000000000"))).isNull()
        assertThat(key.decode(json("\"5\""))).isNull()
        assertThat(key.decode(json("true"))).isNull()
    }

    @Test
    fun `when decoding a double key, then any JSON number passes since JSON has one number type`() {
        val key = RemoteConfigKey.double("key", -1.0)

        assertThat(key.decode(json("1"))).isEqualTo(1.0)
        assertThat(key.decode(json("1.5"))).isEqualTo(1.5)
        assertThat(key.decode(json("\"1.5\""))).isNull()
        assertThat(key.decode(json("true"))).isNull()
    }

    @Test
    fun `when decoding a boolean key, then only JSON booleans pass so numbers and text are not taken as true`() {
        val key = RemoteConfigKey.boolean("key", false)

        assertThat(key.decode(json("true"))).isTrue()
        assertThat(key.decode(json("1"))).isNull()
        assertThat(key.decode(json("\"true\""))).isNull()
    }

    private fun json(text: String) = JsonParser.parseString(text).asJsonPrimitive
}
