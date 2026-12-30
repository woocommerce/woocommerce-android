package org.wordpress.android.fluxc.persistence

import org.wordpress.android.fluxc.domain.Addon
import org.wordpress.android.fluxc.model.ProductWithMetaData
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.addons.RemoteAddonDto
import org.wordpress.android.fluxc.model.metadata.MetaDataParentItemType
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.metadata.get
import org.wordpress.android.fluxc.network.rest.wpcom.wc.addons.mappers.MappingRemoteException
import org.wordpress.android.fluxc.network.rest.wpcom.wc.addons.mappers.RemoteAddonMapper
import org.wordpress.android.fluxc.persistence.dao.AddonsDao
import org.wordpress.android.fluxc.persistence.dao.MetaDataDao
import org.wordpress.android.fluxc.persistence.dao.ProductsDao
import org.wordpress.android.fluxc.persistence.entity.MetaDataEntity
import org.wordpress.android.fluxc.utils.AppLogWrapper
import org.wordpress.android.util.AppLog.T.API
import javax.inject.Inject

class ProductStorageHelper @Inject internal constructor(
    private val productsDao: ProductsDao,
    private val metaDataDao: MetaDataDao,
    private val addonsDao: AddonsDao,
    private val logger: AppLogWrapper
) {
    suspend fun getProduct(site: SiteModel, remoteProductId: Long): ProductWithMetaData? {
        val product = productsDao.getProduct(site.id, remoteProductId) ?: return null
        val metadata = getProductMetadata(site, remoteProductId)
        return ProductWithMetaData(product, metadata)
    }

    suspend fun getProductMetadata(site: SiteModel, remoteProductId: Long): List<WCMetaData> {
        return metaDataDao.getMetaData(site.localId(), remoteProductId).map { it.toDomainModel() }
    }

    suspend fun upsertProduct(productWithMetaData: ProductWithMetaData) {
        productsDao.upsertProduct(productWithMetaData.product)
        updateMetaDataAndAddons(productWithMetaData)
    }

    suspend fun upsertProducts(productsWithMetaData: List<ProductWithMetaData>) {
        productsDao.upsertProducts(productsWithMetaData.map { it.product })
        productsWithMetaData.forEach { updateMetaDataAndAddons(it) }
    }

    private suspend fun updateMetaDataAndAddons(productWithMetaData: ProductWithMetaData) {
        val (product, metadata) = productWithMetaData
        metaDataDao.updateMetaData(
            parentItemId = product.remoteProductId,
            localSiteId = product.localSiteId,
            metaData = metadata.map {
                MetaDataEntity.fromDomainModel(
                    metaData = it,
                    localSiteId = product.localSiteId,
                    parentItemId = product.remoteProductId,
                    parentItemType = MetaDataParentItemType.PRODUCT
                )
            }
        )
        addonsDao.cacheProductAddons(
            productRemoteId = product.remoteId,
            localSiteId = product.localSiteId,
            addons = extractAddons(metadata)
        )
    }

    private fun extractAddons(metaData: List<WCMetaData>): List<Addon> =
        metaData[WCMetaData.AddOnsMetadataKeys.ADDONS_METADATA_KEY]
            ?.let { RemoteAddonDto.fromMetaDataValue(it.value) }
            .orEmpty()
            .mapNotNull { remoteAddonDto ->
                try {
                    RemoteAddonMapper.toDomain(remoteAddonDto)
                } catch (exception: MappingRemoteException) {
                    logger.e(API, "Exception while parsing $remoteAddonDto: ${exception.message}")
                    null
                }
            }

    suspend fun deleteProduct(site: SiteModel, remoteProductId: Long) {
        productsDao.deleteProduct(site.id, remoteProductId)
        metaDataDao.deleteMetaData(site.localId(), remoteProductId)
    }

    suspend fun deleteProductsForSite(site: SiteModel) {
        productsDao.deleteProducts(site.id)
        metaDataDao.deleteMetaDataForSite(site.localId(), MetaDataParentItemType.PRODUCT)
    }
}
