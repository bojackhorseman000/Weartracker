# WearTracker — Wear OS
Native Android Views watch module. Standalone local data; no automatic phone synchronization. Android 11+ (API 30). Same application ID and signing certificate as phone, separately packaged for watch hardware.
Build: `gradle :wear:assembleDebug`. CI artifact: WearTracker-Watch-APK.
Install over wireless debugging: `adb pair WATCH_IP:PAIR_PORT`, `adb connect WATCH_IP:DEBUG_PORT`, `adb install -r wear-debug.apk`. Pair and debug ports differ; use values displayed on watch.
The running timer persists timestamps. On reopening, overdue focus sessions are closed at their deadline; no guaranteed background alarm or automatic next session. JSON export uses the system file picker if available. Phone import replaces its dataset, not merges it; do not import over existing phone data without backing it up.

2.5: daily timeline with gap rows, manual/future entries and editing/deletion, local favorites, phone-defined goals, optional foreground sync every 30 seconds. No background synchronization, no notification reminder yet. Category/focus configuration remains separate except phone category metadata. Test both apps on real devices before relying on synchronization; export backups first.
