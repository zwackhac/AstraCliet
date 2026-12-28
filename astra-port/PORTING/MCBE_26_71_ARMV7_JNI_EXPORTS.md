# MCBE 26.71 ARMv7 JNI export inventory

## Provenance

Read-only inventory from the user-provided `astrafiles/arm/libminecraftpe.so`, reported as Minecraft Bedrock 26.71.

- SHA-256: `8ae412898c44671391e66e2648ee72d74ef398b7bcd60b219c281b9d83f739fd`
- ELF class: ELF32, little-endian
- Type: ET_DYN shared object
- Machine: EM_ARM
- Defined, non-zero-value exported JNI-style functions in `.dynsym`: **68**

## JNI export names

All names below are the suffix after `Java_com_mojang_minecraftpe_`.

- `AppExitInfoHelper_nativeSendApplicationExitInfo`
- `BatteryMonitor_nativeUpdateBatteryStatus`
- `BatteryMonitor_nativeUpdateBatteryThermalStatus`
- `CrashManager_nativeNotifyUncaughtException`
- `FilePickerManager_nativeDirectoryPickResult`
- `MainActivity_isAndroidAmazon`
- `MainActivity_isAndroidChromebook`
- `MainActivity_isAndroidTrial`
- `MainActivity_isBrazeEnabled`
- `MainActivity_isEduMode`
- `MainActivity_isPreview`
- `MainActivity_isPublishBuild`
- `MainActivity_isTestInfrastructureDisabled`
- `MainActivity_nativeBackPressed`
- `MainActivity_nativeBackSpacePressed`
- `MainActivity_nativeClearAButtonState`
- `MainActivity_nativeDeviceCorrelation`
- `MainActivity_nativeGetDeviceId`
- `MainActivity_nativeKeyHandler`
- `MainActivity_nativeLoginData`
- `MainActivity_nativeOnDestroy`
- `MainActivity_nativeOnPickFileCanceled`
- `MainActivity_nativeOnPickFileSuccess`
- `MainActivity_nativeOnPickImageCanceled`
- `MainActivity_nativeOnPickImageSuccess`
- `MainActivity_nativeProcessIntentUriQuery`
- `MainActivity_nativeResize`
- `MainActivity_nativeReturnKeyPressed`
- `MainActivity_nativeRunNativeCallbackOnUiThread`
- `MainActivity_nativeSetHeadphonesConnected`
- `MainActivity_nativeSetIntegrityToken`
- `MainActivity_nativeSetIntegrityTokenErrorMessage`
- `MainActivity_nativeSetTextboxText`
- `MainActivity_nativeShiftKeyPressed`
- `MainActivity_nativeShutdown`
- `MainActivity_nativeStopThis`
- `MainActivity_nativeStoragePermissionRequestResult`
- `MainActivity_nativeSuspend`
- `MainActivity_nativeSuspendGameplayUpdates`
- `MainActivity_nativeWaitCrashManagementSetupComplete`
- `MainActivity_onSoftKeyboardClosed`
- `NetworkMonitor_nativeUpdateNetworkStatus`
- `NotificationListenerService_nativePushNotificationReceived`
- `ThermalMonitor_nativeUpdateLowPowerModeStatus`
- `Webview_MinecraftWebview_nativeOnWebError`
- `Webview_MinecraftWebview_nativeSendToHost`
- `WorldRecovery_nativeComplete`
- `WorldRecovery_nativeError`
- `WorldRecovery_nativeUpdate`
- `input_JellyBeanDeviceManager_onInputDeviceAddedNative`
- `input_JellyBeanDeviceManager_onInputDeviceChangedNative`
- `input_JellyBeanDeviceManager_onInputDeviceRemovedNative`
- `input_JellyBeanDeviceManager_setControllerDetailsNative`
- `input_JellyBeanDeviceManager_setDoubleTriggersSupportedNative`
- `input_JellyBeanDeviceManager_setFoundDualsenseControllerNative`
- `input_JellyBeanDeviceManager_setFoundPlaystationControllerNative`
- `input_JellyBeanDeviceManager_setFoundXboxControllerNative`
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

## Interpretation

These are JNI bridge symbol names, not confirmed gameplay hook points. This inventory does not establish function prototypes, object layouts, safe hook semantics, or runtime addresses. ELF `st_value` values must not be treated as file offsets. Any future integration must verify the matching Java declarations, load segments, ARM/Thumb state, relocations, and exact installed build.

No binary was modified. The runtime patch gate remains disabled. The next safe step is matching these names to Java declarations from the same package and documenting the signatures and lifecycle responsibilities.
