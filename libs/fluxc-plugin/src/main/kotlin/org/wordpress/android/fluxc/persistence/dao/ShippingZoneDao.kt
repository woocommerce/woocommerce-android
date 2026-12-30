package org.wordpress.android.fluxc.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.persistence.entity.ShippingZoneEntity
import org.wordpress.android.fluxc.persistence.entity.ShippingZoneMethodEntity

@Dao
abstract class ShippingZoneDao {
    // Zone 0 ("Locations not covered by your other zones") goes last, as in wp-admin.
    @Query("SELECT * FROM ShippingZone WHERE localSiteId = :localSiteId ORDER BY id = 0, sortOrder, id")
    abstract fun observeZones(localSiteId: LocalId): Flow<List<ShippingZoneEntity>>

    @Query("SELECT * FROM ShippingZoneMethod WHERE localSiteId = :localSiteId ORDER BY sortOrder, instanceId")
    abstract fun observeZoneMethods(localSiteId: LocalId): Flow<List<ShippingZoneMethodEntity>>

    @Query("SELECT * FROM ShippingZoneMethod WHERE localSiteId = :localSiteId AND instanceId = :instanceId")
    abstract suspend fun getZoneMethod(localSiteId: LocalId, instanceId: Long): ShippingZoneMethodEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertZones(zones: List<ShippingZoneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertZoneMethods(methods: List<ShippingZoneMethodEntity>)

    @Query("DELETE FROM ShippingZone WHERE localSiteId = :localSiteId")
    abstract suspend fun deleteZonesForSite(localSiteId: LocalId)

    @Query("DELETE FROM ShippingZoneMethod WHERE localSiteId = :localSiteId")
    abstract suspend fun deleteZoneMethodsForSite(localSiteId: LocalId)

    @Transaction
    open suspend fun updateZones(
        localSiteId: LocalId,
        zones: List<ShippingZoneEntity>,
        methods: List<ShippingZoneMethodEntity>
    ) {
        deleteZonesForSite(localSiteId)
        deleteZoneMethodsForSite(localSiteId)
        insertZones(zones)
        insertZoneMethods(methods)
    }
}
