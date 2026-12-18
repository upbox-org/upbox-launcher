#!/system/bin/sh
# Shared POSIX sh helpers for the upbox_recents KernelSU-Next module.
# Sourced by post-fs-data.sh, service.sh and action.sh.

UPBOX_PACKAGE=app.lawnchair.upbox
UPBOX_OVERLAY_APK=/product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk
UPBOX_KILL_SWITCH=/data/local/tmp/upbox-recents-off
UPBOX_STATIC_OVERLAY=xyz.paphonb.quickswitch.overlay
UPBOX_LEGACY_OVERLAY=app.lawnchair.upbox:UpboxRecents
UPBOX_TIS_COMPONENT=$UPBOX_PACKAGE/com.android.quickstep.TouchInteractionService

UPBOX_STATUS_OK='[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted'
UPBOX_STATUS_WARN='[WARN] Active, shadowed by /data/app update (backup + pm uninstall-system-updates)'
UPBOX_STATUS_SKIP='[SKIP] Kill switch /data/local/tmp/upbox-recents-off present'
UPBOX_STATUS_ERR_MOUNT='[ERR] Overlay mount failed'
UPBOX_STATUS_ERR_PERMISSION='[ERR] MANAGE_ACTIVITY_TASKS not granted'

# Probe result globals, populated by upbox_probe_status.
upbox_status_kill_switch=0
upbox_status_overlay=0
upbox_status_static_active=0
upbox_status_legacy_active=0
upbox_status_granted=0
upbox_status_shadow=0
upbox_status_updated_system_app=0
upbox_status_pm_path=
upbox_status_code_path=unknown
upbox_status_tis_running=0
upbox_status_is_default_home=unknown
upbox_status_home_overview_same=unknown

# Atomically replace description= in $MODDIR/module.prop while preserving every
# other key. Writes a temp file in the same directory and renames it over the
# original only after the complete file has been written.
upbox_set_description() {
    upbox_desc=$1
    if [ -z "${MODDIR:-}" ]; then
        return 1
    fi
    upbox_prop=$MODDIR/module.prop
    if [ ! -f "$upbox_prop" ]; then
        return 1
    fi
    upbox_tmp=$upbox_prop.tmp.$$
    upbox_found=0
    {
        while IFS= read -r upbox_line || [ -n "$upbox_line" ]; do
            case "$upbox_line" in
                description=*)
                    printf 'description=%s\n' "$upbox_desc"
                    upbox_found=1
                    ;;
                *)
                    printf '%s\n' "$upbox_line"
                    ;;
            esac
        done <"$upbox_prop"
        if [ "$upbox_found" -eq 0 ]; then
            printf 'description=%s\n' "$upbox_desc"
        fi
    } >"$upbox_tmp" || {
        rm -f "$upbox_tmp"
        return 1
    }
    chmod 0644 "$upbox_tmp" 2>/dev/null || true
    if ! mv -f "$upbox_tmp" "$upbox_prop"; then
        rm -f "$upbox_tmp"
        return 1
    fi
}

