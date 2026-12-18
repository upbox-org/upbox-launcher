#!/system/bin/sh
# On-demand, non-destructive status check for the upbox_recents module.
# KernelSU Next runs this script when the module's Action button is tapped.
# It prints the current device state and refreshes module.prop description=.

MODDIR=${0%/*}
# shellcheck source=/dev/null
. "$MODDIR/status.sh"

upbox_probe_status
upbox_print_status
