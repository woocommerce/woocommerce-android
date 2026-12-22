# Remote Config

Values the app reads from the WordPress.com `mobile/config` endpoint, so we can change them without a release. Each value resolves as local override (debug builds only), then last fetched value, then default.

## Adding a key

- A setting we may need to change without an app release, such as a minimum plugin version, goes in `RemoteConfigKeys.kt` with the current value as its default. Add it to `all` too.
- Fixed values the app has to match, such as server error codes, stay as constants.
- Use the same wire name as iOS, and never rename it.
- Without a server value the key acts like a constant, so it can ship before the endpoint has it.

## Reading a value

- Inject `RemoteConfigProvider` and call `remoteConfig.value(RemoteConfigKeys.SomeKey)`.
- Only the type of a server value is checked. Guard against values that would crash or break the feature, such as a negative count.

## Testing

- Mock `RemoteConfigProvider`. To try a value in the app, override it in Developer Options.
