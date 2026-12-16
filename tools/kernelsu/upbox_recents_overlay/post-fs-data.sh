#!/system/bin/sh
# Bindet QuickSwitchOverlay.apk unter /product/overlay ein, ohne Magic Mount.
# Der Mount wird nicht in die try_umount-Liste eingetragen und ist damit
# in allen App-Prozessen sichtbar, auch bei "Umount modules".
#
# Kill-Switch: Existiert /data/local/tmp/upbox-recents-off, passiert nichts.

MODDIR=${0%/*}
LOG="$MODDIR/upbox-recents.log"
APK="$MODDIR/QuickSwitchOverlay.apk"
TARGET=/product/overlay
STAGE=/dev/upbox_recents_ov

exec >"$LOG" 2>&1
echo "start $(date)"

[ -f /data/local/tmp/upbox-recents-off ] && { echo "SKIP: kill switch"; exit 0; }
[ -f "$APK" ] || { echo "FAIL: $APK fehlt"; exit 0; }
[ -d "$TARGET" ] || { echo "FAIL: $TARGET fehlt"; exit 0; }
[ -e "$TARGET/QuickSwitchOverlay" ] && { echo "SKIP: $TARGET/QuickSwitchOverlay existiert bereits"; exit 0; }

set -- $(ls -Zd "$TARGET"); CTX=$1
echo "context $TARGET: $CTX"
[ -n "$CTX" ] || { echo "FAIL: kein SELinux-Kontext"; exit 0; }

mkdir -p "$STAGE"
mount -t tmpfs -o mode=0755 tmpfs "$STAGE" || { echo "FAIL: tmpfs"; exit 0; }

if ! cp -a "$TARGET"/. "$STAGE"/; then
    echo "FAIL: kopieren"; umount "$STAGE"; exit 0
fi

# SELinux-Kontexte der vorhandenen Eintraege uebernehmen
for f in "$TARGET"/*; do
    [ -e "$f" ] || continue
    set -- $(ls -Zd "$f")
    chcon -R "$1" "$STAGE/${f##*/}"
done
chown 0:0 "$STAGE"; chmod 0755 "$STAGE"; chcon "$CTX" "$STAGE"

mkdir "$STAGE/QuickSwitchOverlay"
cp "$APK" "$STAGE/QuickSwitchOverlay/QuickSwitchOverlay.apk"
chown -R 0:0 "$STAGE/QuickSwitchOverlay"
chmod 0755 "$STAGE/QuickSwitchOverlay"
chmod 0644 "$STAGE/QuickSwitchOverlay/QuickSwitchOverlay.apk"
chcon -R "$CTX" "$STAGE/QuickSwitchOverlay"

if ! mount -o bind "$STAGE" "$TARGET"; then
    echo "FAIL: bind mount"; umount "$STAGE"; exit 0
fi

if [ -f "$TARGET/QuickSwitchOverlay/QuickSwitchOverlay.apk" ]; then
    echo "PASS: overlay eingebunden"
    ls -lZ "$TARGET/QuickSwitchOverlay"
else
    echo "FAIL: apk nach mount nicht sichtbar"
fi
