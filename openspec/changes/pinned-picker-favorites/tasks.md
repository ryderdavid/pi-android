## 1. Stores & unit tests

- [x] 1.1 Create `PinnedModelsStore.kt` with SharedPreferences persistence and pure helpers (`modelPinKey`, `togglePinnedModelKey`, `encodePinnedModelKeys`, `decodePinnedModelKeys`, `resolvePinnedModels`)
- [x] 1.2 Create `PinnedFoldersStore.kt` with SharedPreferences persistence and pure helpers (`localFolderPinKey`, `togglePinnedFolderKey`, `encodePinnedFolderKeys`, `decodePinnedFolderKeys`, `resolvePinnedFolders`, `welcomeQuickFolders`)
- [x] 1.3 Add JVM unit tests in `PinnedModelsStoreTest.kt` and `PinnedFoldersStoreTest.kt`

## 2. Model pickers

- [x] 2.1 Add Pinned section and one-tap pin toggle buttons to `ModelPickerSheet` in `ChatSheets.kt`
- [x] 2.2 Add Pinned section and one-tap pin toggle buttons to `ModelPickerSheet` in `ModelsSheets.kt` and `ModelRow` in `ModelsKit.kt`

## 3. Project folder pickers

- [x] 3.1 Add Pinned section and one-tap pin toggle buttons to `StudioTargetDialog` in `StudioTarget.kt`
- [x] 3.2 Surface pinned folders first in `StudioWelcomeFolder` quick-switch chips in `StudioMode.kt`
- [x] 3.3 Share `PinnedFoldersStore` in `StudioMoveSheet` (`StudioMove.kt`) and `RepositoryPicker` (`StudioHandoffSheet.kt`)
- [x] 3.4 Add Pinned section and one-tap pin toggle buttons to `WorkspaceRootSheet` in `ProjectSheets.kt`

## 4. Generative UI comparison footer fix

- [x] 4.1 Fix `GenComparisonBlock` footer layout in `GenComparison.kt` so `Recommended` + citations sit in a wrapping `FlowRow` above a full-width `note`
- [x] 4.2 Update `GenCitations` in `GenBlockChrome.kt` to use `FlowRow` and guard `GenBriefBlock` footer in `GenBrief.kt`

## 5. Verification

- [x] 5.1 Run static guards (`check-nested-comments.py`, `check-android-apis.sh`, `check-i18n.mjs`, `check-startup-perf.mjs`) and JVM unit tests (`./gradlew :protocol:test :app:testDebugUnitTest`)
- [x] 5.2 Build debug APK (`-Ppi.targetSdk=36`) and verify visually on the Galaxy A35 test phone
