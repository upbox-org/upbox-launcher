#!/system/bin/sh
# Late-start service script for the upbox_recents KernelSU-Next module.
# Disables a leftover legacy fabricated overlay after boot when the static
# overlay is mounted. Appends outcomes to upbox-recents.log.

MODDIR=${0%/*}
LOG="$MODDIR/upbox-recents.log"
OVERLAY_APK=/product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk
LEGACY_OVERLAY=app.lawnchair.upbox:UpboxRecents

attempts=0
while [ "$(getprop sys.boot_completed 2>/dev/null)" != "1" ]; do
    attempts=$((attempts + 1))
    if [ "$attempts" -ge 180 ]; then
        echo "FAIL: service.sh timed out waiting for sys.boot_completed=1" >>"$LOG"
        exit 0
    fi
    sleep 2
done

if [ ! -f "$OVERLAY_APK" ]; then
    exit 0
fi

if cmd overlay list android 2>/dev/null | grep -Fq "[x] $LEGACY_OVERLAY"; then
    if cmd overlay disable app.lawnchair.upbox:UpboxRecents >>"$LOG" 2>&1; then
        echo "PASS: disabled legacy fabricated overlay $LEGACY_OVERLAY" >>"$LOG"
    else
        echo "FAIL: could not disable legacy fabricated overlay $LEGACY_OVERLAY" >>"$LOG"
    fi
fi
