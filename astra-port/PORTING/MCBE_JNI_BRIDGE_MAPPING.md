# JNI bridge mapping worksheet — MCBE ARMv7

## Purpose

This worksheet organizes the 68 exported JNI-style names inventoried from the
user-provided `libminecraftpe.so` (reported as MCBE 26.71). It is a research
index only. It does not claim that any export is a gameplay hook or that its
Java declaration/signature is known.

## Evidence baseline

- ELF: ELF32, little-endian, ARM / EM_ARM
- SHA-256: `8ae412898c44671391e66e2648ee72d74ef398b7bcd60b219c281b9d83f739fd`
- Exported JNI-style names: 68
- Java declarations, descriptors, argument types, and return types: **not verified**
- Runtime patching: **disabled**

## Categorized export inventory

### MainActivity — lifecycle, input, UI and platform state

- `MainActivity_nativeBackPressed`
- `MainActivity_nativeBackSpacePressed`
- `MainActivity_nativeClearAButtonState`
- `MainActivity_nativeKeyHandler`
- `MainActivity_nativeOnDestroy`
- `MainActivity_nativeResize`
- `MainActivity_nativeReturnKeyPressed`
- `MainActivity_nativeRunNativeCallbackOnUiThread`
- `MainActivity_nativeSetHeadphonesConnected`
- `MainActivity_nativeSetTextboxText`
- `MainActivity_nativeShiftKeyPressed`
- `MainActivity_nativeShutdown`
- `MainActivity_nativeStopThis`
- `MainActivity_nativeSuspend`
- `MainActivity_nativeSuspendGameplayUpdates`
- `MainActivity_nativeWaitCrashManagementSetupComplete`
- `MainActivity_nativeStoragePermissionRequestResult`
- `MainActivity_nativeOnPickFileCanceled`
- `MainActivity_nativeOnPickFileSuccess`
- `MainActivity_nativeOnPickImageCanceled`
- `MainActivity_nativeOnPickImageSuccess`
- `MainActivity_nativeProcessIntentUriQuery`
- `MainActivity_nativeLoginData`
- `MainActivity_nativeDeviceCorrelation`
- `MainActivity_nativeGetDeviceId`
- `MainActivity_nativeSetIntegrityToken`
- `MainActivity_nativeSetIntegrityTokenErrorMessage`

### MainActivity — build and environment queries

- `MainActivity_isAndroidAmazon`
- `MainActivity_isAndroidChromebook`
- `MainActivity_isAndroidTrial`
- `MainActivity_isBrazeEnabled`
- `MainActivity_isEduMode`
- `MainActivity_isPreview`
- `MainActivity_isPublishBuild`
- `MainActivity_isTestInfrastructureDisabled`

### Input devices / controllers

- `input_JellyBeanDeviceManager_onInputDeviceAddedNative`
- `input_JellyBeanDeviceManager_onInputDeviceChangedNative`
- `input_JellyBeanDeviceManager_onInputDeviceRemovedNative`
- `input_JellyBeanDeviceManager_setControllerDetailsNative`
- `input_JellyBeanDeviceManager_setDoubleTriggersSupportedNative`
- `input_JellyBeanDeviceManager_setFoundDualsenseControllerNative`
- `input_JellyBeanDeviceManager_setFoundPlaystationControllerNative`
- `input_JellyBeanDeviceManager_setFoundXboxControllerNative`

### Store callbacks

- `store_NativeStoreListener_onPurchaseCanceled`
- `store_NativeStoreListener_onPurchaseFailed`
- `store_NativeStoreListener_onPurchasePending`
- `store_NativeStoreListener_onPurchasePlatformStoreFailed`
- `store_NativeStoreListener_onPurchaseSuccessful`
- `store_NativeStoreListener_onQueryProductsFail`
- `store_NativeStoreListener_onQueryProductsSuccess`
- `store_NativeStoreListener_onQueryPurchasesFail`
- `store_NativeStoreListener_onQueryPurchasesSuccess`
- `store_NativeStoreListener_onStoreInitialized`
- `store_NativeStoreListener_setStoreAvailable`

### Device / OS notifications

- `AppExitInfoHelper_nativeSendApplicationExitInfo`
- `BatteryMonitor_nativeUpdateBatteryStatus`
- `BatteryMonitor_nativeUpdateBatteryThermalStatus`
- `CrashManager_nativeNotifyUncaughtException`
- `NetworkMonitor_nativeUpdateNetworkStatus`
- `NotificationListenerService_nativePushNotificationReceived`
- `ThermalMonitor_nativeUpdateLowPowerModeStatus`

### File picker, webview and world recovery

- `FilePickerManager_nativeDirectoryPickResult`
- `Webview_MinecraftWebview_nativeOnWebError`
- `Webview_MinecraftWebview_nativeSendToHost`
- `WorldRecovery_nativeComplete`
- `WorldRecovery_nativeError`
- `WorldRecovery_nativeUpdate`

## Required verification before mapping a method

For every export, the matching Java/Kotlin class from the **same exact APK**
must be inspected and recorded:

| Field | Required evidence |
|---|---|
| Declaring class | Exact DEX class descriptor |
| Method name | Exact Java/Kotlin method |
| JNI descriptor | Exact parameter and return descriptor |
| Static/instance | DEX access flags |
| Native registration | Export-name match or verified RegisterNatives data |
| Lifecycle | Call site / caller evidence |
| Confidence | Verified, partial, or unknown |

Do not infer a JNI prototype from the symbol name. Do not call an export with
guessed arguments. A JNI symbol name alone does not prove a safe invocation
contract, and exported functions may be callbacks rather than extension hooks.

## Next implementation gate

The next useful input is the matching APK/DEX metadata for the same build.
If that cannot be obtained, continue with a standalone ModPE compatibility
layer and mock JNI interfaces rather than attempting calls into unknown game
functions. The native patch gate stays disabled until identity, prototypes,
and lifecycle are independently verified.
