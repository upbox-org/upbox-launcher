# upbox: SystemUI sends these Parcelables by class name, inside a Bundle or with
# writeParcelable. Android looks them up with Class.forName and reads the static CREATOR
# field, so R8 must not rename or remove either. scripts/check-r8-names.py checks the APK.
-keep class com.android.wm.shell.shared.split.SplitBounds { public static final ** CREATOR; }
-keep class com.android.wm.shell.shared.bubbles.BubbleBarUpdate { public static final ** CREATOR; }
-keep class com.android.wm.shell.shared.bubbles.BubbleInfo { public static final ** CREATOR; }
-keep class com.android.wm.shell.shared.bubbles.RemovedBubble { public static final ** CREATOR; }
-keep class com.android.wm.shell.shared.bubbles.BubbleBarLocation { public static final ** CREATOR; }
-keep class com.android.wm.shell.shared.bubbles.ParcelableFlyoutMessage { public static final ** CREATOR; }
