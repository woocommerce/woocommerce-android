package com.woocommerce.android.ui.woopos.parkedcarts

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosParkedCartSnapshotTest {
    private val iosJson = """{"version":1,"rows":[{"type":"product","productID":12,"name":"Apples","quantity":2},""" +
        """{"type":"variation","productID":30,"variationID":31,"name":"Jam - Large","quantity":1},""" +
        """{"type":"coupon","code":"save10"},""" +
        """{"type":"customAmount","name":"Tip","amount":"2.50","isTaxable":false}]}"""

    private val rows = listOf(
        WooPosParkedCartSnapshot.Row.Product(12, "Apples", 2),
        WooPosParkedCartSnapshot.Row.Variation(30, 31, "Jam - Large", 1),
        WooPosParkedCartSnapshot.Row.Coupon("save10"),
        WooPosParkedCartSnapshot.Row.CustomAmount("Tip", "2.50", false)
    )

    @Test
    fun `when decoding iOS JSON, then returns all row types`() {
        val result = WooPosParkedCartSnapshot.decode(iosJson)

        assertThat(result).isEqualTo(SnapshotResult.Success(WooPosParkedCartSnapshot(rows = rows)))
    }

    @Test
    fun `when encoding then decoding, then rows are equal`() {
        val encoded = WooPosParkedCartSnapshot(rows = rows).encode()

        assertThat(encoded).contains("\"type\":\"customAmount\"")
        assertThat(encoded).contains("\"productID\":12")
        assertThat(encoded).contains("\"version\":1")
        assertThat(WooPosParkedCartSnapshot.decode(encoded))
            .isEqualTo(SnapshotResult.Success(WooPosParkedCartSnapshot(rows = rows)))
    }

    @Test
    fun `given version 2, when decoding, then UnsupportedVersion(2)`() {
        val result = WooPosParkedCartSnapshot.decode("""{"version":2,"rows":[{"type":"future"}]}""")

        assertThat(result).isEqualTo(SnapshotResult.UnsupportedVersion(2))
    }

    @Test
    fun `given unknown row type, when decoding, then Unreadable`() {
        val result = WooPosParkedCartSnapshot.decode("""{"version":1,"rows":[{"type":"future"}]}""")

        assertThat(result).isEqualTo(SnapshotResult.Unreadable)
    }

    @Test
    fun `given null, when decoding, then Missing`() {
        assertThat(WooPosParkedCartSnapshot.decode(null)).isEqualTo(SnapshotResult.Missing)
    }

    @Test
    fun `given not JSON, when decoding, then Unreadable`() {
        assertThat(WooPosParkedCartSnapshot.decode("nope")).isEqualTo(SnapshotResult.Unreadable)
    }
}
