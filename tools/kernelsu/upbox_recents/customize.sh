#!/system/bin/sh
# KernelSU-Next / Magisk module customize script for upbox_recents.
# Runs during explicit module installation before the next boot.

if ! command -v ui_print >/dev/null 2>&1; then
    ui_print() { printf '%s\n' "$*"; }
fi

KILL_SWITCH=/data/local/tmp/upbox-recents-off
QUICKSWITCH_MODULE=/data/adb/modules/quickswitch
PACKAGE=app.lawnchair.upbox

if [ -e "$KILL_SWITCH" ] || [ -L "$KILL_SWITCH" ]; then
    if rm -f "$KILL_SWITCH"; then
        ui_print "- Cleared stale kill switch $KILL_SWITCH during module install"
        ui_print "  The static overlay will mount on the next boot."
        ui_print "  Creating $KILL_SWITCH after install still works as a rescue kill switch."
    else
        ui_print "! WARNING: failed to remove stale kill switch $KILL_SWITCH"
        ui_print "  Remove it manually before rebooting or the overlay will stay disabled."
    fi
fi

if [ -e "$QUICKSWITCH_MODULE" ]; then
    ui_print "! WARNING: legacy QuickSwitch module directory $QUICKSWITCH_MODULE exists."
    ui_print "  Remove the quickswitch module (enabled or disabled), for example:"
    ui_print "    su -c 'ksud module uninstall quickswitch'"
fi

PM_PATH=$(pm path "$PACKAGE" 2>/dev/null || true)
if printf '%s\n' "$PM_PATH" | grep -Fq '/data/app/'; then
    ui_print "! WARNING: $PACKAGE resolves to /data/app/ (UPDATED_SYSTEM_APP shadow)."
    ui_print "  A user install currently shadows /system_ext/priv-app/Wobblechair/Wobblechair.apk."
    ui_print "  This installer will not uninstall it automatically because that can lose app data."
    ui_print "  Back up Wobblechair first, then run:"
    ui_print "    su -c 'pm uninstall-system-updates $PACKAGE'"
    ui_print "  Reboot after removing the system update shadow."
fi

chmod 0755 "$MODPATH/action.sh" || ui_print "! WARNING: failed to chmod 0755 $MODPATH/action.sh"
chmod 0755 "$MODPATH/post-fs-data.sh" || ui_print "! WARNING: failed to chmod 0755 $MODPATH/post-fs-data.sh"
chmod 0755 "$MODPATH/service.sh" || ui_print "! WARNING: failed to chmod 0755 $MODPATH/service.sh"
chmod 0644 "$MODPATH/status.sh" || ui_print "! WARNING: failed to chmod 0644 $MODPATH/status.sh"

ui_print "- upbox_recents install checks complete"
