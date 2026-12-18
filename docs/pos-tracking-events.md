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

The events `card_present_collect_payment_success`, `card_present_collect_interac_payment_success`,
`card_present_collect_payment_failed` and `cash_collect_payment_success` include the available checkout timings.
`card_present_collect_payment_cancelled` keeps its existing properties without checkout timing or `sync_strategy`.
`sync_strategy` is the active products source at checkout: `local_catalog`, `remote`, or `unknown`.
Older loaded and outdated-item events use `local_catalog_file` for the same local source; map that value
to `local_catalog` when comparing event families.

| Optional integer milliseconds | Start boundary |
| --- | --- |
| `pos_time_since_checkout_started_ms` | Order-draft creation entry, before async work |
| `pos_time_since_order_sync_completed_ms` | Successful order creation for this checkout |
| `pos_time_since_payment_confirmed_ms` | Native/Tap to Pay capture-state entry after local receipt lookup and before backend capture, including confirmed-intent retry |

Durations use `SystemClock.elapsedRealtime()`, including sleep. Zero is valid; missing/negative values are omitted.
The Android Tracks SDK serializes custom properties as strings. These durations are integer-valued milliseconds;
cast them to numbers for analysis or comparison with iOS raw payloads.
`pos_time_since_reader_ready_ms` is omitted: the SDK input callback has no operation identity, and processing entry does not prove readiness.
Automatic product/coupon removal re-sync also restarts checkout timing; this measures a synchronization attempt, not a physical press.
Three shared timestamps live in `WooPosAnalyticsTrackingDataKeeper`; there are no per-attempt timing contexts.
Checkout entry resets stage timestamps, and an order-sync generation guard ignores results from an earlier checkout.
Card success samples the legacy wall clock before the order property lookup and the elapsed clock after it.
Card outcomes clear confirmation. Cancellation clears confirmation without emitting it.
Cash reads checkout/sync timing without clearing card confirmation, so overlapping card completion retains its own start boundary.
The existing cart reset clears all timestamps. Native retries retain checkout/sync timing; no unique attempt or journey identity is emitted.
Native and Tap to Pay use the existing `CapturingPayment` status after successful local receipt lookup and before
backend capture. A missing receipt fails before this status and omits confirmation timing. iOS records confirmed
processing completion before backend capture, without this receipt-URL requirement. Account for this boundary
difference when comparing platforms. Remote readers start it for `requires_capture`/`succeeded` before backend capture;
simulation omits confirmation.
Existing wall-clock properties, units, checkout counter and reset behavior remain unchanged. These metrics do not measure first display or card touch.

For timing coverage, select Android and iOS cohorts separately with each platform's app-version/build metadata.
Use the first released version/build that contains these fields as that platform's lower bound; the release
boundaries can differ. No runtime timing-version property is emitted. Within each cohort, count the eligible
terminal events and the events with each timing property. A missing property means its start boundary is
unavailable or its duration is invalid; it does not mean zero. Keep valid zero durations in timing distributions.

### Interac sales

Count each card sale once using the generic success. Use both lines for Interac only.

```sql
WHERE eventname = 'woocommerceandroid_pos_card_present_collect_payment_success'
  AND element_at(eventprops, 'payment_method_type') = 'card_interac'
```

Native and Wi-Fi readers send one supplemental `pos_card_present_collect_interac_payment_success` at final
Interac success. It copies the generic event's timing and reader fields and omits `amount_normalized`,
`currency` and `order_id`. Exclude it from sale counts and timing coverage. Older native builds sent it at
processing completion without checkout timings. Older Wi-Fi builds sent only the generic event.

Timing ends when the app recognizes success, before the success screen and any subsequent order refresh.
Native readers report `PaymentCompleted` after the store call succeeds or the app verifies capture with Stripe.
For a previously uncaptured intent the app checks the refreshed status and keeps the original confirmed method.
An Interac intent that already succeeded before the store call cannot prove that the store recorded it.
Wi-Fi readers report `Completed` after the store call succeeds. The Wi-Fi simulator skips that call.
Failed or canceled attempts send neither success.

### Sale timing queries

Cast durations to numbers before subtraction. Use `milliseconds_since_order_sync_success` (sync),
`milliseconds_since_reader_ready_to_collect_payment` (ready) and `milliseconds_since_card_tapped` (tap).
Require `reader_ready_signal` for steps that use ready on builds that send the signal.
Retries can retain an earlier legacy marker. Keep each sale for all steps with valid markers.

| Step | Milliseconds | Include when |
| --- | --- | --- |
| Order creation | `pos_time_since_checkout_started_ms` minus `pos_time_since_order_sync_completed_ms` | Both exist and checkout ≥ sync elapsed ≥ 0 |
| Order sync to reader ready, including connection wait after sync | sync minus ready | `pos_time_since_order_sync_completed_ms` exists for this checkout and sync ≥ ready > 0 |
| Reader preparation only | `milliseconds_from_order_sync_to_reader_ready` | Present and nonnegative |
| Waiting for the card | ready minus tap | ready ≥ tap > 0 |
| Processing through success | tap | tap > 0 |

Preparation starts at the latest of order sync, reader connection and attempt start.
Do not add `milliseconds_waiting_for_reader_connection` to it. Connection wait starts at the first customer
interaction and can overlap order creation. If checkout reuses an order without a new sync, omit order creation
and the inclusive sync-to-ready interval.

iOS marks the tap when the SDK starts processing. Native Android marks it at capture start after confirmation
and receipt lookup. Android therefore includes that work in waiting and excludes it from processing.
Compare checkout to success or ready to success with equivalent ready signals across platforms.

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