# Probe the device without changing package, permission or overlay state.
upbox_probe_status() {
    if [ -e "$UPBOX_KILL_SWITCH" ] || [ -L "$UPBOX_KILL_SWITCH" ]; then
        upbox_status_kill_switch=1
    else
        upbox_status_kill_switch=0
    fi

    if [ -f "$UPBOX_OVERLAY_APK" ]; then
        upbox_status_overlay=1
    else
        upbox_status_overlay=0
    fi

    upbox_overlay_list=$(cmd overlay list android 2>/dev/null || true)
    if printf '%s\n' "$upbox_overlay_list" | grep -Fq "[x] $UPBOX_STATIC_OVERLAY"; then
        upbox_status_static_active=1
    else
        upbox_status_static_active=0
    fi
    if printf '%s\n' "$upbox_overlay_list" | grep -Fq "[x] $UPBOX_LEGACY_OVERLAY"; then
        upbox_status_legacy_active=1
    else
        upbox_status_legacy_active=0
    fi

    upbox_package_dump=$(dumpsys package "$UPBOX_PACKAGE" 2>/dev/null || true)
    upbox_status_granted=0
    if printf '%s\n' "$upbox_package_dump" |
        grep -F 'MANAGE_ACTIVITY_TASKS: granted=true' >/dev/null 2>&1 &&
        ! printf '%s\n' "$upbox_package_dump" |
            grep -F 'MANAGE_ACTIVITY_TASKS: granted=false' >/dev/null 2>&1; then
        upbox_status_granted=1
    fi

    upbox_status_code_path=unknown
    upbox_status_updated_system_app=0
    if printf '%s\n' "$upbox_package_dump" | grep -Fq 'UPDATED_SYSTEM_APP'; then
        upbox_status_updated_system_app=1
    fi
    if [ -n "$upbox_package_dump" ]; then
        while IFS= read -r upbox_line; do
            case "$upbox_line" in
                *codePath=*)
                    upbox_status_code_path=${upbox_line#*codePath=}
                    ;;
            esac
        done <<EOF
$upbox_package_dump
EOF
    fi

    upbox_status_pm_path=$(pm path "$UPBOX_PACKAGE" 2>/dev/null || true)
    upbox_status_shadow=0
    if printf '%s\n' "$upbox_status_pm_path" | grep -Fq '/data/app/'; then
        upbox_status_shadow=1
    fi

    upbox_status_is_default_home=unknown
    upbox_status_home_overview_same=unknown
    upbox_status_tis_running=0
    upbox_tis_dump=$(dumpsys activity service "$UPBOX_TIS_COMPONENT" 2>/dev/null || true)
    if [ -n "$upbox_tis_dump" ]; then
        while IFS= read -r upbox_line; do
            case "$upbox_line" in
                *isDefaultHome=*)
                    upbox_status_is_default_home=${upbox_line#*isDefaultHome=}
                    ;;
                *homeAndOverviewSame=*)
                    upbox_status_home_overview_same=${upbox_line#*homeAndOverviewSame=}
                    ;;
            esac
        done <<EOF
$upbox_tis_dump
EOF
    fi
    if [ "$upbox_status_is_default_home" != unknown ] ||
        [ "$upbox_status_home_overview_same" != unknown ]; then
        upbox_status_tis_running=1
    fi
}

upbox_status_tis_ready() {
    [ "$upbox_status_tis_running" -eq 1 ]
}

# Concise single-line status for module.prop description=.
upbox_status_text() {
    if [ "$upbox_status_kill_switch" -eq 1 ]; then
        printf '%s\n' "$UPBOX_STATUS_SKIP"
    elif [ "$upbox_status_overlay" -ne 1 ]; then
        printf '%s\n' "$UPBOX_STATUS_ERR_MOUNT"
    elif [ "$upbox_status_granted" -ne 1 ]; then
        printf '%s\n' "$UPBOX_STATUS_ERR_PERMISSION"
    elif [ "$upbox_status_shadow" -eq 1 ]; then
        printf '%s\n' "$UPBOX_STATUS_WARN"
    else
        printf '%s\n' "$UPBOX_STATUS_OK"
    fi
}

