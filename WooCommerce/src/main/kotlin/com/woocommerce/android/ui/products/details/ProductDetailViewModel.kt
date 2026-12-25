package com.woocommerce.android.ui.products.details

import android.content.DialogInterface
import android.net.Uri
import android.os.Parcelable
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.AppConstants
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.AppUrls
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.IsScreenInTwoPaneLayout
import com.woocommerce.android.analytics.deviceTypeToAnalyticsString
import com.woocommerce.android.extensions.addNewItem
import com.woocommerce.android.extensions.clearList
import com.woocommerce.android.extensions.containsItem
import com.woocommerce.android.extensions.fastStripHtml
import com.woocommerce.android.extensions.getList
import com.woocommerce.android.extensions.isEligibleForAI
import com.woocommerce.android.extensions.isEmpty
import com.woocommerce.android.extensions.isSitePublic
import com.woocommerce.android.extensions.orNullIfEmpty
import com.woocommerce.android.extensions.removeItem
import com.woocommerce.android.media.MediaFilesRepository
import com.woocommerce.android.media.MediaFilesRepository.UploadResult
import com.woocommerce.android.model.Component
import com.woocommerce.android.model.Product
import com.woocommerce.android.model.ProductAggregate
import com.woocommerce.android.model.ProductAttribute
import com.woocommerce.android.model.ProductCategory
import com.woocommerce.android.model.ProductFile
import com.woocommerce.android.model.ProductGlobalAttribute
import com.woocommerce.android.model.ProductTag
import com.woocommerce.android.model.RequestResult
import com.woocommerce.android.model.SubscriptionDetails
import com.woocommerce.android.model.SubscriptionPeriod
import com.woocommerce.android.model.UiString
import com.woocommerce.android.model.UiString.UiStringText
import com.woocommerce.android.model.addTags
import com.woocommerce.android.model.sortCategories
import com.woocommerce.android.model.toAppModel
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.blaze.IsBlazeEnabled
import com.woocommerce.android.ui.blaze.IsProductCurrentlyPromoted
import com.woocommerce.android.ui.common.webview.CanAutoAuthenticateInWebView
import com.woocommerce.android.ui.customfields.CustomFieldsRepository
import com.woocommerce.android.ui.media.MediaFileUploadHandler
import com.woocommerce.android.ui.media.getMediaUploadErrorMessage
import com.woocommerce.android.ui.products.AddProductSource.STORE_ONBOARDING
import com.woocommerce.android.ui.products.DuplicateProduct
import com.woocommerce.android.ui.products.GetBundledProductsCount
import com.woocommerce.android.ui.products.GetComponentProducts
import com.woocommerce.android.ui.products.ParameterRepository
import com.woocommerce.android.ui.products.ProductBackorderStatus
import com.woocommerce.android.ui.products.ProductHelper
import com.woocommerce.android.ui.products.ProductNavigationTarget
import com.woocommerce.android.ui.products.ProductStatus
import com.woocommerce.android.ui.products.ProductStatus.DRAFT
import com.woocommerce.android.ui.products.ProductStockStatus
import com.woocommerce.android.ui.products.ProductTaxStatus
import com.woocommerce.android.ui.products.ProductType
import com.woocommerce.android.ui.products.addons.AddonRepository
import com.woocommerce.android.ui.products.categories.ProductCategoriesRepository
import com.woocommerce.android.ui.products.categories.ProductCategoryItemUiModel
import com.woocommerce.android.ui.products.details.ProductDetailBottomSheetBuilder.ProductDetailBottomSheetUiItem
import com.woocommerce.android.ui.products.details.ProductDetailRepository.AddProductResult
import com.woocommerce.android.ui.products.details.ProductDetailViewModel.Companion.DEFAULT_ADD_NEW_PRODUCT_ID
import com.woocommerce.android.ui.products.list.ProductListRepository
import com.woocommerce.android.ui.products.models.ProductPropertyCard
import com.woocommerce.android.ui.products.models.SiteParameters
import com.woocommerce.android.ui.products.settings.ProductCatalogVisibility
import com.woocommerce.android.ui.products.settings.ProductVisibility
import com.woocommerce.android.ui.products.settings.ProductVisibility.PUBLIC
import com.woocommerce.android.ui.products.subscriptions.resetSubscriptionLengthIfThePeriodOrIntervalChanged
import com.woocommerce.android.ui.products.tags.ProductTagsRepository
import com.woocommerce.android.ui.products.userFacingMessage
import com.woocommerce.android.ui.products.variations.VariationListViewModel
import com.woocommerce.android.ui.products.variations.VariationListViewModel.ProgressDialogState
import com.woocommerce.android.ui.products.variations.VariationListViewModel.ShowGenerateVariationsError
import com.woocommerce.android.ui.products.variations.VariationRepository
import com.woocommerce.android.ui.products.variations.domain.GenerateVariationCandidates
import com.woocommerce.android.ui.products.variations.domain.VariationCandidate
import com.woocommerce.android.ui.promobanner.PromoBannerType
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.IsWindowClassLargeThanCompact
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.viewmodel.LiveDataDelegate
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowDialog
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUiStringSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getNullableStateFlow
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import org.wordpress.android.fluxc.store.WCProductStore.ProductError
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType
import java.math.BigDecimal
import java.util.Collections
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@Suppress("EmptyFunctionBlock")
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProductDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val dispatchers: CoroutineDispatchers,
    private val parameterRepository: ParameterRepository,
    private val productRepository: ProductDetailRepository,
    private val networkStatus: NetworkStatus,
    private val currencyFormatter: CurrencyFormatter,
    private val resources: ResourceProvider,
    private val productCategoriesRepository: ProductCategoriesRepository,
    private val productTagsRepository: ProductTagsRepository,
    private val mediaFilesRepository: MediaFilesRepository,
    private val variationRepository: VariationRepository,
    private val mediaFileUploadHandler: MediaFileUploadHandler,
    private val appPrefsWrapper: AppPrefsWrapper,
    private val addonRepository: AddonRepository,
    private val generateVariationCandidates: GenerateVariationCandidates,
    private val duplicateProduct: DuplicateProduct,
    private val tracker: AnalyticsTrackerWrapper,
    private val selectedSite: SelectedSite,
    private val getBundledProductsCount: GetBundledProductsCount,
    private val getComponentProducts: GetComponentProducts,
    private val productListRepository: ProductListRepository,
    private val isBlazeEnabled: IsBlazeEnabled,
    private val isProductCurrentlyPromoted: IsProductCurrentlyPromoted,
    private val isWindowClassLargeThanCompact: IsWindowClassLargeThanCompact,
    private val determineProductPasswordApi: DetermineProductPasswordApi,
    private val customFieldsRepository: CustomFieldsRepository,
    private val canAutoAuthenticateInWebView: CanAutoAuthenticateInWebView
) : ScopedViewModel(savedState) {
    companion object {
        private const val KEY_PRODUCT_PARAMETERS = "key_product_parameters"
        private const val MIN_PUBLISHED_PRODUCTS_FOR_LINKED_PRODUCTS_PROMO = 3
        const val DEFAULT_ADD_NEW_PRODUCT_ID: Long = 0L
    }

    private val navArgs: ProductDetailFragmentArgs by savedState.navArgs()

    /**
     * Fetch product related properties (currency, product dimensions) for the site since we use this
     * variable in many different places in the product detail view such as pricing, shipping.
     */
    private var siteParameters: SiteParameters? = null

    private suspend fun getParameters(): SiteParameters {
        return siteParameters ?: parameterRepository.getParameters(KEY_PRODUCT_PARAMETERS, savedState)
            .also { siteParameters = it }
    }

    private val isTrashActionPossibleFlow: MutableStateFlow<Boolean> = MutableStateFlow(false)

    // Captured at creation: onCleared can run after the merchant switched stores
    private val localSiteId = selectedSite.getSelectedSiteId()

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    // view state for the product detail screen
    @Suppress("OPT_IN_USAGE")
    val productDetailViewStateData = LiveDataDelegate(
        savedState = savedState,
        initialValue = ProductDetailViewState(areImagesAvailable = !selectedSite.get().isPrivate)
    ) { old, new ->
        if (old?.productAggregateDraft != new.productAggregateDraft) {
            new.productAggregateDraft?.let {
                draftChanges.value = it
            }
        }
    }
    private var viewState by productDetailViewStateData

    /**
     * The goal of this is to allow composition of reactive streams using the product draft changes,
     * we need a separate stream because [LiveDataDelegate] supports a single observer.
     */
    private val draftChanges = MutableStateFlow<ProductAggregate?>(null)

    private val storedProductAggregate = MutableStateFlow<ProductAggregate?>(null)

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    // view state for the product categories screen
    @Suppress("OPT_IN_USAGE")
    val productCategoriesViewStateData = LiveDataDelegate(savedState, ProductCategoriesViewState())
    private var productCategoriesViewState by productCategoriesViewStateData

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    // view state for the product tags screen
    @Suppress("OPT_IN_USAGE")
    val productTagsViewStateData = LiveDataDelegate(savedState, ProductTagsViewState())
    private var productTagsViewState by productTagsViewStateData

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    // view state for the product downloads screen
    @Suppress("OPT_IN_USAGE")
    val productDownloadsViewStateData = LiveDataDelegate(savedState, ProductDownloadsViewState())
    private var productDownloadsViewState by productDownloadsViewStateData

    private val _productCategories = MutableLiveData<List<ProductCategory>>()
    val productCategories: LiveData<List<ProductCategory>> = _productCategories

    private val _productTags = MutableLiveData<List<ProductTag>>()
    val productTags: LiveData<List<ProductTag>> = _productTags

    private val _addedProductTags = MutableLiveData<MutableList<ProductTag>>()
    val addedProductTags: MutableLiveData<MutableList<ProductTag>> = _addedProductTags

    private val _attributeList = MutableLiveData<List<ProductAttribute>>()
    val attributeList: LiveData<List<ProductAttribute>> = _attributeList

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    @Suppress("OPT_IN_USAGE")
    val globalAttributeViewStateData = LiveDataDelegate(savedState, GlobalAttributesViewState())
    private var globalAttributesViewState by globalAttributeViewStateData

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    @Suppress("OPT_IN_USAGE")
    val attributeListViewStateData = LiveDataDelegate(savedState, AttributeListViewState())
    private var attributeListViewState by attributeListViewStateData

    private val _globalAttributeList = MutableLiveData<List<ProductGlobalAttribute>>()
    val globalAttributeList: LiveData<List<ProductGlobalAttribute>> = _globalAttributeList

    private val _productDetailCards = MutableLiveData<List<ProductPropertyCard>>()
    val productDetailCards: LiveData<List<ProductPropertyCard>> = _productDetailCards

    private var hasTrackedProductDetailLoaded = false

    private val productCategorySearchQuery = savedState.getNullableStateFlow(this, null, clazz = String::class.java)

    private var cardBuilder: ProductDetailCardBuilder? = null

    private suspend fun getCardBuilder(): ProductDetailCardBuilder {
        return cardBuilder ?: ProductDetailCardBuilder(
            viewModel = this,
            selectedSite = selectedSite,
            resources = resources,
            currencyFormatter = currencyFormatter,
            parameters = getParameters(),
            addonRepository = addonRepository,
            variationRepository = variationRepository,
            appPrefsWrapper = appPrefsWrapper,
            isBlazeEnabled = isBlazeEnabled,
            isProductCurrentlyPromoted = isProductCurrentlyPromoted,
            customFieldsRepository = customFieldsRepository,
            analyticsTrackerWrapper = tracker,
        ).also { cardBuilder = it }
    }

    private val _productDetailBottomSheetList = MutableLiveData<List<ProductDetailBottomSheetUiItem>>()
    val productDetailBottomSheetList: LiveData<List<ProductDetailBottomSheetUiItem>> = _productDetailBottomSheetList

    private val productDetailBottomSheetBuilder by lazy {
        ProductDetailBottomSheetBuilder(
            resources = resources,
            variationRepository = variationRepository,
            customFieldsRepository = customFieldsRepository
        )
    }

    private val _hasChanges = storedProductAggregate
        .combine(draftChanges) { storedProductAggregate, productAggregateDraft ->
            storedProductAggregate?.let { product -> productAggregateDraft?.isSame(product) == false } ?: false
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val hasChanges = _hasChanges.asLiveData()

    /**
     * Returns the filtered list of attributes assigned to the product who are enabled for Variations
     */
    val productDraftVariationAttributes
        get() = viewState.productDraft?.variationEnabledAttributes ?: emptyList()

    /**
     * Returns the complete list of attributes assigned to the product, enabled for variations or not
     */
    val productDraftAttributes
        get() = viewState.productDraft?.attributes ?: emptyList()

    val menuButtonsState = draftChanges
        .filterNotNull()
        .combine(_hasChanges) { draft, hasChanges ->
            Pair(draft.product, hasChanges)
        }
        .combine(isTrashActionPossibleFlow) { (draft, hasChanges), isTrashEnabled ->
            Triple(draft, hasChanges, isTrashEnabled)
        }.map { (productDraft, hasChanges, isTrashEnabled) ->
            val canBeSavedAsDraft = this.isAddNewProductFlow &&
                !isProductStoredAtSite &&
                productDraft.status != DRAFT
            val isNotPublishedUnderCreation = isProductUnderCreation &&
                productDraft.status != ProductStatus.PUBLISH &&
                productDraft.status != ProductStatus.PRIVATE
            val showSaveOptionAsActionWithText = hasChanges && (isNotPublishedUnderCreation || !isProductUnderCreation)
            val isProductPublished = productDraft.status == ProductStatus.PUBLISH
            val isProductPublishedOrPrivate = isProductPublished || productDraft.status == ProductStatus.PRIVATE
            val showPublishOption = !isProductPublishedOrPrivate || isProductUnderCreation

            // Show sharing option only if the product isn't being created.
            val showShareOption = !isProductUnderCreation && selectedSite.get().isSitePublic

            // Show "Share" as an action only if "Save" or "Publish" is not currently shown as an action with text.
            val showShareOptionAsAction =
                showShareOption && !showSaveOptionAsActionWithText && !showPublishOption

            // Show "View Product" option only if the product is published or we can auto-authenticate the user
            // in a WebView.
            val showViewProductOption = !isProductUnderCreation &&
                productDraft.permalink.isNotEmpty() &&
                (isProductPublished || canAutoAuthenticateInWebView(productDraft.permalink))

            MenuButtonsState(
                saveOption = showSaveOptionAsActionWithText,
                saveAsDraftOption = canBeSavedAsDraft,
                publishOption = showPublishOption,
                viewProductOption = showViewProductOption,
                shareOption = showShareOption,
                showShareOptionAsAction = showShareOptionAsAction,
                duplicateOption = isProductStoredAtSite,
                trashOption = !isProductUnderCreation && isTrashEnabled
            )
        }.asLiveData()

    /**
     * Validates if the product exists at the Store or if it's currently defined only inside the app
     *
     * [viewState.productDraft.remoteId]
     * .can be [NULL] - no product draft available yet
     * .can be [DEFAULT_ADD_NEW_PRODUCT_ID] - navArgs.remoteProductId is set to default
     * .can be a valid [ID] - navArgs.remoteProductId was passed with a valid ID
     */
    private val isProductStoredAtSite
        get() = viewState.productDraft?.remoteId != DEFAULT_ADD_NEW_PRODUCT_ID

    /**
     * Returns boolean value of [navArgs.isAddProduct] to determine if the view model was started for the **add** flow
     */
    private val isAddNewProductFlow: Boolean
        get() = navArgs.mode == ProductDetailFragment.Mode.AddNewProduct

    val startMode: ProductDetailFragment.Mode
        get() = navArgs.mode

    /**
     * Validates if the view model was started for the **add** flow AND there is an already valid product to modify.
     */
    val isProductUnderCreation: Boolean
        get() = isAddNewProductFlow && isProductStoredAtSite.not()

    /**
     * Provides the currencyCode for views who requires display prices
     */
    val currencyCode: String
        get() = siteParameters?.currencyCode.orEmpty()

    private var imageUploadsJob: Job? = null
    private val mutex = Mutex()

    init {
        launch { getParameters() }
        start()
    }

    fun start() {
        val isRestoredFromSavedState = viewState.productDraft != null
        if (!isRestoredFromSavedState) {
            initializeViewState()
        } else {
            initializeStoredProductAfterRestoration()
        }
        observeImageUploadEvents()

        if (!navArgs.images.isNullOrEmpty()) {
            mediaFileUploadHandler.enqueueUpload(
                remoteProductId = viewState.productDraft?.remoteId ?: 0L,
                uris = navArgs.images!!.asList()
            )
        }

        observeProductCategorySearchQuery()
        observeCardData()
    }

    /**
     * The detail cards and the "add more details" section depend on two independent sources: the product draft
     * and the product's displayable custom fields (stored separately from the product). Rebuilding on either
     * keeps the section correct regardless of the order the two load in. The custom-fields stream is derived
     * from the draft's remote id (not [navArgs]) so it re-subscribes when a newly-created product gains a real
     * id while the mode is still [ProductDetailFragment.Mode.AddNewProduct].
     */
    private fun observeCardData() {
        draftChanges.filterNotNull()
            .flatMapLatest { draft ->
                if (draft.product.remoteId == DEFAULT_ADD_NEW_PRODUCT_ID) {
                    flowOf(draft)
                } else {
                    customFieldsRepository.observeDisplayableCustomFields(draft.product.remoteId)
                        .map { it.isNotEmpty() }
                        .distinctUntilChanged()
                        .map { draft }
                }
            }
            .onEach { updateCards(it) }
            .launchIn(viewModelScope)
    }

    private fun initializeViewState() {
        when (val mode = navArgs.mode) {
            is ProductDetailFragment.Mode.AddNewProduct -> startAddNewProduct()
            is ProductDetailFragment.Mode.ShowProduct -> {
                loadRemoteProduct(mode.remoteProductId)
            }

            is ProductDetailFragment.Mode.Loading -> {
                viewState = viewState.copy(auxiliaryState = ProductDetailViewState.AuxiliaryState.Loading)
            }

            is ProductDetailFragment.Mode.Empty -> {
                viewState = viewState.copy(
                    auxiliaryState = ProductDetailViewState.AuxiliaryState.Error(
                        R.string.product_detail_product_not_selected
                    )
                )
            }
        }
    }

    private fun startAddNewProduct() {
        val defaultProduct = createDefaultProductForAddFlow()
        viewState = viewState.copy(
            productAggregateDraft = defaultProduct
        )
        updateProductState(defaultProduct)
        trackProductDetailLoaded()
    }

    private fun createDefaultProductForAddFlow(): ProductAggregate {
        val preferredSavedType = appPrefsWrapper.getSelectedProductType()
        // A previously saved type may no longer exist (e.g. the removed "bookable-service"), in which
        // case fromString() resolves to OTHER, whose value is empty; fall back to SIMPLE for the add flow.
        val defaultProductType = ProductType.fromString(preferredSavedType)
            .takeIf { it != ProductType.OTHER } ?: ProductType.SIMPLE
        val isProductVirtual = appPrefsWrapper.isSelectedProductVirtual()
        return ProductHelper.getDefaultProductAggregate(defaultProductType, isProductVirtual)
    }

    private fun initializeStoredProductAfterRestoration() {
        launch {
            if (isAddNewProductFlow && !isProductStoredAtSite) {
                storedProductAggregate.value = createDefaultProductForAddFlow()
            } else {
                when (val mode = navArgs.mode) {
                    is ProductDetailFragment.Mode.ShowProduct -> {
                        restoreStoredProduct(viewState.productDraft?.remoteId ?: mode.remoteProductId)
                    }

                    ProductDetailFragment.Mode.Loading -> {
                        viewState = viewState.copy(auxiliaryState = ProductDetailViewState.AuxiliaryState.Loading)
                    }

                    ProductDetailFragment.Mode.Empty ->
                        viewState = viewState.copy(
                            auxiliaryState = ProductDetailViewState.AuxiliaryState.Error(
                                R.string.product_detail_product_not_selected
                            )
                        )

                    is ProductDetailFragment.Mode.AddNewProduct -> {
                        viewState.productDraft?.remoteId
                            ?.takeIf { it != DEFAULT_ADD_NEW_PRODUCT_ID }
                            ?.let { restoreStoredProduct(it) }
                    }
                }
            }
        }
    }

    private suspend fun restoreStoredProduct(remoteProductId: Long) {
        productRepository.getProductAggregate(remoteProductId)?.let {
            storedProductAggregate.value = it
        }
    }

    fun getProduct() = viewState

    fun getRemoteProductId() = viewState.productDraft?.remoteId ?: DEFAULT_ADD_NEW_PRODUCT_ID

    fun observeProductSpecificAddons(productRemoteId: Long) =
        addonRepository.observeProductSpecificAddons(productRemoteId)

    /**
     * Called when the Share menu button is clicked in Product detail screen
     */
    fun onShareButtonClicked() {
        menuButtonsState.value?.showShareOptionAsAction?.let { isShownAsAction ->
            val source = if (isShownAsAction) {
                AnalyticsTracker.VALUE_SHARE_BUTTON_SOURCE_PRODUCT_FORM
            } else {
                AnalyticsTracker.VALUE_SHARE_BUTTON_SOURCE_MORE_MENU
            }

            tracker.track(
                AnalyticsEvent.PRODUCT_DETAIL_SHARE_BUTTON_TAPPED,
                mapOf(
                    AnalyticsTracker.KEY_SOURCE to source
                )
            )

            viewState.productDraft?.let {
                if (selectedSite.get().isEligibleForAI) {
                    triggerEvent(
                        ProductNavigationTarget.ShareProductWithAI(
                            it.permalink,
                            it.name,
                            it.description.orNullIfEmpty()
                        )
                    )
                } else {
                    triggerEvent(ProductNavigationTarget.ShareProduct(it.permalink, it.name))
                }
            }
        }
    }

    fun onWriteWithAIClicked() {
        val chosenDescription =
            viewState.productDraft?.description.takeIf { it?.isNotEmpty() == true }
                ?: viewState.productDraft?.shortDescription.takeIf { it?.isNotEmpty() == true }

        triggerEvent(
            ShowAIProductDescriptionBottomSheet(
                viewState.productDraft?.name ?: "",
                chosenDescription
            )
        )

        tracker.track(
            stat = AnalyticsEvent.PRODUCT_DESCRIPTION_AI_BUTTON_TAPPED,
            properties = mapOf(AnalyticsTracker.KEY_SOURCE to AnalyticsTracker.VALUE_PRODUCT_FORM)
        )
    }

    fun onLearnMoreClicked() {
        triggerEvent(Event.LaunchUrlInChromeTab(AppUrls.AUTOMATTIC_AI_GUIDELINES))
    }

    fun onBlazeClicked() {
        viewState.productDraft?.let {
            triggerEvent(ShowBlazeCreationScreen(it.remoteId))
        }
    }

    /**
     * Called when the Trash menu item is clicked in Product detail screen
     */
    fun onTrashButtonClicked() {
        if (checkConnection() && !viewState.isConfirmingTrash) {
            triggerEvent(
                ShowDialog(
                    positiveBtnAction = { _, _ ->
                        tracker.track(AnalyticsEvent.PRODUCT_DETAIL_PRODUCT_DELETED)
                        viewState = viewState.copy(isConfirmingTrash = false)
                        viewState.productDraft?.let { product ->
                            triggerEvent(TrashProduct(product.remoteId))
                        }
                    },
                    negativeBtnAction = { _, _ ->
                        viewState = viewState.copy(isConfirmingTrash = false)
                    },
                    messageId = R.string.product_confirm_trash,
                    positiveButtonId = R.string.product_trash_yes,
                    negativeButtonId = R.string.cancel
                )
            )
        }
    }

    /**
     * Called when an existing image is selected in Product detail screen
     */
    fun onImageClicked() {
        tracker.track(AnalyticsEvent.PRODUCT_DETAIL_IMAGE_TAPPED)
        viewState.productDraft?.let {
            triggerEvent(ProductNavigationTarget.ViewProductImageGallery(it.remoteId, it.images))
        }
    }

    /**
     * Called when the add image icon is clicked in Product detail screen
     */
    fun onAddImageButtonClicked() {
        tracker.track(AnalyticsEvent.PRODUCT_DETAIL_ADD_IMAGE_TAPPED)
        viewState.productDraft?.let {
            triggerEvent(ProductNavigationTarget.ViewProductImageGallery(it.remoteId, it.images, true))
        }
    }

    fun onAddFirstVariationClicked() {
        val productAggregate = viewState.productAggregateDraft ?: return
        launch {
            val remoteProductId = saveAsDraftIfNewVariableProduct(productAggregate) ?: return@launch
            val target = if (productAggregate.product.variationEnabledAttributes.isNotEmpty()) {
                ProductNavigationTarget.ViewProductVariations(remoteProductId)
            } else {
                ProductNavigationTarget.AddProductAttribute(isVariationCreation = true)
            }
            onEditProductCardClicked(target, AnalyticsEvent.PRODUCT_DETAIL_VIEW_PRODUCT_VARIANTS_TAPPED)
        }
    }

    /**
     * Called when the any of the editable sections (such as pricing, shipping, inventory)
     * is selected in Product detail screen
     */
    fun onEditProductCardClicked(target: ProductNavigationTarget, stat: AnalyticsEvent? = null) {
        stat?.let { tracker.track(it) }
        triggerEvent(target)
    }

    /**
     * Called during the Add _first_ Variation flow. Uploads the pending attribute changes and generates the first
     * variation for the variable product.
     */
    fun onGenerateVariationClicked() {
        launch {
            createEmptyVariation()?.let {
                triggerEvent(ShowSnackbar(R.string.variation_created_title))
                triggerEvent(ProductExitEvent.ExitAttributesAdded)
            } ?: triggerEvent(ShowGenerateVariationsError.NetworkError)
        }
    }

    fun onAddAllVariationsClicked() {
        tracker.track(AnalyticsEvent.PRODUCT_VARIATION_GENERATION_REQUESTED)
        launch {
            attributeListViewState = attributeListViewState.copy(isFetchingVariations = true)

            val result = viewState.productDraft?.let {
                generateVariationCandidates.invoke(it)
            } ?: Result.success(emptyList())

            attributeListViewState = attributeListViewState.copy(isFetchingVariations = false)

            val variationCandidates = result.getOrElse {
                triggerEvent(ShowGenerateVariationsError.NetworkError)
                return@launch
            }

            when {
                variationCandidates.isEmpty() -> {
                    triggerEvent(ShowGenerateVariationsError.NoCandidates)
                }

                variationCandidates.size <= GenerateVariationCandidates.VARIATION_CREATION_LIMIT -> {
                    triggerEvent(VariationListViewModel.ShowGenerateVariationConfirmation(variationCandidates))
                }

                else -> {
                    tracker.track(
                        stat = AnalyticsEvent.PRODUCT_VARIATION_GENERATION_LIMIT_REACHED,
                        properties = mapOf(AnalyticsTracker.KEY_VARIATIONS_COUNT to variationCandidates.size)
                    )
                    triggerEvent(ShowGenerateVariationsError.LimitExceeded(variationCandidates.size))
                }
            }
        }
    }

    fun onGenerateVariationsConfirmed(variationCandidates: List<VariationCandidate>) {
        tracker.track(
            stat = AnalyticsEvent.PRODUCT_VARIATION_GENERATION_CONFIRMED,
            properties = mapOf(AnalyticsTracker.KEY_VARIATIONS_COUNT to variationCandidates.size)
        )
        launch {
            attributeListViewState = attributeListViewState.copy(
                progressDialogState = ProgressDialogState.Shown(
                    ProgressDialogState.Shown.VariationsCardinality.MULTIPLE
                )
            )
            saveAttributeChanges()
            viewState.productDraft?.remoteId?.let { remoteProductId ->
                when (variationRepository.bulkCreateVariations(remoteProductId, variationCandidates)) {
                    RequestResult.SUCCESS -> {
                        tracker.track(AnalyticsEvent.PRODUCT_VARIATION_GENERATION_SUCCESS)
                        productRepository.fetchAndGetProductAggregate(remoteProductId)
                            ?.also { updateProductState(productToUpdateFrom = it) }
                        triggerEvent(ProductExitEvent.ExitAttributesAdded)
                    }

                    else -> {
                        tracker.track(AnalyticsEvent.PRODUCT_VARIATION_GENERATION_FAILURE)
                        triggerEvent(ShowGenerateVariationsError.NetworkError)
                    }
                }
            }
            attributeListViewState = attributeListViewState.copy(progressDialogState = ProgressDialogState.Hidden)
        }
    }

    private suspend fun createEmptyVariation() =
        viewState.productDraft?.let { draft ->
            saveAttributeChanges()
            attributeListViewState = attributeListViewState.copy(
                progressDialogState = ProgressDialogState.Shown(ProgressDialogState.Shown.VariationsCardinality.SINGLE)
            )
            variationRepository.createEmptyVariation(draft)
                ?.let {
                    productRepository.fetchAndGetProductAggregate(draft.remoteId)
                        ?.also { updateProductState(productToUpdateFrom = it) }
                }
        }.also {
            attributeListViewState = attributeListViewState.copy(progressDialogState = ProgressDialogState.Hidden)
        }

    fun hasCategoryChanges() = storedProductAggregate.value
        ?.product?.hasCategoryChanges(viewState.productDraft) ?: false

    fun hasTagChanges() = storedProductAggregate.value?.product?.hasTagChanges(viewState.productDraft) ?: false

    fun hasSettingsChanges(): Boolean {
        return if (storedProductAggregate.value?.product?.hasSettingsChanges(viewState.productDraft) == true) {
            true
        } else {
            storedProductAggregate.value?.product?.password != viewState.draftPassword
        }
    }

    fun onProductDownloadClicked(file: ProductFile) {
        triggerEvent(
            ProductNavigationTarget.ViewProductDownloadDetails(
                true,
                file
            )
        )
    }

    fun updateDownloadableFileInDraft(updatedFile: ProductFile) {
        viewState.productDraft?.let {
            val updatedDownloads = it.downloads.map { file ->
                if (file.id == updatedFile.id) updatedFile else file
            }
            updateProductDraft(
                downloads = updatedDownloads
            )
        }
    }

    fun addDownloadableFileToDraft(file: ProductFile) {
        viewState.productDraft?.let {
            val updatedDownloads = it.downloads + file
            updateProductDraft(
                downloads = updatedDownloads,
                // Make sure to mark the file as downloadable
                isDownloadable = true
            )
        }
    }

    fun swapDownloadableFiles(from: Int, to: Int) {
        viewState.productDraft?.let {
            val mutableDownloadsList = it.downloads.toMutableList()
            Collections.swap(mutableDownloadsList, from, to)
            updateProductDraft(downloads = mutableDownloadsList)
        }
    }

    fun deleteDownloadableFile(file: ProductFile) {
        viewState.productDraft?.let {
            val updatedDownloads = it.downloads - file
            updateProductDraft(downloads = updatedDownloads)
            // If the downloads list is empty now, go directly to the product details screen
            if (updatedDownloads.isEmpty()) {
                triggerEvent(
                    ProductExitEvent.ExitProductDownloads
                )
            }
        }
    }

    fun onDownloadExpiryChanged(value: Int) {
        viewState.productDraft?.let {
            updateProductDraft(
                downloadExpiry = value
            )
        }
    }

    fun onDownloadLimitChanged(value: Long) {
        viewState.productDraft?.let {
            updateProductDraft(
                downloadLimit = value
            )
        }
    }

    fun onDownloadsSettingsClicked() {
        triggerEvent(ProductNavigationTarget.ViewProductDownloadsSettings)
    }

    fun onAddDownloadableFileClicked() {
        triggerEvent(ProductNavigationTarget.AddProductDownloadableFile)
    }

    fun onVariationAmountReceived(variationAmount: Int) {
        viewState.productDraft
            ?.takeIf { it.numVariations != variationAmount }
            ?.let { updateProductDraft(numVariation = variationAmount) }
    }

    fun handleSelectedDownloadableFile(uri: String) {
        if (uri.startsWith("http")) {
            // The file is already on the server, skip uploading
            showAddProductDownload(uri)
        } else {
            launch {
                mediaFilesRepository.uploadFile(uri)
                    .onStart {
                        viewState = viewState.copy(isUploadingDownloadableFile = true)
                        productDownloadsViewState = productDownloadsViewState.copy(isUploadingDownloadableFile = true)
                    }
                    .onCompletion {
                        viewState = viewState.copy(isUploadingDownloadableFile = false)
                        productDownloadsViewState = productDownloadsViewState.copy(isUploadingDownloadableFile = false)
                    }
                    .collect {
                        when (it) {
                            is UploadResult.UploadFailure -> triggerEvent(
                                ShowSnackbar(R.string.product_downloadable_files_upload_failed)
                            )

                            is UploadResult.UploadProgress -> {
                                // TODO
                            }

                            is UploadResult.UploadSuccess -> showAddProductDownload(it.media.url)
                        }
                    }
            }
        }
    }

    private fun showAddProductDownload(url: String) {
        val fileName = url.substringAfterLast(delimiter = "/", missingDelimiterValue = "")
        triggerEvent(
            ProductNavigationTarget.ViewProductDownloadDetails(
                isEditing = false,
                file = ProductFile(id = null, url = url, name = fileName)
            )
        )
    }

    fun hasExternalLinkChanges() = storedProductAggregate.value
        ?.product?.hasExternalLinkChanges(viewState.productDraft) ?: false

    /**
     * Called when the back= button is clicked in a product sub detail screen
     */
    @Suppress("ComplexMethod")
    fun onBackButtonClicked(event: ProductExitEvent) {
        var eventName: AnalyticsEvent? = null
        var hasChanges = false
        when (event) {
            ProductExitEvent.ExitSettings -> {
                hasChanges = hasSettingsChanges()
            }

            ProductExitEvent.ExitExternalLink -> {
                eventName = AnalyticsEvent.EXTERNAL_PRODUCT_LINK_SETTINGS_DONE_BUTTON_TAPPED
                hasChanges = hasExternalLinkChanges()
            }

            ProductExitEvent.ExitProductCategories -> {
                eventName = AnalyticsEvent.PRODUCT_CATEGORY_SETTINGS_DONE_BUTTON_TAPPED
                hasChanges = hasCategoryChanges()
            }

            ProductExitEvent.ExitProductTags -> {
                eventName = AnalyticsEvent.PRODUCT_TAG_SETTINGS_DONE_BUTTON_TAPPED
                hasChanges = hasTagChanges()
            }

            ProductExitEvent.ExitProductAttributeList -> {
                eventName = AnalyticsEvent.PRODUCT_VARIATION_EDIT_ATTRIBUTE_DONE_BUTTON_TAPPED
                hasChanges = hasAttributeChanges()
            }

            ProductExitEvent.ExitProductAddAttribute -> {
                eventName = AnalyticsEvent.PRODUCT_VARIATION_EDIT_ATTRIBUTE_OPTIONS_DONE_BUTTON_TAPPED
                hasChanges = hasAttributeChanges()
            }

            ProductExitEvent.ExitAttributesAdded -> {
                eventName = AnalyticsEvent.PRODUCT_VARIATION_ATTRIBUTE_ADDED_BACK_BUTTON_TAPPED
                hasChanges = hasAttributeChanges()
            }

            ProductExitEvent.ExitProductSubscriptionExpiration -> {
                eventName = AnalyticsEvent.PRODUCT_SUBSCRIPTION_EXPIRATION_DONE_BUTTON_TAPPED
                hasChanges = hasSubscriptionExpirationChanges()
            }

            ProductExitEvent.ExitLinkedProducts -> Unit // Do nothing
            ProductExitEvent.ExitProductAddAttributeTerms -> Unit // Do nothing
            ProductExitEvent.ExitProductAddons -> Unit // Do nothing
            ProductExitEvent.ExitProductDownloads -> Unit // Do nothing
            ProductExitEvent.ExitProductDownloadsSettings -> Unit // Do nothing
            ProductExitEvent.ExitProductRenameAttribute -> Unit // Do nothing
            ProductExitEvent.ExitProductSubscriptions -> Unit // Do nothing
            ProductExitEvent.ExitProductQuantityRules -> Unit // Do nothing
        }
        eventName?.let { tracker.track(it, mapOf(AnalyticsTracker.KEY_HAS_CHANGED_DATA to hasChanges)) }
        triggerEvent(event)
    }

    /**
     * Method called when the back button in product detail is clicked. We show a discard dialog if any
     * changes have been made to the [Product] model locally that still need to be saved to the backend.
     */
    fun onBackButtonClickedProductDetail(): Boolean {
        val isProductDetailUpdated = _hasChanges.value
        // Consider a non created product with ongoing uploads same as product with non saved changes
        val isUploadingImagesForNonCreatedProduct = isProductUnderCreation && isUploadingImages()

        if (isProductDetailUpdated ||
            isUploadingImagesForNonCreatedProduct
        ) {
            val positiveAction = DialogInterface.OnClickListener { _, _ ->
                // Make sure to cancel any remaining image uploads
                mediaFileUploadHandler.cancelUpload(localSiteId, getRemoteProductId())
                mediaFileUploadHandler.clearImageErrors(localSiteId, getRemoteProductId())
                triggerEvent(ProductNavigationTarget.ExitProduct)
            }

            // if the user is adding a product and this is product detail, include a "Save as draft" neutral
            // button in the discard dialog
            val (neutralAction, neutralBtnId) = if (isProductUnderCreation) {
                Pair(
                    DialogInterface.OnClickListener { _, _ ->
                        startPublishProduct(productStatus = DRAFT, exitWhenDone = true)
                    },
                    R.string.product_detail_save_as_draft
                )
            } else {
                Pair(null, null)
            }

            val negativeBtnAction = if (isProductUnderCreation) {
                // If the product is under creation, then we need to stop observing image uploads to let the handler
                // handles cache them, so that we can assign them to the product if the user decides to save it
                imageUploadsJob?.cancel()
                DialogInterface.OnClickListener { _, _ -> observeImageUploadEvents() }
            } else {
                null
            }

            val message = if (isUploadingImagesForNonCreatedProduct) {
                R.string.discard_images_message
            } else {
                R.string.discard_message
            }

            triggerEvent(
                ShowDialog(
                    messageId = message,
                    positiveButtonId = R.string.discard,
                    negativeButtonId = R.string.keep_editing,
                    positiveBtnAction = positiveAction,
                    neutralBtnAction = neutralAction,
                    neutralButtonId = neutralBtnId,
                    negativeBtnAction = negativeBtnAction
                )
            )
            return false
        } else if (isUploadingImages()) {
            triggerEvent(ShowSnackbar(message = R.string.product_detail_background_image_upload))
            triggerEvent(ProductNavigationTarget.ExitProduct)
            return false
        } else {
            return true
        }
    }

    fun onSaveButtonClicked() {
        when (isProductUnderCreation) {
            true -> startPublishProduct(productStatus = viewState.productDraft?.status ?: ProductStatus.PUBLISH)
            else -> startUpdateProduct(isPublish = false)
        }
    }

    fun onPublishButtonClicked() {
        when (isProductUnderCreation) {
            true -> startPublishProduct(productStatus = ProductStatus.PUBLISH)
            else -> startUpdateProduct(isPublish = true)
        }
    }

    /**
     * Called when the "Save as draft" button is clicked in Product detail screen
     */
    fun onSaveAsDraftButtonClicked() {
        startPublishProduct(productStatus = DRAFT)
    }

    /**
     * Attributes and variations can only be added to a product that exists at the Site. If [productAggregate] is a new
     * draft of a variable product, this saves it first. If that fails, the merchant sees why.
     *
     * @return the remote ID of the product, or null if it couldn't be saved
     */
    private suspend fun saveAsDraftIfNewVariableProduct(productAggregate: ProductAggregate): Long? {
        val isNewVariableDraft = isProductStoredAtSite.not() &&
            productAggregate.product.productType.isVariableProduct() &&
            productAggregate.product.status == DRAFT
        if (!isNewVariableDraft) return productAggregate.remoteId

        viewState = viewState.copy(isProgressDialogShown = true)
        val result = addProduct(productAggregate)
        viewState = viewState.copy(isProgressDialogShown = false)

        return when (result) {
            is AddProductResult.Success -> {
                tracker.track(AnalyticsEvent.ADD_PRODUCT_SUCCESS)
                result.remoteProductId
            }

            is AddProductResult.Failure -> {
                onAddProductFailed(result.error, productStatus = DRAFT)
                null
            }
        }
    }

    private fun startUpdateProduct(isPublish: Boolean) {
        val afterGeneratedWithAi =
            (navArgs.mode as? ProductDetailFragment.Mode.ShowProduct)?.afterGeneratedWithAi == true
        tracker.track(
            stat = AnalyticsEvent.PRODUCT_DETAIL_UPDATE_BUTTON_TAPPED,
            properties = mapOf(AnalyticsTracker.KEY_IS_AI_CONTENT to afterGeneratedWithAi)
        )
        viewState.productAggregateDraft?.let {
            val product = if (isPublish) it.copy(product = it.product.copy(status = ProductStatus.PUBLISH)) else it
            viewState = viewState.copy(isProgressDialogShown = true)
            launch { updateProduct(isPublish, product) }
        }
    }

    private fun startPublishProduct(productStatus: ProductStatus, exitWhenDone: Boolean = false) {
        viewState.productAggregateDraft?.let {
            val productAggregate = it.copy(product = it.product.copy(status = productStatus))
            trackPublishing(productAggregate.product)

            viewState = viewState.copy(isProgressDialogShown = true)

            launch {
                val result = addProduct(productAggregate)
                viewState = viewState.copy(isProgressDialogShown = false)
                when (result) {
                    is AddProductResult.Success -> {
                        val newProductId = result.remoteProductId
                        triggerEvent(
                            ShowSnackbar(pickAddProductRequestSnackbarText(productWasAdded = true, productStatus))
                        )
                        if (isPublishingFirstProduct()) {
                            triggerEvent(
                                ProductNavigationTarget.ViewFirstProductCelebration(
                                    productName = productAggregate.product.name,
                                    permalink = productAggregate.product.permalink
                                )
                            )
                        }
                        if (navArgs.source == STORE_ONBOARDING) {
                            tracker.track(
                                stat = AnalyticsEvent.STORE_ONBOARDING_TASK_COMPLETED,
                                properties = mapOf(
                                    AnalyticsTracker.ONBOARDING_TASK_KEY to AnalyticsTracker.VALUE_PRODUCTS
                                )
                            )
                        }
                        tracker.track(AnalyticsEvent.ADD_PRODUCT_SUCCESS)
                        if (productAggregate.remoteId != newProductId) {
                            // Assign the current uploads to the new product id
                            mediaFileUploadHandler.assignUploadsToCreatedProduct(newProductId)
                        }
                        if (exitWhenDone) {
                            triggerEvent(ProductNavigationTarget.ExitProduct)
                        } else if (productAggregate.remoteId != newProductId) {
                            // Restart observing image uploads using the new product id
                            observeImageUploadEvents()
                        }
                    }
                    is AddProductResult.Failure -> onAddProductFailed(result.error, productStatus)
                }
            }
        }
    }

    private fun onAddProductFailed(error: ProductError?, productStatus: ProductStatus) {
        val errorTitle = pickAddProductRequestSnackbarText(productWasAdded = false, productStatus)
        error?.userFacingMessage
            ?.let { triggerEvent(ShowSaveProductError(title = errorTitle, message = it)) }
            ?: triggerEvent(ShowSnackbar(errorTitle))
        tracker.track(
            stat = AnalyticsEvent.ADD_PRODUCT_FAILED,
            errorContext = this::class.java.simpleName,
            errorType = error?.type?.toString(),
            errorDescription = error?.message
        )
    }

    /**
     * We assume a merchant is publishing a product for the first time if:
     * 1. they arrive to this product details screen from the onboarding list on My Store, or
     * 2. they arrive from other sources while the store's product list is empty.
     */
    private suspend fun isPublishingFirstProduct(): Boolean =
        navArgs.source == STORE_ONBOARDING || productListRepository.getProductList().isEmpty()

    /**
     * during a product creation flow flagged by [isAddNewProductFlow],
     * we may have to POST the product before hand in order to operate
     * some remotes properties of the Product.
     * (e.g. Variable Product when editing the Attributes and Variations)
     *
     * To avoid user confusion around the product creation flow, when a product is posted before hand,
     * the `PUBLISH` menu button will execute a update instead of repost the same product to the site
     * so we also should handle the Snackbar text prompt to follow this rule
     */
    private fun pickProductUpdateSuccessText(isProductPublishedOrSaved: Boolean) =
        if (isProductPublishedOrSaved) {
            R.string.product_detail_publish_product_success
        } else {
            R.string.product_detail_save_product_success
        }

    private fun pickAddProductRequestSnackbarText(
        productWasAdded: Boolean,
        requestedProductStatus: ProductStatus
    ): Int {
        val isDraftStatus = requestedProductStatus == DRAFT
        val isPublishStatus = requestedProductStatus == ProductStatus.PUBLISH
        val failedAddingProduct = !productWasAdded
        return when {
            productWasAdded && isDraftStatus -> R.string.product_detail_publish_product_draft_success
            productWasAdded && isPublishStatus -> R.string.product_detail_publish_product_success
            failedAddingProduct && isDraftStatus -> R.string.product_detail_publish_product_draft_error
            failedAddingProduct && isPublishStatus -> R.string.product_detail_publish_product_error
            productWasAdded -> R.string.product_detail_save_product_success
            else -> R.string.product_detail_save_product_error
        }
    }

    private fun trackPublishing(it: Product) {
        val properties = mapOf("product_type" to it.productType.value.lowercase(Locale.ROOT))
        val statId = if (it.status == DRAFT) {
            AnalyticsEvent.ADD_PRODUCT_SAVE_AS_DRAFT_TAPPED
        } else {
            AnalyticsEvent.ADD_PRODUCT_PUBLISH_TAPPED
        }

        tracker.track(statId, properties)
    }

    private fun trackWithProductId(event: AnalyticsEvent) {
        storedProductAggregate.value?.let {
            tracker.track(
                event,
                mapOf(AnalyticsTracker.KEY_PRODUCT_ID to it.product.remoteId)
            )
        }
    }

    /**
     * Called when the user taps the Product settings menu item
     */
    fun onSettingsButtonClicked() {
        viewState.productDraft?.let {
            triggerEvent(ProductNavigationTarget.ViewProductSettings(it.remoteId))
        }
    }

    /**
     * Called when the user taps the status in product settings
     */
    fun onSettingsStatusButtonClicked() {
        viewState.productDraft?.let {
            triggerEvent(ProductNavigationTarget.ViewProductStatus(it.status))
        }
    }

    /**
     * Called when the user taps the product catalog visibility in product settings
     */
    fun onSettingsCatalogVisibilityButtonClicked() {
        viewState.productDraft?.let {
            triggerEvent(ProductNavigationTarget.ViewProductCatalogVisibility(it.catalogVisibility, it.isFeatured))
        }
    }

    /**
     * Called when the user taps the product visibility in product settings
     */
    fun onSettingsVisibilityButtonClicked() {
        val visibility = getProductVisibility()
        val password = viewState.draftPassword ?: storedProductAggregate.value?.product?.password
        triggerEvent(
            ProductNavigationTarget.ViewProductVisibility(
                selectedSite.connectionType == SiteConnectionType.ApplicationPasswords,
                visibility,
                password
            )
        )
    }

    /**
     * Called when the user taps the product slug in product settings
     */
    fun onSettingsSlugButtonClicked() {
        viewState.productDraft?.let {
            triggerEvent(ProductNavigationTarget.ViewProductSlug(it.slug))
        }
    }

    /**
     * Called when the user taps the product menu order in product settings
     */
    fun onSettingsMenuOrderButtonClicked() {
        viewState.productDraft?.let {
            triggerEvent(ProductNavigationTarget.ViewProductMenuOrder(it.menuOrder))
        }
    }

    fun onViewProductOnStoreLinkClicked() {
        tracker.track(AnalyticsEvent.PRODUCT_DETAIL_VIEW_EXTERNAL_TAPPED)
        viewState.productDraft?.let { product ->
            triggerEvent(Event.LaunchUrlInAuthenticatedWebView(product.permalink, UiStringText(product.name)))
        }
    }

    fun onProductTitleChanged(title: String) {
        if (title != viewState.productDraft?.name?.fastStripHtml()) {
            updateProductDraft(title = title)
        }
    }

    fun onProductTypeChanged(
        productType: ProductType,
        isVirtual: Boolean
    ) {
        updateProductDraft(type = productType.value, isVirtual = isVirtual)

        viewState.productAggregateDraft?.let { productAggregateDraft ->
            viewState = viewState.copy(
                subscriptionDraft = when {
                    // If converting to subscription product, set the default subscription details
                    productType == ProductType.SUBSCRIPTION && productAggregateDraft.subscription == null ->
                        ProductHelper.getDefaultSubscriptionDetails().copy(
                            price = productAggregateDraft.product.regularPrice
                        )

                    // If converting to non-subscription products, reset subscription data that might have existed
                    // (e.g: if the original product is of subscription type).
                    // This avoids any Product Details card conflicts that can happen after conversion.
                    productType !in setOf(ProductType.SUBSCRIPTION, ProductType.VARIABLE_SUBSCRIPTION) -> null

                    else -> viewState.subscriptionDraft
                }
            )
        }
    }

    /**
     * Update all product fields that are edited by the user
     */
    @Suppress("LongMethod", "ComplexMethod")
    fun updateProductDraft(
        description: String? = null,
        shortDescription: String? = null,
        title: String? = null,
        sku: String? = null,
        globalUniqueId: String? = null,
        slug: String? = null,
        manageStock: Boolean? = null,
        stockStatus: ProductStockStatus? = null,
        soldIndividually: Boolean? = null,
        stockQuantity: Double? = null,
        backorderStatus: ProductBackorderStatus? = null,
        regularPrice: BigDecimal? = viewState.productDraft?.regularPrice,
        salePrice: BigDecimal? = viewState.productDraft?.salePrice,
        isVirtual: Boolean? = null,
        isSaleScheduled: Boolean? = null,
        saleStartDate: Date? = null,
        saleEndDate: Date? = viewState.productDraft?.saleEndDateGmt,
        taxStatus: ProductTaxStatus? = null,
        taxClass: String? = null,
        length: Float? = null,
        width: Float? = null,
        height: Float? = null,
        weight: Float? = null,
        shippingClass: String? = null,
        images: List<Product.Image>? = null,
        shippingClassId: Long? = null,
        productStatus: ProductStatus? = null,
        catalogVisibility: ProductCatalogVisibility? = null,
        isFeatured: Boolean? = null,
        reviewsAllowed: Boolean? = null,
        purchaseNote: String? = null,
        externalUrl: String? = null,
        buttonText: String? = null,
        menuOrder: Int? = null,
        categories: List<ProductCategory>? = null,
        tags: List<ProductTag>? = null,
        type: String? = null,
        groupedProductIds: List<Long>? = null,
        upsellProductIds: List<Long>? = null,
        crossSellProductIds: List<Long>? = null,
        downloads: List<ProductFile>? = null,
        downloadLimit: Long? = null,
        downloadExpiry: Int? = null,
        isDownloadable: Boolean? = null,
        attributes: List<ProductAttribute>? = null,
        numVariation: Int? = null,
        minAllowedQuantity: Int? = null,
        maxAllowedQuantity: Int? = null,
        groupOfQuantity: Int? = null
    ) {
        viewState.productDraft?.let { product ->
            val updatedProduct = product.copy(
                description = description ?: product.description,
                shortDescription = shortDescription ?: product.shortDescription,
                name = title ?: product.name,
                sku = sku ?: product.sku,
                globalUniqueId = globalUniqueId ?: product.globalUniqueId,
                slug = slug ?: product.slug,
                isStockManaged = manageStock ?: product.isStockManaged,
                stockStatus = stockStatus ?: product.stockStatus,
                isSoldIndividually = soldIndividually ?: product.isSoldIndividually,
                backorderStatus = backorderStatus ?: product.backorderStatus,
                stockQuantity = stockQuantity ?: product.stockQuantity,
                images = images ?: product.images,
                regularPrice = regularPrice,
                salePrice = salePrice,
                isVirtual = isVirtual ?: product.isVirtual,
                taxStatus = taxStatus ?: product.taxStatus,
                taxClass = taxClass ?: product.taxClass,
                length = length ?: product.length,
                width = width ?: product.width,
                height = height ?: product.height,
                weight = weight ?: product.weight,
                shippingClass = shippingClass ?: product.shippingClass,
                shippingClassId = shippingClassId ?: product.shippingClassId,
                isSaleScheduled = isSaleScheduled ?: product.isSaleScheduled,
                status = productStatus ?: product.status,
                catalogVisibility = catalogVisibility ?: product.catalogVisibility,
                isFeatured = isFeatured ?: product.isFeatured,
                reviewsAllowed = reviewsAllowed ?: product.reviewsAllowed,
                purchaseNote = purchaseNote ?: product.purchaseNote,
                externalUrl = externalUrl ?: product.externalUrl,
                buttonText = buttonText ?: product.buttonText,
                menuOrder = menuOrder ?: product.menuOrder,
                categories = categories ?: product.categories,
                tags = tags ?: product.tags,
                type = type ?: product.type,
                groupedProductIds = groupedProductIds ?: product.groupedProductIds,
                upsellProductIds = upsellProductIds ?: product.upsellProductIds,
                crossSellProductIds = crossSellProductIds ?: product.crossSellProductIds,
                saleEndDateGmt = if (productHasSale(isSaleScheduled, product)) {
                    saleEndDate
                } else {
                    storedProductAggregate.value?.product?.saleEndDateGmt
                },
                saleStartDateGmt = if (productHasSale(isSaleScheduled, product)) {
                    saleStartDate ?: product.saleStartDateGmt
                } else {
                    storedProductAggregate.value?.product?.saleStartDateGmt
                },
                downloads = downloads ?: product.downloads,
                downloadLimit = downloadLimit ?: product.downloadLimit,
                downloadExpiry = downloadExpiry ?: product.downloadExpiry,
                isDownloadable = isDownloadable ?: product.isDownloadable,
                attributes = attributes ?: product.attributes,
                numVariations = numVariation ?: product.numVariations,
                minAllowedQuantity = minAllowedQuantity ?: product.minAllowedQuantity,
                maxAllowedQuantity = maxAllowedQuantity ?: product.maxAllowedQuantity,
                groupOfQuantity = groupOfQuantity ?: product.groupOfQuantity,
            )
            viewState = viewState.copy(productDraft = updatedProduct)
        }
    }

    fun updateProductSubscription(
        price: BigDecimal? = viewState.productAggregateDraft?.subscription?.price,
        period: SubscriptionPeriod? = null,
        periodInterval: Int? = null,
        signUpFee: BigDecimal? = viewState.productAggregateDraft?.subscription?.signUpFee,
        length: Int? = null,
        trialLength: Int? = null,
        trialPeriod: SubscriptionPeriod? = null,
        oneTimeShipping: Boolean? = null
    ) {
        viewState.productAggregateDraft?.subscription?.let { subscription ->
            // The length ranges depend on the subscription period (days,weeks,months,years) and interval. If these
            // change we need to reset the length to "Never expire". This replicates web behavior
            val updatedLength = subscription.resetSubscriptionLengthIfThePeriodOrIntervalChanged(
                period,
                periodInterval,
                length
            )
            val updatedSubscription = subscription.copy(
                price = price,
                period = period ?: subscription.period,
                periodInterval = periodInterval ?: subscription.periodInterval,
                signUpFee = signUpFee,
                length = updatedLength,
                trialLength = trialLength ?: subscription.trialLength,
                trialPeriod = trialPeriod ?: subscription.trialPeriod,
                oneTimeShipping = oneTimeShipping ?: subscription.oneTimeShipping
            )
            viewState = viewState.copy(subscriptionDraft = updatedSubscription)
        }
    }

    private fun productHasSale(
        isSaleScheduled: Boolean?,
        product: Product
    ): Boolean {
        return isSaleScheduled == true || (isSaleScheduled == null && product.isSaleScheduled)
    }

    override fun onCleared() {
        super.onCleared()
        productRepository.onCleanup()
        productCategoriesRepository.onCleanup()
        if (isProductUnderCreation) {
            // cancel uploads for the default ID, since we can't assign the uploads to it
            mediaFileUploadHandler.cancelUpload(localSiteId, DEFAULT_ADD_NEW_PRODUCT_ID)
        }
    }

    private fun updateCards(productAggregate: ProductAggregate) {
        launch(dispatchers.io) {
            mutex.withLock {
                val cards = getCardBuilder().buildPropertyCards(
                    productAggregate = productAggregate,
                    originalSku = storedProductAggregate.value?.product?.sku ?: ""
                )
                withContext(dispatchers.main) {
                    _productDetailCards.value = cards
                }
            }
        }
        fetchBottomSheetList()
    }

    private fun fetchBottomSheetList() {
        viewState.productAggregateDraft?.let {
            launch(dispatchers.computation) {
                val detailList = productDetailBottomSheetBuilder.buildBottomSheetList(it)
                withContext(dispatchers.main) {
                    _productDetailBottomSheetList.value = detailList
                    viewState = viewState.copy(showBottomSheetButton = detailList.isNotEmpty())
                }
            }
        }
    }

    fun onProductDetailBottomSheetItemSelected(uiItem: ProductDetailBottomSheetUiItem) {
        onEditProductCardClicked(uiItem.clickEvent, uiItem.stat)
    }

    fun checkConnection(): Boolean {
        return if (networkStatus.isConnected()) {
            true
        } else {
            triggerEvent(ShowSnackbar(R.string.offline_error))
            false
        }
    }

    fun refreshProduct() {
        launch {
            val remoteProductId = when (val mode = navArgs.mode) {
                is ProductDetailFragment.Mode.ShowProduct -> viewState.productDraft?.remoteId ?: mode.remoteProductId
                ProductDetailFragment.Mode.AddNewProduct ->
                    viewState.productDraft?.remoteId?.takeIf { it != DEFAULT_ADD_NEW_PRODUCT_ID }
                ProductDetailFragment.Mode.Empty,
                ProductDetailFragment.Mode.Loading -> null
            }
            remoteProductId?.let { fetchProduct(it) }
        }
    }

    private fun loadRemoteProduct(remoteProductId: Long, savedProduct: Product? = null) {
        // Pre-load current site's tax class list for use in the product pricing screen
        launch(dispatchers.main) {
            productRepository.loadTaxClassesForSite()
        }

        launch {
            // fetch product
            val productAggregateInDb = productRepository.getProductAggregate(remoteProductId)
            // The draft is replaced after a save, so keep the images that finished uploading while it was running
            val newImages = savedProduct?.let { viewState.productDraft?.images.orEmpty() - it.images }.orEmpty()
            if (savedProduct != null) {
                viewState = viewState.copy(productDraft = null)
            }
            if (productAggregateInDb != null) {
                val shouldFetch = remoteProductId != getRemoteProductId()
                updateProductState(productAggregateInDb)
                if (newImages.isNotEmpty()) {
                    addProductImageListToDraft(ArrayList(newImages))
                }

                val cachedVariationCount = productRepository.getCachedVariationCount(remoteProductId)
                if (shouldFetch || cachedVariationCount != productAggregateInDb.product.numVariations) {
                    fetchProduct(remoteProductId)
                    fetchProductPassword(remoteProductId)
                }
            } else {
                viewState = viewState.copy(auxiliaryState = ProductDetailViewState.AuxiliaryState.Loading)
                fetchProduct(remoteProductId)
            }
            trackProductDetailLoaded()
        }
    }

    /**
     * Called when an existing product has been loaded or a new product is being added
     */
    private fun trackProductDetailLoaded() {
        if (hasTrackedProductDetailLoaded.not()) {
            storedProductAggregate.value?.product?.let { product ->
                launch {
                    val properties = mapOf(
                        AnalyticsTracker.KEY_HAS_LINKED_PRODUCTS to product.hasLinkedProducts(),
                        AnalyticsTracker.KEY_HAS_MIN_MAX_QUANTITY_RULES to product.hasQuantityRules(),
                        AnalyticsTracker.KEY_HORIZONTAL_SIZE_CLASS to
                            IsScreenInTwoPaneLayout(isWindowClassLargeThanCompact()).deviceTypeToAnalyticsString,
                    )
                    tracker.track(AnalyticsEvent.PRODUCT_DETAIL_LOADED, properties)
                }
            } ?: run {
                tracker.track(
                    AnalyticsEvent.PRODUCT_DETAIL_LOADED,
                    mapOf(
                        AnalyticsTracker.KEY_HORIZONTAL_SIZE_CLASS to
                            IsScreenInTwoPaneLayout(isWindowClassLargeThanCompact()).deviceTypeToAnalyticsString
                    )
                )
            }
            hasTrackedProductDetailLoaded = true
        }
    }

    /**
     * Called from the product visibility settings fragment when the user updates
     * the product's visibility and/or password
     */
    fun updateProductVisibility(visibility: ProductVisibility, password: String?) {
        viewState = viewState.copy(
            productDraft = viewState.productDraft?.copy(password = password)
        )

        when (visibility) {
            PUBLIC -> {
                updateProductDraft(productStatus = ProductStatus.PUBLISH)
            }

            ProductVisibility.PRIVATE -> {
                updateProductDraft(productStatus = ProductStatus.PRIVATE)
            }

            ProductVisibility.PASSWORD_PROTECTED -> {
                updateProductDraft(productStatus = ProductStatus.PUBLISH)
            }
        }
    }

    /**
     * Returns the draft visibility if a draft exists otherwise it returns the stored visibility.
     * The visibility is determined by the status and the password. If the password isn't empty, then
     * visibility is `PASSWORD_PROTECTED`. If there's no password and the product status is `PRIVATE`
     * then the visibility is `PRIVATE`, otherwise it's `PUBLIC`.
     */
    fun getProductVisibility(): ProductVisibility {
        val status = viewState.productDraft?.status ?: storedProductAggregate.value?.product?.status
        val password = viewState.draftPassword ?: storedProductAggregate.value?.product?.password
        return when {
            password?.isNotEmpty() == true -> {
                ProductVisibility.PASSWORD_PROTECTED
            }

            status == ProductStatus.PRIVATE -> {
                ProductVisibility.PRIVATE
            }

            else -> {
                PUBLIC
            }
        }
    }

    /**
     * Sends a request to fetch the product's password
     */
    private suspend fun fetchProductPassword(remoteProductId: Long) {
        val productPasswordApi = determineProductPasswordApi()
        val password = when (productPasswordApi) {
            ProductPasswordApi.WPCOM -> productRepository.fetchProductPassword(remoteProductId)
            ProductPasswordApi.CORE -> storedProductAggregate.value?.product?.password
            ProductPasswordApi.UNSUPPORTED -> return
        }

        storedProductAggregate.update { it?.copy(product = it.product.copy(password = password)) }
        viewState = viewState.copy(
            productDraft = viewState.productDraft?.copy(password = viewState.draftPassword ?: password)
        )
    }

    private suspend fun fetchProduct(remoteProductId: Long) {
        if (checkConnection()) {
            val fetchedProduct = productRepository.fetchAndGetProductAggregate(remoteProductId)
            if (fetchedProduct != null) {
                updateProductState(fetchedProduct)
            } else {
                viewState = if (productRepository.lastFetchProductErrorType == ProductErrorType.INVALID_PRODUCT_ID) {
                    viewState.copy(
                        auxiliaryState = ProductDetailViewState.AuxiliaryState.Error(
                            R.string.product_detail_fetch_product_invalid_id_error
                        )
                    )
                } else {
                    viewState.copy(
                        auxiliaryState = ProductDetailViewState.AuxiliaryState.Error(
                            R.string.product_detail_fetch_product_error
                        )
                    )
                }
            }
        } else {
            viewState = viewState.copy(auxiliaryState = ProductDetailViewState.AuxiliaryState.None)
        }
    }

    fun isUploadingImages() = !viewState.uploadingImageUris.isNullOrEmpty()

    /**
     * Loads the attributes assigned to the draft product, used by the attribute list fragment
     */
    fun loadProductDraftAttributes(isVariationCreation: Boolean) {
        _attributeList.value = if (!isVariationCreation) {
            productDraftAttributes
        } else {
            productDraftVariationAttributes
        }
    }

    /**
     * Returns the list of term names for a specific attribute assigned to the product
     */
    fun getProductDraftAttributeTerms(attributeId: Long, attributeName: String): List<String> {
        return getDraftAttribute(attributeId, attributeName)?.terms ?: emptyList()
    }

    val isDraftVariableProduct: Boolean
        get() = viewState.productDraft?.productType?.isVariableProduct() == true

    fun getAttributeSettingsState(
        attributeId: Long,
        attributeName: String,
        isVariationCreation: Boolean
    ): AttributeSettingsState {
        val attribute = getDraftAttribute(attributeId, attributeName)
        return AttributeSettingsState(
            // a global attribute is only added to the draft with its first option
            isEnabled = attribute != null,
            isVisible = attribute?.isVisible ?: ProductAttribute.DEFAULT_VISIBLE,
            isUsedForVariationsShown = isDraftVariableProduct && !isVariationCreation,
            isUsedForVariations = attribute?.isVariation ?: isNewAttributeUsedForVariations(isVariationCreation)
        )
    }

    fun onAttributeVisibleToggled(attributeId: Long, attributeName: String, isVisible: Boolean) {
        updateDraftAttribute(attributeId, attributeName) { it.copy(isVisible = isVisible) }
    }

    fun onAttributeUsedForVariationsToggled(attributeId: Long, attributeName: String, isVariation: Boolean) {
        val hasVariations = (viewState.productDraft?.numVariations ?: 0) > 0
        if (!isVariation && hasVariations && isSavedAsUsedForVariations(attributeId, attributeName)) {
            triggerEvent(ShowStopUsingForVariationsConfirmation)
        } else {
            updateDraftAttribute(attributeId, attributeName) { it.copy(isVariation = isVariation) }
        }
    }

    /**
     * True when the product on the site has this attribute and uses it for variations
     */
    private fun isSavedAsUsedForVariations(attributeId: Long, attributeName: String) =
        storedProductAggregate.value?.product?.attributes
            ?.any { it.id == attributeId && it.name == attributeName && it.isVariation } == true

    fun onStopUsingForVariationsConfirmed(attributeId: Long, attributeName: String) {
        updateDraftAttribute(attributeId, attributeName) { it.copy(isVariation = false) }
    }

    private fun updateDraftAttribute(
        attributeId: Long,
        attributeName: String,
        transform: (ProductAttribute) -> ProductAttribute
    ) {
        val attribute = getDraftAttribute(attributeId, attributeName) ?: return
        updateProductDraft(
            attributes = productDraftAttributes.map { if (it == attribute) transform(it) else it }
        )
    }

    private fun isNewAttributeUsedForVariations(isVariationCreation: Boolean) =
        isVariationCreation || isDraftVariableProduct

    /**
     * Swaps two terms for a draft attribute
     */
    fun swapProductDraftAttributeTerms(attributeId: Long, attributeName: String, fromTerm: String, toTerm: String) {
        getDraftAttribute(attributeId, attributeName)?.let { attribute ->
            val mutableTerms = attribute.terms.toMutableList()
            val fromIndex = mutableTerms.indexOf(fromTerm)
            val toIndex = mutableTerms.indexOf(toTerm)
            if (fromIndex >= 0 && toIndex >= 0) {
                Collections.swap(mutableTerms, fromIndex, toIndex)
                updateTermsForAttribute(attributeId, attributeName, mutableTerms)
            }
        }
        trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_OPTIONS_ROW_TAPPED)
    }

    /**
     * Updates (replaces) the terms for a single attribute in the product draft
     */
    private fun updateTermsForAttribute(attributeId: Long, attributeName: String, updatedTerms: List<String>) {
        productDraftAttributes.map { attribute ->
            if (attribute.id == attributeId && attribute.name == attributeName) {
                attribute.copy(terms = updatedTerms)
            } else {
                attribute
            }
        }.also { attributesList ->
            updateProductDraft(attributes = attributesList)
        }
    }

    /**
     * Returns the draft attribute matching the passed id and name
     */
    private fun getDraftAttribute(attributeId: Long, attributeName: String): ProductAttribute? {
        return productDraftAttributes.firstOrNull {
            it.id == attributeId && it.name == attributeName
        }
    }

    private fun nextDraftAttributePosition(): Long =
        productDraftAttributes.maxOfOrNull { it.position + 1 } ?: 0L

    fun removeAttributeFromDraft(attributeId: Long, attributeName: String) {
        val draftAttributes = productDraftAttributes

        // create an updated list without this attribute and save it to the draft
        ArrayList<ProductAttribute>().also { updatedAttributes ->
            updatedAttributes.addAll(
                draftAttributes.filterNot { attribute ->
                    attribute.id == attributeId && attribute.name == attributeName
                }
            )

            updateProductDraft(attributes = updatedAttributes)
            trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_REMOVE_BUTTON_TAPPED)
        }
    }

    /**
     * Renames a single attribute in the product draft
     */
    fun renameAttributeInDraft(attributeId: Long, oldAttributeName: String, newAttributeName: String): Boolean {
        // first make sure an attribute with the new name doesn't already exist in the draft
        productDraftAttributes.forEach {
            if (it.name.equals(newAttributeName)) {
                triggerEvent(ShowSnackbar(R.string.product_attribute_name_already_exists))
                return false
            }
        }

        val oldAttribute = getDraftAttribute(attributeId, oldAttributeName)
        if (oldAttribute == null) {
            triggerEvent(ShowSnackbar(R.string.product_attribute_error_renaming))
            return false
        }

        productDraftAttributes.map { attribute ->
            if (attribute == oldAttribute) attribute.copy(name = newAttributeName) else attribute
        }.also { updatedAttributes ->
            updateProductDraft(attributes = updatedAttributes)
        }

        return true
    }

    /**
     * Adds a new term to a the product draft attributes
     */
    fun addAttributeTermToDraft(
        attributeId: Long,
        attributeName: String,
        termName: String,
        isVariationCreation: Boolean
    ) {
        val thisAttribute = getDraftAttribute(attributeId, attributeName)
        if (thisAttribute == null) {
            updateProductDraft(
                attributes = productDraftAttributes + ProductAttribute(
                    id = attributeId,
                    name = attributeName,
                    terms = listOf(termName),
                    isVisible = ProductAttribute.DEFAULT_VISIBLE,
                    isVariation = isNewAttributeUsedForVariations(isVariationCreation),
                    position = nextDraftAttributePosition()
                )
            )
            return
        }

        // make sure this term doesn't already exist in this attribute
        if (thisAttribute.terms.any { it.equals(termName, ignoreCase = true) }) {
            triggerEvent(ShowSnackbar(R.string.product_term_name_already_exists))
            return
        }

        updateTermsForAttribute(attributeId, attributeName, thisAttribute.terms + termName)
    }

    /**
     * Removes a term from the product draft attributes
     */
    fun removeAttributeTermFromDraft(attributeId: Long, attributeName: String, termName: String) {
        // find this attribute in the draft attributes
        val thisAttribute = getDraftAttribute(attributeId, attributeName)
        if (thisAttribute == null) {
            // TODO
            return
        }

        val updatedTerms = thisAttribute.terms.filterNot { it.equals(termName, ignoreCase = true) }

        // remove the attribute if it has no terms left
        if (updatedTerms.isEmpty()) {
            updateProductDraft(attributes = productDraftAttributes - thisAttribute)
        } else {
            updateTermsForAttribute(attributeId, attributeName, updatedTerms)
        }
        trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_OPTIONS_ROW_TAPPED)
    }

    /**
     * Saves any attribute changes to the backend
     */
    fun saveAttributeChanges() {
        // a product that isn't on the site yet sends its attributes when it's created
        if (!isProductStoredAtSite) return

        if (hasAttributeChanges() && checkConnection()) {
            launch {
                viewState.productDraft?.attributes?.let { attributes ->
                    trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_UPDATED)
                    val result = productRepository.updateProductAttributes(getRemoteProductId(), attributes)
                    if (!result) {
                        triggerEvent(ShowSnackbar(R.string.product_attributes_error_saving))
                        trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_UPDATE_FAILED)
                    } else {
                        trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_UPDATE_SUCCESS)
                        // the site now has these attributes, so later changes are compared against them
                        storedProductAggregate.update { it?.copy(product = it.product.copy(attributes = attributes)) }
                    }
                }
            }
        }
    }

    /**
     * User clicked an attribute in the attribute list fragment or the add attribute fragment
     */
    fun onAttributeListItemClick(attributeId: Long, attributeName: String, isVariationCreation: Boolean) {
        if (isVariationCreation) {
            enableAttributeForVariations(attributeId, attributeName)
        }
        triggerEvent(
            ProductNavigationTarget.AddProductAttributeTerms(
                attributeId,
                attributeName,
                isNewAttribute = false,
                isVariationCreation
            )
        )
    }

    /**
     * User tapped "Add attribute" on the attribute list fragment
     */
    fun onAddAttributeButtonClick() {
        trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_ADD_BUTTON_TAPPED)
        triggerEvent(ProductNavigationTarget.AddProductAttribute())
    }

    /**
     * User tapped "Rename" on the attribute terms fragment
     */
    fun onRenameAttributeButtonClick(attributeName: String) {
        trackWithProductId(AnalyticsEvent.PRODUCT_ATTRIBUTE_RENAME_BUTTON_TAPPED)
        triggerEvent(ProductNavigationTarget.RenameProductAttribute(attributeName))
    }

    fun hasAttributeChanges() = storedProductAggregate.value
        ?.product?.hasAttributeChanges(viewState.productDraft) ?: false

    /**
     * Used by the add attribute screen to fetch the list of store-wide product attributes
     */
    fun fetchGlobalAttributes() {
        launch {
            // load cached global attributes before fetching them, and only show skeleton if the
            // list is still empty
            _globalAttributeList.value = loadGlobalAttributes()
            if (_globalAttributeList.value?.isEmpty() == true) {
                globalAttributesViewState = globalAttributesViewState.copy(isSkeletonShown = true)
            }

            // now fetch from the backend
            _globalAttributeList.value = productRepository.fetchGlobalAttributes()
            globalAttributesViewState = globalAttributesViewState.copy(isSkeletonShown = false)
        }
    }

    suspend fun loadGlobalAttributes(): List<ProductGlobalAttribute> =
        productRepository.getGlobalAttributes()

    /**
     * Returns true if an attribute with this id & name is assigned to the product draft
     */
    private fun containsAttributeName(attributeName: String): Boolean {
        viewState.productDraft?.attributes?.forEach {
            if (it.name.equals(attributeName, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    /**
     * Called from the attribute list when the user enters a new attribute
     */
    fun addLocalAttribute(attributeName: String, isVariationCreation: Boolean): Boolean {
        if (containsAttributeName(attributeName)) {
            triggerEvent(ShowSnackbar(R.string.product_attribute_name_already_exists))
            return false
        }

        // get the list of current attributes
        val attributes = ArrayList<ProductAttribute>()
        viewState.productDraft?.attributes?.let {
            attributes.addAll(it)
        }

        // add the new one to the list
        attributes.add(
            ProductAttribute(
                id = 0L,
                name = attributeName,
                terms = emptyList(),
                isVisible = ProductAttribute.DEFAULT_VISIBLE,
                isVariation = isNewAttributeUsedForVariations(isVariationCreation),
                position = nextDraftAttributePosition()
            )
        )

        // update the draft with the new list
        updateProductDraft(attributes = attributes)

        // take the user to the add attribute terms screen
        triggerEvent(
            ProductNavigationTarget.AddProductAttributeTerms(
                0L,
                attributeName,
                isNewAttribute = true,
                isVariationCreation
            )
        )
        return true
    }

    /**
     * Converts a given attribute to a Variation enabled one
     */
    private fun enableAttributeForVariations(attributeId: Long, attributeName: String) {
        val attribute = getDraftAttribute(attributeId, attributeName)
        if (attribute == null || attribute.isVariation) return

        updateProductDraft(
            attributes = productDraftAttributes.map {
                if (it == attribute) it.copy(isVariation = true) else it
            }
        )
    }

    /**
     * Updates the product to the backend only if network is connected.
     * Otherwise, an offline snackbar is displayed.
     */
    private suspend fun updateProduct(isPublish: Boolean, productAggregate: ProductAggregate) {
        if (!checkConnection()) {
            viewState = viewState.copy(isProgressDialogShown = false)
            return
        }
        val result = productRepository.updateProduct(
            productAggregate.copy(product = productAggregate.product.copy(password = viewState.draftPassword))
        )
        if (result.first) {
            val successMsg = pickProductUpdateSuccessText(isPublish)
            val isPasswordChanged = storedProductAggregate.value?.product?.password != viewState.draftPassword
            if (isPasswordChanged && determineProductPasswordApi() == ProductPasswordApi.WPCOM) {
                // Update the product password using WordPress.com API
                val password = viewState.productDraft?.password
                if (productRepository.updateProductPassword(productAggregate.remoteId, password)) {
                    storedProductAggregate.update { it?.copy(product = it.product.copy(password = password)) }
                    triggerEvent(ShowSnackbar(successMsg))
                } else {
                    triggerEvent(ShowSnackbar(R.string.product_detail_update_product_password_error))
                }
            } else {
                triggerEvent(ShowSnackbar(successMsg))
            }

            checkLinkedProductPromo()

            triggerEvent(ProductUpdated)
            loadRemoteProduct(productAggregate.remoteId, savedProduct = productAggregate.product)
        } else {
            val errorTitle = R.string.product_detail_update_product_error
            result.second?.userFacingMessage
                ?.let { triggerEvent(ShowSaveProductError(title = errorTitle, message = it)) }
                ?: triggerEvent(ShowSnackbar(errorTitle))
        }

        viewState = viewState.copy(isProgressDialogShown = false)
    }

    /**
     * Add a new product to the backend only if network is connected.
     * Otherwise, an offline snackbar is displayed.
     */
    private suspend fun addProduct(productAggregate: ProductAggregate): AddProductResult {
        if (!checkConnection()) return AddProductResult.Failure()

        val result = productRepository.addProduct(productAggregate)
        if (result is AddProductResult.Success) {
            checkLinkedProductPromo()
            loadRemoteProduct(result.remoteProductId, savedProduct = productAggregate.product)
        }

        return result
    }

    /**
     * Show the upsell/cross-sell promo if it hasn't already been shown and the product
     * doesn't already have linked products and the store has at least
     * [MIN_PUBLISHED_PRODUCTS_FOR_LINKED_PRODUCTS_PROMO] published products
     */
    private fun checkLinkedProductPromo() {
        if (appPrefsWrapper.isPromoBannerShown(PromoBannerType.LINKED_PRODUCTS) ||
            viewState.productDraft?.hasLinkedProducts() != false
        ) {
            return
        }

        launch {
            if (hasEnoughProductsForLinkedProductsPromo()) {
                appPrefsWrapper.setPromoBannerShown(PromoBannerType.LINKED_PRODUCTS, true)
                tracker.track(
                    AnalyticsEvent.FEATURE_CARD_SHOWN,
                    mapOf(
                        AnalyticsTracker.KEY_BANNER_SOURCE to AnalyticsTracker.SOURCE_PRODUCT_DETAIL,
                        AnalyticsTracker.KEY_BANNER_CAMPAIGN_NAME to AnalyticsTracker.KEY_BANNER_LINKED_PRODUCTS_PROMO
                    )
                )
                triggerEvent(ShowLinkedProductPromoBanner)
            }
        }
    }

    private suspend fun hasEnoughProductsForLinkedProductsPromo(): Boolean {
        val publishedProductsCount = productRepository.fetchPublishedProductsCount() ?: return false
        return publishedProductsCount >= MIN_PUBLISHED_PRODUCTS_FOR_LINKED_PRODUCTS_PROMO
    }

    fun onLinkedProductPromoClicked() {
        tracker.track(
            AnalyticsEvent.FEATURE_CARD_CTA_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_BANNER_SOURCE to AnalyticsTracker.SOURCE_PRODUCT_DETAIL,
                AnalyticsTracker.KEY_BANNER_CAMPAIGN_NAME to AnalyticsTracker.KEY_BANNER_LINKED_PRODUCTS_PROMO
            )
        )
        triggerEvent(ProductNavigationTarget.ViewLinkedProducts(getRemoteProductId()))
    }

    fun onLinkedProductPromoDismissed() {
        tracker.track(
            AnalyticsEvent.FEATURE_CARD_DISMISSED,
            mapOf(
                AnalyticsTracker.KEY_BANNER_SOURCE to AnalyticsTracker.SOURCE_PRODUCT_DETAIL,
                AnalyticsTracker.KEY_BANNER_CAMPAIGN_NAME to AnalyticsTracker.KEY_BANNER_LINKED_PRODUCTS_PROMO,
                AnalyticsTracker.KEY_BANNER_REMIND_LATER to false
            )
        )
        triggerEvent(ProductNavigationTarget.ViewLinkedProducts(getRemoteProductId()))
    }

    /**
     * Fetch the shipping class name of a product based on the remote shipping class id
     */
    suspend fun getShippingClassByRemoteShippingClassId(remoteShippingClassId: Long) =
        productRepository.getProductShippingClassByRemoteId(remoteShippingClassId)?.name
            ?: viewState.productDraft?.shippingClass ?: ""

    private fun updateProductState(productToUpdateFrom: ProductAggregate) {
        val updatedDraft = viewState.productAggregateDraft?.let { currentDraft ->
            if (storedProductAggregate.value?.isSame(currentDraft) == true) {
                productToUpdateFrom
            } else {
                productToUpdateFrom.merge(currentDraft)
            }
        } ?: productToUpdateFrom

        loadProductTaxAndShippingClassDependencies(updatedDraft.product)

        viewState = viewState.copy(
            productAggregateDraft = updatedDraft,
            auxiliaryState = ProductDetailViewState.AuxiliaryState.None
        )
        storedProductAggregate.value = productToUpdateFrom
    }

    private fun loadProductTaxAndShippingClassDependencies(product: Product) {
        launch {
            // Fetch current site's shipping class only if a shipping class is assigned to the product and if
            // the shipping class is not available in the local db
            val shippingClassId = product.shippingClassId
            if (shippingClassId != 0L && productRepository.getProductShippingClassByRemoteId(shippingClassId) == null) {
                productRepository.fetchProductShippingClassById(shippingClassId)
            }

            // Pre-load current site's tax class list for use in the product pricing screen
            productRepository.loadTaxClassesForSite()
        }
    }

    private fun observeImageUploadEvents() {
        imageUploadsJob?.cancel()
        imageUploadsJob = launch {
            draftChanges
                .map { it?.product }
                .distinctUntilChanged { old, new -> old?.remoteId == new?.remoteId }
                .map { getRemoteProductId() }
                .filter { productId -> productId != DEFAULT_ADD_NEW_PRODUCT_ID || isAddNewProductFlow }
                .collectLatest { productId ->
                    coroutineScope {
                        mediaFileUploadHandler.observeCurrentUploads(productId)
                            .map { list -> list.map { it.toUri() } }
                            .onEach { viewState = viewState.copy(uploadingImageUris = it) }
                            .launchIn(this)

                        mediaFileUploadHandler.observeSuccessfulUploads(productId)
                            .onEach { addProductImageToDraft(it.toAppModel()) }
                            .launchIn(this)

                        mediaFileUploadHandler.observeCurrentUploadErrors(productId)
                            .onEach { errorList ->
                                if (errorList.isEmpty()) {
                                    viewState = viewState.copy(hasUploadErrors = false)
                                    triggerEvent(HideImageUploadErrorSnackbar)
                                } else {
                                    viewState = viewState.copy(hasUploadErrors = true)
                                    triggerEvent(
                                        ShowUiStringSnackbar(
                                            message = UiStringText(
                                                resources.getMediaUploadErrorMessage(errorList.size)
                                            ),
                                        )
                                    )
                                }
                            }
                            .launchIn(this)

                        awaitCancellation()
                    }
                }
        }
    }

    /**
     * Adds a single image to the list of product draft's images
     */
    fun addProductImageToDraft(image: Product.Image) {
        val imageList = ArrayList<Product.Image>().also {
            it.add(image)
        }
        addProductImageListToDraft(imageList)
    }

    /**
     * Adds multiple images to the list of product draft's images
     */
    fun addProductImageListToDraft(imageList: ArrayList<Product.Image>) {
        // add the existing images to the passed list only
        // if it does not exist in the list already
        viewState.productDraft?.let {
            val updatedImageList = (it.images + imageList).distinct().toList()

            // ...then update the draft's images  with the combined list
            updateProductDraft(images = updatedImageList)
        }
    }

    fun fetchProductCategories() {
        if (_productCategories.value == null) {
            loadProductCategories()
        }
    }

    fun onAddCategoryButtonClicked() {
        tracker.track(AnalyticsEvent.PRODUCT_CATEGORY_SETTINGS_ADD_BUTTON_TAPPED)
        triggerEvent(ProductNavigationTarget.AddProductCategory)
    }

    fun onEditCategory(category: ProductCategory) {
        triggerEvent(ProductNavigationTarget.EditCategory(category))
    }

    fun onProductCategoryAdded(category: ProductCategory) {
        val selectedCategories = viewState.productDraft?.categories?.toMutableList() ?: mutableListOf()
        selectedCategories.add(category)
        updateProductDraft(categories = selectedCategories)
        refreshProductCategories()
    }

    fun productCategoryEdited(updatedCategory: ProductCategory) {
        updateProductDraft(
            categories = viewState.productDraft?.categories
                ?.map {
                    if (it.remoteCategoryId == updatedCategory.remoteCategoryId) updatedCategory else it
                }
        )
        refreshProductCategories()
    }

    fun productCategoryDeleted(deletedCategory: ProductCategory) {
        updateProductDraft(
            categories = viewState.productDraft?.categories
                ?.filter { deletedCategory.remoteCategoryId != it.remoteCategoryId }
        )
        refreshProductCategories()
    }

    /**
     * Refreshes the list of categories by calling the [loadProductCategories] method
     * which eventually checks, if there is anything new to fetch from the server
     *
     */
    fun refreshProductCategories() {
        productCategoriesViewState = productCategoriesViewState.copy(isRefreshing = true)
        loadProductCategories()
    }

    /**
     * Loads the list of categories from the database or from the server.
     * This depends on whether categories are stored in the database, and if any new ones are
     * required to be fetched.
     *
     * @param loadMore Whether to load more categories after the ones loaded
     */
    private fun loadProductCategories(loadMore: Boolean = false) {
        if (productCategoriesViewState.isLoading == true) {
            WooLog.d(WooLog.T.PRODUCTS, "already loading product categories")
            return
        }

        if (loadMore && !productCategoriesRepository.canLoadMoreProductCategories) {
            WooLog.d(WooLog.T.PRODUCTS, "can't load more product categories")
            return
        }

        launch {
            val showSkeleton: Boolean
            if (loadMore) {
                showSkeleton = false
            } else {
                // if this is the initial load, first get the categories from the db and show them immediately
                val productsInDb = productCategoriesRepository.getProductCategoriesList()
                if (productsInDb.isEmpty()) {
                    showSkeleton = true
                } else {
                    _productCategories.value = productsInDb
                    showSkeleton = productCategoriesViewState.isRefreshing == false
                }
            }
            productCategoriesViewState = productCategoriesViewState.copy(
                isLoading = true,
                isLoadingMore = loadMore,
                isSkeletonShown = showSkeleton,
                isEmptyViewVisible = false
            )
            fetchProductCategories(loadMore = loadMore)
        }
    }

    /**
     * Triggered when the user scrolls past the point of loaded categories
     * already displayed on the screen or on record.
     */
    fun onLoadMoreCategoriesRequested() {
        loadProductCategories(loadMore = true)
    }

    /**
     * This method is used to fetch the categories from the backend. It does not
     * check the database.
     *
     * @param loadMore Whether this is another page or the first one
     */
    private suspend fun fetchProductCategories(loadMore: Boolean = false) {
        if (networkStatus.isConnected()) {
            _productCategories.value = productCategoriesRepository.fetchProductCategories(loadMore = loadMore)
                .getOrElse {
                    triggerEvent(ShowSnackbar(R.string.error_generic))
                    productCategoriesRepository.getProductCategoriesList()
                }

            productCategoriesViewState = productCategoriesViewState.copy(
                isLoading = true,
                canLoadMore = productCategoriesRepository.canLoadMoreProductCategories,
                isEmptyViewVisible = _productCategories.value?.isEmpty() == true
            )
        } else {
            triggerEvent(ShowSnackbar(R.string.offline_error))
        }

        productCategoriesViewState = productCategoriesViewState.copy(
            isSkeletonShown = false,
            isLoading = false,
            isLoadingMore = false,
            isRefreshing = false
        )
    }

    /**
     * The method takes in a list of product categories and calculates the order and grouping of categories
     * by their parent ids. This creates a stable sorted list of categories by name. The returned list also
     * has margin data, which can be used to visually represent categories in a hierarchy under their
     * parent ids.
     *
     * @param product the product for which the categories are being styled
     * @param productCategories the list of product categories to sort and style
     * @return [List<ProductCategoryItemUiModel>] the sorted styled list of categories
     */
    fun sortAndStyleProductCategories(
        product: Product,
        productCategories: List<ProductCategory>
    ): List<ProductCategoryItemUiModel> {
        // Get the categories of the product
        val selectedCategories = product.categories

        // Check if the list has any child categories which parent is not included in the list.
        // This is a possibility, e.g.: in a category search result.
        val remoteCategoryIds = productCategories.map { it.remoteCategoryId }.toSet()
        val hasChildWithMissingParentCategory = productCategories.any { category ->
            category.parentId != 0L && !remoteCategoryIds.contains(category.parentId)
        }

        // If there is any missing parent, simply make a flat list. Otherwise, sort incoming categories by their parents.
        val sortedList = if (hasChildWithMissingParentCategory) {
            productCategories
                .sortedBy { it.name.lowercase(Locale.US) }
                .map {
                    ProductCategoryItemUiModel(
                        category = it,
                        margin = resources.getDimensionPixelSize(R.dimen.major_125)
                    )
                }
        } else {
            productCategories.sortCategories(resources)
        }

        // Mark the product categories as selected in the sorted list
        sortedList.forEach { productCategoryItemUiModel ->
            for (selectedCategory in selectedCategories) {
                if (productCategoryItemUiModel.category.remoteCategoryId == selectedCategory.remoteCategoryId) {
                    productCategoryItemUiModel.isSelected = true
                }
            }
        }

        return sortedList
    }

    fun onProductTagsBackButtonClicked() {
        val tags = _addedProductTags.getList()
        // check if there are tags entered that do not exist on the site. If so,
        // call the API to add the tags to the site first
        if (tags.isNotEmpty()) {
            productTagsViewState = productTagsViewState.copy(isProgressDialogShown = true)
            launch {
                val addedTags = productTagsRepository.addProductTags(tags.map { it.name }).getOrElse {
                    emptyList()
                }
                // if there are some tags that could not be added, display an error message
                if (addedTags.size < tags.size) {
                    triggerEvent(ShowSnackbar(R.string.product_add_tag_error))
                }

                // add the newly added tags to the product
                _addedProductTags.clearList()
                updateProductDraft(tags = addedTags.addTags(viewState.productDraft))

                // redirect to the product detail screen
                productTagsViewState = productTagsViewState.copy(isProgressDialogShown = false)
                onBackButtonClicked(ProductExitEvent.ExitProductTags)
            }
        } else {
            // There are no newly added tags so redirect to the product detail screen
            onBackButtonClicked(ProductExitEvent.ExitProductTags)
        }
    }

    /**
     * Method called when a tag is entered
     */
    fun onProductTagAdded(tagName: String) {
        // verify if the entered tagName exists for the site
        // It so, the tag should be added to the product directly
        viewModelScope.launch {
            productTagsRepository.getProductTagByName(tagName)?.let {
                onProductTagSelected(it)
            } ?: run {
                // Since the tag does not exist for the site, add the tag to
                // a list of newly added tags
                _addedProductTags.addNewItem(ProductTag(name = tagName))
                loadProductTags()
            }
        }
    }

    /**
     * Method called when a tag is selected from the list of product tags
     */
    fun onProductTagSelected(tag: ProductTag) {
        updateProductDraft(tags = tag.addTag(viewState.productDraft))
        loadProductTags()
    }

    /**
     * Method called when a tag is removed from the product
     */
    fun onProductTagSelectionRemoved(tag: ProductTag) {
        // check if the tag is newly added. If so, remove it from the newly added tags
        if (_addedProductTags.containsItem(tag)) {
            _addedProductTags.removeItem(tag)
        } else {
            updateProductDraft(tags = tag.removeTag(viewState.productDraft))
        }
        loadProductTags()
    }

    /**
     * Sets the product tag list to the passed list with the current filter applied and already added tags removed
     * Returns a list of product tags with the passed filter applied
     */
    private fun filterProductTagList(productTags: List<ProductTag>) {
        val addedTags = ArrayList<ProductTag>().also {
            it.addAll(_addedProductTags.getList())
            viewState.productDraft?.tags?.let { draftTags ->
                it.addAll(draftTags)
            }
        }

        _productTags.value = if (productTagsViewState.currentFilter.isEmpty()) {
            productTags.filter { !addedTags.contains(it) }
        } else {
            productTags.filter {
                it.name.contains(
                    productTagsViewState.currentFilter,
                    ignoreCase = true
                ) && !addedTags.contains(it)
            }
        }
    }

    /**
     * Called when user types into product tag screen so we can provide live filtering
     */
    fun setProductTagsFilter(filter: String) {
        productTagsViewState = productTagsViewState.copy(currentFilter = filter)

        launch {
            val productTags = productTagsRepository.getProductTags()
            filterProductTagList(productTags)

            // fetch from the backend when a filter exists in case not all tags have been fetched yet
            if (filter.isNotEmpty()) {
                fetchProductTags(searchQuery = filter)
            }
        }
    }

    /**
     * Called when user exits the product tag fragment to clear the stored filter
     * (otherwise it will be retained when the user returns to the tag fragment)
     */
    fun clearProductTagsState() {
        productTagsViewState = productTagsViewState.copy(currentFilter = "")
    }

    /**
     * Refreshes the list of tags by calling the [loadProductTags] method
     * which eventually checks, if there is anything new to fetch from the server
     *
     */
    fun refreshProductTags() {
        productTagsViewState = productTagsViewState.copy(isRefreshing = true)
        loadProductTags()
    }

    /**
     * Loads the list of tags from the database or from the server.
     * This depends on whether tags are stored in the database, and if any new ones are
     * required to be fetched.
     *
     * @param loadMore Whether to load more tags after the ones loaded
     */
    fun loadProductTags(loadMore: Boolean = false) {
        if (productTagsViewState.isLoading == true) {
            WooLog.d(WooLog.T.PRODUCTS, "already loading product tags")
            return
        }

        if (loadMore && !productTagsRepository.canLoadMoreProductTags) {
            WooLog.d(WooLog.T.PRODUCTS, "can't load more product tags")
            return
        }

        launch {
            val showSkeleton: Boolean
            if (loadMore) {
                showSkeleton = false
            } else {
                // if this is the initial load, first get the tags from the db and show them immediately
                val productTagsInDb = productTagsRepository.getProductTags()
                if (productTagsInDb.isEmpty()) {
                    showSkeleton = true
                } else {
                    filterProductTagList(productTagsInDb)
                    showSkeleton = false
                }
            }
            productTagsViewState = productTagsViewState.copy(
                isLoading = true,
                isLoadingMore = loadMore,
                isSkeletonShown = showSkeleton,
                isEmptyViewVisible = false
            )
            fetchProductTags(loadMore = loadMore, searchQuery = productTagsViewState.currentFilter)
        }
    }

    fun onDuplicateProduct() {
        val storedProduct = storedProductAggregate.value
            ?.takeIf { it.remoteId > DEFAULT_ADD_NEW_PRODUCT_ID }
            ?: return

        tracker.track(AnalyticsEvent.PRODUCT_DETAIL_DUPLICATE_BUTTON_TAPPED)
        if (viewState.productAggregateDraft?.isSame(storedProduct) == false) {
            triggerEvent(
                ShowDialog(
                    titleId = R.string.product_duplicate_discard_changes_title,
                    messageId = R.string.product_duplicate_discard_changes_message,
                    positiveButtonId = R.string.product_duplicate_discard_changes_action,
                    negativeButtonId = R.string.cancel,
                    positiveBtnAction = { _, _ -> duplicateStoredProduct(storedProduct) }
                )
            )
        } else {
            duplicateStoredProduct(storedProduct)
        }
    }

    private fun duplicateStoredProduct(storedProduct: ProductAggregate) {
        launch {
            triggerEvent(ShowDuplicateProductInProgress)
            val result = duplicateProduct(storedProduct)

            if (result.isSuccess) {
                tracker.track(AnalyticsEvent.DUPLICATE_PRODUCT_SUCCESS)
                triggerEvent(OpenProductDetails(result.getOrThrow()))
            } else {
                tracker.track(AnalyticsEvent.DUPLICATE_PRODUCT_FAILED)
                triggerEvent(ShowDuplicateProductError)
            }
        }
    }

    /**
     * Triggered when the user scrolls past the point of loaded tags
     * already displayed on the screen or on record.
     */
    fun onLoadMoreTagsRequested() {
        loadProductTags(loadMore = true)
    }

    /**
     * This method is used to fetch the tags from the backend. It does not
     * check the database.
     *
     * @param loadMore Whether this is another page or the first one
     * @param searchQuery optional search query to fetch only matching tags
     */
    private suspend fun fetchProductTags(loadMore: Boolean = false, searchQuery: String? = null) {
        if (networkStatus.isConnected()) {
            val products = productTagsRepository.fetchProductTags(
                loadMore = loadMore,
                searchQuery = searchQuery
            ).getOrElse {
                triggerEvent(ShowSnackbar(R.string.error_generic))
                productTagsRepository.getProductTags()
            }
            filterProductTagList(products)

            productTagsViewState = productTagsViewState.copy(
                isLoading = true,
                canLoadMore = productTagsRepository.canLoadMoreProductTags,
                isEmptyViewVisible = products.isEmpty() &&
                    _addedProductTags.isEmpty() &&
                    searchQuery.isNullOrEmpty()
            )
        } else {
            triggerEvent(ShowSnackbar(R.string.offline_error))
        }

        productTagsViewState = productTagsViewState.copy(
            isSkeletonShown = false,
            isLoading = false,
            isLoadingMore = false,
            isRefreshing = false
        )
    }

    suspend fun getBundledProductsSize(remoteId: Long): Int {
        return getBundledProductsCount(remoteId)
    }

    suspend fun getComponents(remoteId: Long): List<Component> {
        return getComponentProducts(remoteId)
    }

    fun onSubscriptionExpirationChanged(selectedExpirationValue: Int) {
        updateProductSubscription(length = selectedExpirationValue)
    }

    private fun hasSubscriptionExpirationChanges(): Boolean {
        return storedProductAggregate.value?.subscription?.length != viewState.subscriptionDraft?.length
    }

    fun onProductCategorySearchQueryChanged(query: String) {
        productCategorySearchQuery.value = query
    }

    fun onProductCategorySearchStateChanged(open: Boolean) {
        productCategorySearchQuery.value = if (open) {
            productCategorySearchQuery.value.orEmpty()
        } else {
            null
        }
    }

    fun onCustomFieldsClicked() {
        require(isProductStoredAtSite) {
            "Can't launch custom fields when product is not saved yet"
        }
        tracker.track(stat = AnalyticsEvent.PRODUCT_DETAIL_CUSTOM_FIELDS_TAPPED)
        triggerEvent(ProductNavigationTarget.ViewCustomFields(getRemoteProductId()))
    }

    private fun observeProductCategorySearchQuery() {
        viewModelScope.launch {
            productCategorySearchQuery
                .withIndex()
                .filterNot {
                    // Skip the first time customer focuses the Search View
                    it.index == 1 && it.value == ""
                }
                .map { it.value }
                .debounce {
                    if (it.isNullOrEmpty()) 0L else AppConstants.SEARCH_TYPING_DELAY_MS
                }
                .collectLatest {
                    val oldValue = _productCategories.value
                    productCategoriesViewState = productCategoriesViewState.copy(
                        isRefreshing = true
                    )
                    _productCategories.value = productCategoriesRepository.searchCategories(it)
                        .getOrElse {
                            triggerEvent(ShowSnackbar(R.string.error_generic))
                            oldValue
                        }
                    productCategoriesViewState = productCategoriesViewState.copy(
                        isRefreshing = false
                    )
                }
        }
    }

    fun openUploadScreen() {
        triggerEvent(ProductNavigationTarget.ViewMediaUploadErrors(getRemoteProductId()))
    }

    fun setTrashActionPossible(isTrashActionPossible: Boolean) {
        isTrashActionPossibleFlow.value = isTrashActionPossible
    }

    /**
     * Sealed class that handles the back navigation for the product detail screens while providing a common
     * interface for managing them as a single type. Currently used in all the product sub detail screens when
     * back is clicked or DONE is clicked.
     *
     * Add a new class here for each new product sub detail screen to handle back navigation.
     */
    sealed class ProductExitEvent : Event() {
        object ExitExternalLink : ProductExitEvent()
        object ExitSettings : ProductExitEvent()
        object ExitProductCategories : ProductExitEvent()
        object ExitProductTags : ProductExitEvent()
        object ExitLinkedProducts : ProductExitEvent()
        object ExitProductDownloads : ProductExitEvent()
        object ExitProductDownloadsSettings : ProductExitEvent()
        object ExitProductAttributeList : ProductExitEvent()
        object ExitProductAddAttribute : ProductExitEvent()
        object ExitProductAddAttributeTerms : ProductExitEvent()
        object ExitProductRenameAttribute : ProductExitEvent()
        object ExitAttributesAdded : ProductExitEvent()
        object ExitProductAddons : ProductExitEvent()
        object ExitProductSubscriptions : ProductExitEvent()
        object ExitProductQuantityRules : ProductExitEvent()
        object ExitProductSubscriptionExpiration : ProductExitEvent()
    }

    object HideImageUploadErrorSnackbar : Event()

    object ShowLinkedProductPromoBanner : Event()

    data class OpenProductDetails(val productRemoteId: Long) : Event()

    object ShowDuplicateProductError : Event()

    object ShowDuplicateProductInProgress : Event()

    data class ShowBlazeCreationScreen(val productId: Long) : Event()

    data class ShowAIProductDescriptionBottomSheet(
        val productTitle: String,
        val productDescription: String?
    ) : Event()

    object ProductUpdated : Event()

    data class ShowSaveProductError(@StringRes val title: Int, val message: UiString) : Event()

    data class TrashProduct(val productId: Long) : Event()

    object ShowStopUsingForVariationsConfirmation : Event()

    /**
     * [productDraft] is used for the UI. Any updates to the fields in the UI would update this model.
     * [storedProductAggregate.value] is the [Product] model that is fetched from the API and available in the local db.
     * This is read only and is not updated in any way. It is used in the product detail screen, to check
     * if we need to display the UPDATE menu button (which is only displayed if there are changes made to
     * any of the product fields).
     *
     * When the user first enters the product detail screen, the [productDraft] and [storedProductAggregate.value] are the same.
     * When a change is made to the product in the UI, the [productDraft] model is updated with whatever change
     * has been made in the UI.
     */
    @Parcelize
    data class ProductDetailViewState(
        val productAggregateDraft: ProductAggregate? = null,
        val auxiliaryState: AuxiliaryState = AuxiliaryState.None,
        val uploadingImageUris: List<Uri>? = null,
        val hasUploadErrors: Boolean? = null,
        val isProgressDialogShown: Boolean? = null,
        val showBottomSheetButton: Boolean? = null,
        val isConfirmingTrash: Boolean = false,
        val isUploadingDownloadableFile: Boolean? = null,
        val isVariationListEmpty: Boolean? = null,
        val areImagesAvailable: Boolean
    ) : Parcelable {
        val productDraft
            get() = productAggregateDraft?.product
        val subscriptionDraft
            get() = productAggregateDraft?.subscription
        val draftPassword
            get() = productDraft?.password

        fun copy(productDraft: Product?) = copy(
            productAggregateDraft = productDraft?.let {
                productAggregateDraft?.copy(product = it) ?: ProductAggregate(product = it)
            }
        )

        fun copy(subscriptionDraft: SubscriptionDetails?) = copy(
            productAggregateDraft = productAggregateDraft?.copy(subscription = subscriptionDraft)
        )

        @Parcelize
        sealed class AuxiliaryState : Parcelable {
            @Parcelize
            data object Loading : AuxiliaryState()

            @Parcelize
            data object None : AuxiliaryState()

            @Parcelize
            data class Error(@StringRes val message: Int) : AuxiliaryState()
        }
    }

    @Parcelize
    data class ProductCategoriesViewState(
        val isSkeletonShown: Boolean? = null,
        val isLoading: Boolean? = null,
        val isLoadingMore: Boolean? = null,
        val canLoadMore: Boolean? = null,
        val isRefreshing: Boolean? = null,
        val isEmptyViewVisible: Boolean? = null,
        val searchQuery: String? = null
    ) : Parcelable {
        val isAddCategoryButtonVisible: Boolean
            get() = isRefreshing == false

        val isSearchOpen: Boolean
            get() = searchQuery != null
    }

    @Parcelize
    data class ProductTagsViewState(
        val isSkeletonShown: Boolean? = null,
        val isLoading: Boolean? = null,
        val isLoadingMore: Boolean? = null,
        val canLoadMore: Boolean? = null,
        val isRefreshing: Boolean? = null,
        val isEmptyViewVisible: Boolean? = null,
        val isProgressDialogShown: Boolean? = null,
        val currentFilter: String = "",
        val isLinkedProductPromoShown: Boolean? = null
    ) : Parcelable

    @Parcelize
    data class ProductDownloadsViewState(
        val isUploadingDownloadableFile: Boolean? = null
    ) : Parcelable

    @Parcelize
    data class GlobalAttributesViewState(
        val isSkeletonShown: Boolean? = null
    ) : Parcelable

    @Parcelize
    data class GlobalAttributesTermsViewState(
        val isSkeletonShown: Boolean? = null
    ) : Parcelable

    @Parcelize
    data class AttributeListViewState(
        val isFetchingVariations: Boolean = false,
        val progressDialogState: ProgressDialogState? = null
    ) : Parcelable

    data class AttributeSettingsState(
        val isEnabled: Boolean,
        val isVisible: Boolean,
        val isUsedForVariationsShown: Boolean,
        val isUsedForVariations: Boolean
    )

    data class MenuButtonsState(
        val saveOption: Boolean,
        val saveAsDraftOption: Boolean,
        val publishOption: Boolean,
        val viewProductOption: Boolean,
        val shareOption: Boolean,
        val showShareOptionAsAction: Boolean,
        val duplicateOption: Boolean,
        val trashOption: Boolean
    )
}
