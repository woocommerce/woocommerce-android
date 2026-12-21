# POS security and PINs

POS paths start in [ui/woopos](../WooCommerce/src/main/kotlin/com/woocommerce/android/ui/woopos).
Find the named tests under the same package tree in `src/test` or `src/androidTest`.

## Who can act?

- A PIN unlocks a local preset for one store on this device. Both presets use the signed-in account.
  Sales use `WooPosTotalsRepository` → `OrderCreateEditRepository` → FluxC for the selected site.
  Only the endpoint contract establishes server permissions. If it is missing, report those permissions as unknown.
- `roles/WooPosLocalRole.kt` gives Admin every `WooPosCapability`. Cashier can process sales, view orders and
  apply coupons. Checkout has no explicit `PROCESS_SALES` check. Keep shared capabilities for analytics.
  `util/analytics/WooPosRolesAnalyticsProperties.kt` reports the full preset. See `WooPosCapabilityTest` and
  `WooPosRolesAnalyticsPropertiesTest`.
- Use the retained `roles/lock/WooPosAccessSession.allows` for actions. With roles enabled it checks the site,
  logout and session lifetime. Locked denies access. Unprotected allows access. Use `canRetainProtectedState`
  only to keep UI state through a lock.
- For actions that allow a one-time override, use `roles/approval/WooPosApprovalViewModel.requestApproval`.
  Approval leaves Cashier active. For delayed protected actions recheck the original `approvalScope()`
  (site and generation) and target. Unprotected sessions have no approval scope.
  For example, applying a coupon does not permit creation. Follow `home/toolbar/WooPosHomeFloatingToolbarViewModel`
  and `home/items/WooPosItemsViewModel`. Both gate dispatch on `WooPosApprovalAction.CreateCoupon`
  and recheck availability after approval. See
  `WooPosHomeFloatingToolbarViewModelTest` and `WooPosApprovalViewModelTest`.

## Startup, routes and windows

- Launches and incoming intents can reach [MainActivity](../WooCommerce/src/main/kotlin/com/woocommerce/android/ui/main/MainActivity.kt)
  or `root/WooPosEntryActivity` before POS appears. Like `ui/login/MagicLinkInterceptActivity`, check
  `WooPosActivity.admitEntry` before routing. Preserve the startup cover.
  `root/WooPosEntryRules` consults the live owner first. Without one,
  `roles/lock/WooPosShouldReopenPOS` resolves flags, the selected store's active marker and PIN protection.
  A failed protection read assumes protection. A launcher return can reopen POS.
- For an incoming route to a live register, preserve `PendingEntry` and its exit approval. Recheck the active
  unlocked owner and payment guard before forwarding. A pinned task root must first be unpinned.
  See `WooPosEntryRulesTest` and `WooPosShouldReopenPOSTest`.
- In `root/WooPosActivity.onCreate`, keep the navigation state on configuration change. After process death,
  restart at splash to rebuild the in-memory sale session. Preserve `protectWindow` during admission and protection.
  It disables Recents screenshots on API 33+ and uses `FLAG_SECURE` on older devices.
  Check locked input, dialogs and underlying content with `WooPosRootScreenLockTest` and `WooPosLockTransitionTest`.

## PIN changes and recovery

- Keep initialization locked on storage failure. Use `WooPosAccessSession.retryStorage` and the shared
  `roles/lock/WooPosLocalRateLimiter` for unlock and approval attempts. Preserve persisted waits across restarts.
  See `WooPosAccessSessionTest`, `WooPosLocalRateLimiterTest` and `WooPosPINIntegrationTest`.
- Follow `settings/details/security/WooPosSettingsSecurityRoute` for fresh Admin PIN approval on change or
  disable. Keep setup and commit checks in the security ViewModels. Removing Admin in
  `roles/pin/WooPosLocalPINStore` removes both PINs for that site. Wait for durable completion on disable.
- A missing selected site can coexist with a signed-in account. Keep logout cleanup in `ui/login/AccountRepository`.
  At startup `AppInitializer` uses `roles/pin/WooPosClearLocalPINData.clearOnStartup`. Recheck authentication
  before clearing data across stores so a new login stops cleanup. If logout cannot clear PINs,
  retain protection. See `WooPosClearLocalPINDataOnStartupTest`.
  `roles/forgotpin/WooPosForgotPINSignOut` saves a reset reminder before logout and removes it on failure.
  See `WooPosForgotPINSignOutTest`.

## Input, payments and links

- For touch and hardware keys check `WooPosActivity.onUserInteraction` and
  `common/composeui/modifier/WooPosUserActivity.kt`. Soft keyboard edits can bypass both. See `WooPosMoneyInputField`
  in `common/composeui/component/WooPosInputFields.kt`. Report `LocalWooPosUserActivity` at the start of
  `onValueChange`, even for rejected edits. Keep programmatic prefill out of this callback.
  Check the last edit and timeout restart in `WooPosInputActivityTest` and `WooPosAutoLockTest`.
- In `roles/lock/WooPosAutoLock`, active collection pauses idle and manual lock. Only Tap to Pay suppresses
  background lock. Unconfirmed capture blocks exit but allows locking. Follow `home/totals/WooPosTotalsViewModel`
  for owner updates and release, or use `duringPayment` around a bounded submission. Keep after-sale lock.
- Request `IssueRefund` in `orders/WooPosOrdersScreen`. Preserve the order and scope checks in
  `WooPosOrdersCoordinator` and `orders/details/refund/WooPosRefundViewModel.canSubmitRefund`.
  `WooPosRefundSubmissionProcessor` tracks the Interac reader step separately from backend submission.
  A lock does not cancel a refund. After card success retry only the backend notification.
  See `WooPosRefundViewModelTest` and `WooPosRefundSubmissionProcessorTest`.
- Open authenticated pages through `WooPosNavigationEvent.OpenWebView` or embed `WooPosSessionWebView`
  from `common/composeui/component/authenticatedwebview/WooPosWebSession.kt`. One approval cannot grant
  ongoing `MANAGE_STORE_SETTINGS` access. Keep the live `webScope()` check on return and callbacks.
  For protected pages the wrapper disables popups and destroys the view on release. Direct authenticated `WCWebView`
  calls skip these checks. Test lock, Cashier and site change with `WooPosStorePagesAccessTest`.
