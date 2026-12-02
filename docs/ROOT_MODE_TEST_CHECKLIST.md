# Root Mode Test Checklist (UNTESTED)

No rooted device/emulator was available during implementation. Verify on a rooted device before relying on this path.

## Prerequisites
- Rooted Android device/emulator (`su` works)
- `adb` connected, `adb shell su -c id` returns uid=0
- RePairipPlus CLI jar built/available
- Target app installed and run once so PairIP dump may exist

## CLI checks
1. `java -jar RePairipPlus-CLI.jar --root-check`
   - Expect: reports `su direct` and/or `adb shell su` YES.
2. `java -jar RePairipPlus-CLI.jar --root-pull <pkg> -o ./out`
   - Expect: pulls `pairip_dump.json` from `/data/data/<pkg>/...` or `/sdcard/MT2/<pkg>/...`
   - Confirm output file is valid JSON and has expected entry count.
3. Patch with pulled dump:
   - `java -jar RePairipPlus-CLI.jar -i target.apk --json out/<pkg>_pairip_dump.json`

## Runtime validation
- Confirm dump is complete (scan finished, not partial).
- For KeyImport/VM-encrypted apps (DiskWala): verify key-present run; VMRunner.decrypt dump instrumentation (`vm_dump/*.dec`) should capture decrypted bytecode when key is available.
- Install patched APK and check logcat for crashes (`VmDecryptor`, `VMRunner`, `StartupLauncher`, `UnsatisfiedLinkError`).

## Known limitations
- `--root-pull` only pulls existing dump files; it does not inject into a running process yet.
- Dynamic process injection / root logger injector is future work (per original RePairip dev plan).
- Non-root BlackBox path remains separate; keystore key cannot be extracted on non-root.
