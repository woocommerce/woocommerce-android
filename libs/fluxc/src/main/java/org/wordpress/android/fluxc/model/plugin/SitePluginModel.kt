package org.wordpress.android.fluxc.model.plugin

import androidx.room.ColumnInfo
import androidx.room.Entity
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId

@Entity(
    tableName = "SitePluginEntity",
    primaryKeys = ["siteId", "name", "slug"]
)
data class SitePluginModel(
    val siteId: LocalId,
    val name: String,
    val version: String,
    val slug: String,
    val authorName: String,
    @ColumnInfo(name = "isActive")
    val isActive: Boolean
)

// A store can have copies of a plugin in different folders, and only the active one runs.
// Without an active copy, the default folder comes first, because the others are likely backups.
fun List<SitePluginModel>.findPlugin(pluginName: String): SitePluginModel? {
    val fileName = pluginName.substringAfterLast('/')
    val copies = filter { it.name.substringAfterLast('/') == fileName }
    return copies.firstOrNull { it.isActive }
        ?: copies.firstOrNull { it.name == "$fileName/$fileName" }
        ?: copies.firstOrNull()
}
