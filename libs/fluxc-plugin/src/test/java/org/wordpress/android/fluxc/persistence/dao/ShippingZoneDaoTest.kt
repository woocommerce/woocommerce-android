package org.wordpress.android.fluxc.persistence.dao

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.persistence.DatabaseTestRule
import org.wordpress.android.fluxc.persistence.entity.ShippingZoneEntity
import org.wordpress.android.fluxc.persistence.entity.ShippingZoneMethodEntity

@RunWith(RobolectricTestRunner::class)
class ShippingZoneDaoTest {
    @Rule
    @JvmField
    val databaseRule = DatabaseTestRule(ApplicationProvider.getApplicationContext())

    private lateinit var sut: ShippingZoneDao

    private val defaultSiteId = LocalId(1)
    private val otherSiteId = LocalId(2)

    @Before
    fun setUp() {
        sut = databaseRule.db.shippingZoneDao
    }

    @Test
    fun `given zones out of order, when observing zones, then they are sorted with zone 0 last`(): Unit =
        runBlocking {
            sut.insertZones(
                listOf(
                    zoneEntity(id = 0L, sortOrder = 0),
                    zoneEntity(id = 2L, sortOrder = 2),
                    zoneEntity(id = 1L, sortOrder = 1)
                )
            )

            val zones = sut.observeZones(defaultSiteId).first()

            assertThat(zones.map { it.id }).containsExactly(1L, 2L, 0L)
        }

    @Test
    fun `given methods out of order, when observing methods, then they are sorted by sort order`(): Unit =
        runBlocking {
            val first = methodEntity(instanceId = 5L, sortOrder = 0)
            val second = methodEntity(instanceId = 3L, sortOrder = 1)
            sut.insertZoneMethods(listOf(second, first))

            val methods = sut.observeZoneMethods(defaultSiteId).first()

            assertThat(methods).containsExactly(first, second)
        }

    @Test
    fun `given saved zones, when updating zones, then they are replaced`(): Unit = runBlocking {
        sut.updateZones(
            defaultSiteId,
            listOf(zoneEntity(id = 1L), zoneEntity(id = 2L)),
            listOf(methodEntity(instanceId = 1L, zoneId = 1L), methodEntity(instanceId = 2L, zoneId = 2L))
        )
        val newZone = zoneEntity(id = 3L, name = "EU")
        val newMethod = methodEntity(instanceId = 4L, zoneId = 3L, title = "Express", cost = "20")

        sut.updateZones(defaultSiteId, listOf(newZone), listOf(newMethod))

        assertThat(sut.observeZones(defaultSiteId).first()).containsExactly(newZone)
        assertThat(sut.observeZoneMethods(defaultSiteId).first()).containsExactly(newMethod)
    }

    @Test
    fun `given saved zones, when updating with empty lists, then the site's zones are cleared`(): Unit =
        runBlocking {
            sut.updateZones(defaultSiteId, listOf(zoneEntity(id = 1L)), listOf(methodEntity(instanceId = 1L)))

            sut.updateZones(defaultSiteId, emptyList(), emptyList())

            assertThat(sut.observeZones(defaultSiteId).first()).isEmpty()
            assertThat(sut.observeZoneMethods(defaultSiteId).first()).isEmpty()
        }

    @Test
    fun `given zones for another site, when updating zones, then the other site is untouched`(): Unit =
        runBlocking {
            val otherZone = zoneEntity(id = 1L, siteId = otherSiteId)
            val otherMethod = methodEntity(instanceId = 1L, siteId = otherSiteId)
            sut.updateZones(otherSiteId, listOf(otherZone), listOf(otherMethod))

            sut.updateZones(defaultSiteId, listOf(zoneEntity(id = 2L)), listOf(methodEntity(instanceId = 2L)))
            sut.updateZones(defaultSiteId, emptyList(), emptyList())

            assertThat(sut.observeZones(otherSiteId).first()).containsExactly(otherZone)
            assertThat(sut.observeZoneMethods(otherSiteId).first()).containsExactly(otherMethod)
        }

    @Test
    fun `given saved methods, when getting a method by instance id, then only the site's match is returned`(): Unit =
        runBlocking {
            val method = methodEntity(instanceId = 5L, title = "2-Day", cost = "35")
            sut.insertZoneMethods(listOf(method, methodEntity(instanceId = 6L, siteId = otherSiteId)))

            assertThat(sut.getZoneMethod(defaultSiteId, 5L)).isEqualTo(method)
            assertThat(sut.getZoneMethod(defaultSiteId, 6L)).isNull()
            assertThat(sut.getZoneMethod(defaultSiteId, 7L)).isNull()
        }

    private fun zoneEntity(
        id: Long,
        siteId: LocalId = defaultSiteId,
        name: String = "Zone $id",
        sortOrder: Int = 0
    ) = ShippingZoneEntity(
        localSiteId = siteId,
        id = id,
        name = name,
        sortOrder = sortOrder
    )

    private fun methodEntity(
        instanceId: Long,
        siteId: LocalId = defaultSiteId,
        zoneId: Long = 1L,
        title: String = "Flat rate",
        sortOrder: Int = 0,
        cost: String? = null
    ) = ShippingZoneMethodEntity(
        localSiteId = siteId,
        instanceId = instanceId,
        zoneId = zoneId,
        methodId = "flat_rate",
        title = title,
        sortOrder = sortOrder,
        cost = cost
    )
}
