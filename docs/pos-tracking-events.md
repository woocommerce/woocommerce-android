# POS — Tracking Events

Do NOT use store app patterns (`AnalyticsEvent` enum, `AnalyticsTrackerWrapper`, `KEY_`/`VALUE_` constants) in POS code.

## Adding an Event

1. **Add a sealed class entry** to [`WooPosAnalyticsEvent.kt`](../WooCommerce/src/main/kotlin/com/woocommerce/android/ui/woopos/util/analytics/WooPosAnalyticsEvent.kt). Use `data object` for simple events and `data class` for events with properties.
   ```kotlin
   // Simple event (no properties)
   data object MyActionTapped : Event() {
       override val name: String = "my_action_tapped"
   }

   // Event with properties
   data class MyFeatureLoaded(val itemCount: Int, val source: ItemsListSource) : Event() {
       override val name: String = "my_feature_loaded"

       init {
           addProperties(
               mapOf(
                   "item_count" to itemCount.toString(),
                   ItemsListSource.SOURCE to source.value
               )
           )
       }
   }
   ```

   For error events, use the `Error` sealed class:
   ```kotlin
   data class MyFeatureError(
       override val errorContext: KClass<out Any>,
       override val errorType: String?,
       override val errorDescription: String?,
   ) : Error() {
       override val name: String = "my_feature_failed"
   }
   ```

   Event names use `snake_case` strings (not `UPPER_SNAKE_CASE` enums like the store app).

2. **Add typed constants** (if needed) to [`WooPosAnalyticsEventConstant.kt`](../WooCommerce/src/main/kotlin/com/woocommerce/android/ui/woopos/util/analytics/WooPosAnalyticsEventConstant.kt). POS uses typed enums instead of `KEY_`/`VALUE_` string constants:
   ```kotlin
   object WooPosAnalyticsEventConstant {
       enum class MyFeatureType(val value: String) {
           OPTION_A("option_a"),
           OPTION_B("option_b");

           override fun toString(): String = value

           companion object {
               const val FEATURE_TYPE = "feature_type"
           }
       }
   }
   ```

3. **Track the event** via injected `WooPosAnalyticsTracker`. `track()` is a **suspend function** that dispatches to `Dispatchers.IO` and automatically adds common POS properties via `WooPosAnalyticsCommonPropertiesProvider`.
   ```kotlin
   // In ViewModel constructor:
   private val analyticsTracker: WooPosAnalyticsTracker,

   // Simple event
   analyticsTracker.track(WooPosAnalyticsEvent.Event.MyActionTapped)

   // Event with properties (passed via constructor)
   analyticsTracker.track(
       WooPosAnalyticsEvent.Event.MyFeatureLoaded(
           itemCount = items.size,
           source = ItemsListSource.PRODUCT
       )
   )
   ```

4. **Write tests** verifying the track call:
   ```kotlin
   private val analyticsTracker: WooPosAnalyticsTracker = mock()

   @Test
   fun `when action performed, then event is tracked`() = runTest {
       viewModel.onActionPerformed()
       verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.MyActionTapped)
   }
   ```

## Dedicated Tracker Classes

When a feature has many tracking calls, extract a dedicated tracker (e.g., `WooPosBarcodeEventTracker`, `WooPosPaymentStateAnalyticsTracker`) that wraps `WooPosAnalyticsTracker`.

## Naming Conventions

| Suffix | Description |
|--------|-------------|
| `_tapped` | User clicked a view |
| `_loaded` | Data populated a view |
| `_failed` | Request error |
| `_success` | Request success |
| `_selected` | User selected an option |
| `_shown` | View shown to user |

## Checkout timing

`card_present_collect_payment_success`, `card_present_collect_payment_failed` and `cash_collect_payment_success`
include the available checkout timings. For a successful card payment, timing ends when POS recognizes
success, before the success screen and order refresh. POS reads the legacy timers before it builds
the sale properties and the checkout timers just after.

| Field | When the timer starts |
| --- | --- |
| `pos_time_since_checkout_started_ms` | POS starts creating the order draft, including on automatic resync. |
| `pos_time_since_order_sync_completed_ms` | Order creation succeeds for this checkout. |
| `pos_time_since_payment_confirmed_ms` | Native capture starts after receipt lookup, or the Wi-Fi reader reports `requires_capture` or `succeeded`. |

Native readers and Tap to Pay require a receipt URL before capture. iOS records confirmation without this check.
The Wi-Fi simulator skips confirmation. Android omits `pos_time_since_reader_ready_ms` because the SDK input
callback has no payment ID.

