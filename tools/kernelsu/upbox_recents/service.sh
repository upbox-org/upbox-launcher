#!/system/bin/sh
# Late-start service script for the upbox_recents KernelSU-Next module.
# Disables a leftover legacy fabricated overlay after boot when the static
# overlay is mounted, probes the live device state, appends results to
# upbox-recents.log and refreshes module.prop description=. Compiles Wobblechair
# in the background once per module install.

MODDIR=${0%/*}
# shellcheck source=/dev/null
. "$MODDIR/status.sh"
LOG="$MODDIR/upbox-recents.log"

attempts=0
while [ "$(getprop sys.boot_completed 2>/dev/null)" != "1" ]; do
    attempts=$((attempts + 1))
    if [ "$attempts" -ge 180 ]; then
        echo "FAIL: service.sh timed out waiting for sys.boot_completed=1" >>"$LOG"
        exit 0
    fi
    sleep 2
done

echo "service start $(date)" >>"$LOG"

if [ -f "$UPBOX_OVERLAY_APK" ]; then
    if cmd overlay list android 2>/dev/null | grep -Fq "[x] $UPBOX_LEGACY_OVERLAY"; then
        if cmd overlay disable "$UPBOX_LEGACY_OVERLAY" >>"$LOG" 2>&1; then
            echo "PASS: disabled legacy fabricated overlay $UPBOX_LEGACY_OVERLAY" >>"$LOG"
        else
            echo "FAIL: could not disable legacy fabricated overlay $UPBOX_LEGACY_OVERLAY" >>"$LOG"
        fi
    else
        echo "INFO: legacy fabricated overlay $UPBOX_LEGACY_OVERLAY not enabled" >>"$LOG"
    fi
fi

upbox_probe_status
if ! upbox_status_tis_ready; then
    sleep 5
    upbox_probe_status
fi
upbox_log_status "$LOG"

upbox_compile_once >>"$LOG" 2>&1 &
