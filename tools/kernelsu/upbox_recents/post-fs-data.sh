#!/system/bin/sh
# Binds QuickSwitchOverlay.apk under /product/overlay without Magic Mount.
# The bind mount is not registered in Magic Mount-rs' try_umount list, so it
# stays visible in every app process, even with "Umount modules" enabled.
#
# On the first boot after a module install it also deletes the stale
# PackageManager cache entries, so Android reads the new APK manifests.
#
# Kill switch: if /data/local/tmp/upbox-recents-off exists, skip the overlay.

MODDIR=${0%/*}
# shellcheck source=/dev/null
. "$MODDIR/status.sh"
LOG="$MODDIR/upbox-recents.log"
APK="$MODDIR/QuickSwitchOverlay.apk"
TARGET=/product/overlay
STAGE=/dev/upbox_recents_ov

exec >"$LOG" 2>&1
echo "start $(date)"

# Before the kill switch: the priv-app copy stays mounted without the overlay.
upbox_refresh_package_cache

if [ -e "$UPBOX_KILL_SWITCH" ] || [ -L "$UPBOX_KILL_SWITCH" ]; then
    echo "SKIP: kill switch $UPBOX_KILL_SWITCH present"
    upbox_set_description "$UPBOX_STATUS_SKIP"
    exit 0
fi

if [ ! -f "$APK" ]; then
    echo "FAIL: $APK missing"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi

if [ ! -d "$TARGET" ]; then
    echo "FAIL: $TARGET missing"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi

if [ -e "$TARGET/QuickSwitchOverlay" ]; then
    echo "SKIP: $TARGET/QuickSwitchOverlay already exists"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi

# On Android 16 and iodeOS the target context is u:object_r:system_file:s0.
# shellcheck disable=SC2012 # Toybox ls -Z provides the SELinux context on Android.
CTX=$(ls -Zd "$TARGET" 2>/dev/null | cut -d ' ' -f 1)
echo "context $TARGET: $CTX"
if [ -z "$CTX" ]; then
    echo "FAIL: no SELinux context for $TARGET"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi

mkdir -p "$STAGE"
if ! mount -t tmpfs -o mode=0755 tmpfs "$STAGE"; then
    echo "FAIL: tmpfs mount at $STAGE"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi

if ! cp -a "$TARGET"/. "$STAGE"/; then
    echo "FAIL: copy $TARGET to $STAGE"
    umount "$STAGE"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi

# Preserve the SELinux context of existing overlay entries.
for f in "$TARGET"/*; do
    [ -e "$f" ] || continue
    # shellcheck disable=SC2012 # Toybox ls -Z provides the SELinux context on Android.
    FCTX=$(ls -Zd "$f" 2>/dev/null | cut -d ' ' -f 1)
    if [ -n "$FCTX" ]; then
        chcon -R "$FCTX" "$STAGE/${f##*/}"
    fi
done
chown 0:0 "$STAGE"
chmod 0755 "$STAGE"
chcon "$CTX" "$STAGE"

mkdir "$STAGE/QuickSwitchOverlay"
if ! cp "$APK" "$STAGE/QuickSwitchOverlay/QuickSwitchOverlay.apk"; then
    echo "FAIL: copy $APK"
    umount "$STAGE"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi
chown -R 0:0 "$STAGE/QuickSwitchOverlay"
chmod 0755 "$STAGE/QuickSwitchOverlay"
chmod 0644 "$STAGE/QuickSwitchOverlay/QuickSwitchOverlay.apk"
chcon -R "$CTX" "$STAGE/QuickSwitchOverlay"

if ! mount -o bind "$STAGE" "$TARGET"; then
    echo "FAIL: bind mount $STAGE to $TARGET"
    umount "$STAGE"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
    exit 0
fi

if [ -f "$TARGET/QuickSwitchOverlay/QuickSwitchOverlay.apk" ]; then
    echo "PASS: overlay mounted"
    ls -lZ "$TARGET/QuickSwitchOverlay"
    # service.sh refreshes the full OK/WARN/ERR description after boot.
else
    echo "FAIL: apk not visible after mount"
    upbox_set_description "$UPBOX_STATUS_ERR_MOUNT"
fi