# Append the full probe result to upbox-recents.log and refresh module.prop.
upbox_log_status() {
    upbox_log=$1
    upbox_desc=$(upbox_status_text)
    {
        if [ "$upbox_status_overlay" -eq 1 ]; then
            printf 'PASS: overlay mounted at %s\n' "$UPBOX_OVERLAY_APK"
        else
            printf 'FAIL: overlay not mounted at %s\n' "$UPBOX_OVERLAY_APK"
        fi
        if [ "$upbox_status_static_active" -eq 1 ]; then
            printf 'PASS: static overlay active [x] %s\n' "$UPBOX_STATIC_OVERLAY"
        else
            printf 'FAIL: static overlay not active [x] %s\n' "$UPBOX_STATIC_OVERLAY"
        fi
        if [ "$upbox_status_legacy_active" -eq 1 ]; then
            printf 'FAIL: legacy fabricated overlay still enabled [x] %s\n' "$UPBOX_LEGACY_OVERLAY"
        else
            printf 'PASS: legacy fabricated overlay disabled or absent\n'
        fi
        if [ "$upbox_status_granted" -eq 1 ]; then
            printf 'PASS: MANAGE_ACTIVITY_TASKS: granted=true\n'
        else
            printf 'FAIL: MANAGE_ACTIVITY_TASKS not granted\n'
        fi
        if [ "$upbox_status_shadow" -eq 1 ]; then
            printf 'WARN: pm path contains /data/app/ (UPDATED_SYSTEM_APP shadow)\n'
        else
            printf 'INFO: pm path: %s\n' "$upbox_status_pm_path"
        fi
        printf 'INFO: codePath=%s updated_system_app=%s\n' \
            "$upbox_status_code_path" "$upbox_status_updated_system_app"
        if [ "$upbox_status_tis_running" -eq 1 ]; then
            printf 'INFO: TouchInteractionService isDefaultHome=%s homeAndOverviewSame=%s\n' \
                "$upbox_status_is_default_home" "$upbox_status_home_overview_same"
        else
            printf 'WARN: TouchInteractionService dump unavailable (isDefaultHome/homeAndOverviewSame unknown)\n'
        fi
        if [ "$upbox_status_kill_switch" -eq 1 ]; then
            printf 'WARN: kill switch %s present\n' "$UPBOX_KILL_SWITCH"
        fi
        printf 'STATUS: %s\n' "$upbox_desc"
    } >>"$upbox_log"
    if ! upbox_set_description "$upbox_desc"; then
        printf 'WARN: could not update %s/module.prop description\n' "$MODDIR" >>"$upbox_log"
    fi
}

# Print the on-demand Action button report to stdout and refresh module.prop.
upbox_print_status() {
    upbox_desc=$(upbox_status_text)
    if upbox_set_description "$upbox_desc"; then
        upbox_description_result="updated"
    else
        upbox_description_result="FAILED to update"
    fi
    printf 'upbox_recents status\n'
    printf 'STATUS: %s\n' "$upbox_desc"
    if [ "$upbox_status_kill_switch" -eq 1 ]; then
        printf 'kill switch: PRESENT (%s)\n' "$UPBOX_KILL_SWITCH"
    else
        printf 'kill switch: absent\n'
    fi
    if [ "$upbox_status_overlay" -eq 1 ]; then
        printf 'overlay mount: PASS (%s)\n' "$UPBOX_OVERLAY_APK"
    else
        printf 'overlay mount: FAIL (%s missing)\n' "$UPBOX_OVERLAY_APK"
    fi
    if [ "$upbox_status_static_active" -eq 1 ]; then
        printf 'static overlay: active ([x] %s)\n' "$UPBOX_STATIC_OVERLAY"
    else
        printf 'static overlay: NOT active (missing [x] %s)\n' "$UPBOX_STATIC_OVERLAY"
    fi
    if [ "$upbox_status_legacy_active" -eq 1 ]; then
        printf 'legacy overlay: ENABLED ([x] %s)\n' "$UPBOX_LEGACY_OVERLAY"
    else
        printf 'legacy overlay: disabled or absent\n'
    fi
    if [ "$upbox_status_granted" -eq 1 ]; then
        printf 'MANAGE_ACTIVITY_TASKS: granted=true\n'
    else
        printf 'MANAGE_ACTIVITY_TASKS: NOT granted\n'
    fi
    printf 'pm path:\n%s\n' "${upbox_status_pm_path:-<missing>}"
    if [ "$upbox_status_shadow" -eq 1 ]; then
        printf 'shadow: /data/app update shadows system_ext priv-app\n'
    else
        printf 'shadow: none\n'
    fi
    printf 'codePath: %s\n' "$upbox_status_code_path"
    if [ "$upbox_status_updated_system_app" -eq 1 ]; then
        printf 'UPDATED_SYSTEM_APP: present\n'
    else
        printf 'UPDATED_SYSTEM_APP: absent\n'
    fi
    if [ "$upbox_status_tis_running" -eq 1 ]; then
        printf 'TouchInteractionService: isDefaultHome=%s homeAndOverviewSame=%s\n' \
            "$upbox_status_is_default_home" "$upbox_status_home_overview_same"
    else
        printf 'TouchInteractionService: not running (isDefaultHome=unknown homeAndOverviewSame=unknown)\n'
    fi
    printf 'module.prop description: %s (%s)\n' "$upbox_desc" "$upbox_description_result"
}