`WooPosAnalyticsTrackingDataKeeper` resets the timers at checkout and ignores earlier sync results.
Native retries keep checkout and sync times. Card outcomes clear confirmation. Cash neither sends nor clears it.
`card_present_collect_payment_cancelled` omits the three timers and `sync_strategy`. A new cart clears all timestamps.

`card_present_collect_payment_cancelled` fires only when the payment is cancelled on the reader or the Tap to Pay
screen, with `cancellation_source` set to `card_reader` as on iOS. It does not fire when POS stops card collection
itself, for example for a cash payment, on the way back to the cart or when the reader disconnects.
Tapping Disconnect sends only `card_reader_disconnect_tapped`, as on iOS.

`sync_strategy` identifies the product source at checkout as `local_catalog`, `remote` or `unknown`.
Older loaded and outdated-item events call the local source `local_catalog_file`.

### Interac sales

Use both filters to count Interac sales once in Tracks.

```sql
WHERE eventname = 'woocommerceandroid_pos_card_present_collect_payment_success'
  AND element_at(eventprops, 'payment_method_type') = 'card_interac'
```

At final success, native and Wi-Fi readers also send `pos_card_present_collect_interac_payment_success` once.
It copies the timings and payment method but omits `amount_normalized`, `currency` and `order_id`.
Exclude it from counts and timing coverage. Older native builds sent it before capture without timings.
Older Wi-Fi builds omitted it.

After a store error, native POS keeps the confirmed method if it verifies capture of the same payment.
An intent that already succeeded before the store call cannot verify that call.
Failed and canceled attempts send neither success event.

### Sale timing queries

Cast Tracks values to numbers. The three checkout timers use `SystemClock.elapsedRealtime()` and include sleep.
Keep zero durations for these timers. If a marker is missing, skip only that step. Check coverage by platform and build.

For the legacy fields below, use `milliseconds_since_order_sync_success` as sync,
`milliseconds_since_reader_ready_to_collect_payment` as ready and `milliseconds_since_card_tapped` as tap.
Require `reader_ready_signal` for steps that use ready on builds that send it. Wi-Fi readers (`transport = wifi_lan`)
do not set ready or tap. Skip those steps even if a retry left an earlier timestamp.

| Step | Milliseconds | Required markers |
| --- | --- | --- |
| Order creation | `pos_time_since_checkout_started_ms` minus `pos_time_since_order_sync_completed_ms` | Both values and the result are nonnegative |
| Sync to reader ready, including connection wait after sync | sync minus ready | Current checkout has `pos_time_since_order_sync_completed_ms` and sync ≥ ready > 0 |
| Reader preparation | `milliseconds_from_order_sync_to_reader_ready` | Value ≥ 0 |
| Waiting for the card | ready minus tap | ready ≥ tap > 0 |
| Processing through success | tap | tap > 0 |

Preparation starts at the latest of sync, connection and attempt start. POS records `reader_connected_at_checkout`
at the first customer interaction. Connection wait starts then and can overlap order creation.
Do not add `milliseconds_waiting_for_reader_connection` to preparation.

Native Android marks the tap when the card is collected, before confirmation. Builds 24.7 to 26.3 mark it at
capture start, which puts confirmation and receipt lookup in waiting time. iOS marks the first processing state,
which a reader message can also trigger. Across platforms, compare waiting and processing only from Android 26.4.
For older builds, compare checkout to success or ready to success. Require `reader_ready_signal = input_requested`.

## Roles M1

Roles events and the extra `loaded` properties are gated by `WOO_POS_ROLES`.
`loaded` includes known `access_control_mode` (`none` or `local`), native Boolean
`cashier_pin_configured`, and native Boolean `device_security_active`. Unknown values are omitted.
The device snapshot uses the first OS reading in this POS session; later known App Pinning changes
use `device_security_state_changed`. Completing the guide does not establish an active OS session.
Lock preferences are not included on `loaded`.

Every `lock_setting_changed.new_value` is a String: `"true"`/`"false"` for switches and
`"never"`/`"1"`/`"2"`/`"5"`/`"10"`/`"15"` for inactivity minutes. `unlock_success` keeps native
Boolean switch snapshots and includes the applied preferences, including defaults.
Capabilities are sorted identifiers encoded as one JSON String. Approval requests capture the
requester's properties once and retain them for the grant; the approver does not replace the operator.
PIN failures describe complete submitted checks, with `verification_error` for local verification errors.
Polling, canceled requests and operation failures after accepted approval do not emit PIN failures.

Roles outcomes use the existing tracker queue without suspending security or recovery operations.
The existing Android sink adds POS/device and store context. Inspect the pre-upload JSON to verify
native types; warehouse String flattening alone does not establish the emitted type.
