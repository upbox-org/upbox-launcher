package app.upbox.recents

import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.view.RemoteAnimationTarget
import android.window.TransitionInfo

import app.upbox.recents.model.RecentsAndroidVersionPolicy
import app.upbox.recents.model.RecentsAnimationStartParcel
import com.android.wm.shell.recents.IRecentsAnimationController
import com.android.wm.shell.recents.IRecentsAnimationRunner

/** Android-only bridge for the two IRecentsAnimationRunner.onAnimationStart parcel layouts. */
object RecentsAnimationStartCompat {
    data class Args(
        val controller: IRecentsAnimationController,
        val apps: Array<RemoteAnimationTarget>?,
        val wallpapers: Array<RemoteAnimationTarget>?,
        val homeContentInsets: Rect?,
        val minimizedHomeBounds: Rect?,
        val extras: Bundle?,
        val transitionInfo: TransitionInfo?,
    )

    @JvmStatic
    fun isAndroid16InitialOnDevice(): Boolean = RecentsAndroidVersionPolicy.isAndroid16Initial(
        sdkInt = Build.VERSION.SDK_INT,
        sdkIntFull = sdkIntFull(),
        sdkFullProperty = sdkFullProperty(),
        fingerprint = Build.FINGERPRINT,
    )

    @JvmStatic
    fun usesCompactLayoutOnDevice(): Boolean {
        val sdkInt = Build.VERSION.SDK_INT
        if (sdkInt < 36) return false
        return RecentsAnimationStartParcel.usesCompactLayout(
            sdkInt,
            sdkIntFull(),
            sdkFullProperty(),
        )
    }

    private fun sdkIntFull(): Int = try {
        Build.VERSION.SDK_INT_FULL
    } catch (_: Throwable) {
        0
    }

    @JvmStatic
    fun parse(data: Parcel, compactLayout: Boolean): Args {
        val start = data.dataPosition()
        var firstError: RuntimeException? = null
        for (layout in RecentsAnimationStartParcel.layoutAttempts(compactLayout)) {
            try {
                data.setDataPosition(start)
                data.enforceInterface(IRecentsAnimationRunner.DESCRIPTOR)
                val controller = IRecentsAnimationController.Stub.asInterface(
                    data.readStrongBinder(),
                )
                val apps = data.createTypedArray(RemoteAnimationTarget.CREATOR)
                val wallpapers = data.createTypedArray(RemoteAnimationTarget.CREATOR)
                val homeContentInsets = data.readTypedObject(Rect.CREATOR)
                val minimizedHomeBounds = if (layout.hasMinimizedHomeBounds) {
                    data.readTypedObject(Rect.CREATOR)
                } else {
                    null
                }
                val extras = data.readTypedObject(Bundle.CREATOR)
                val transitionInfo = data.readTypedObject(TransitionInfo.CREATOR)
                data.enforceNoDataAvail()
                return Args(
                    controller,
                    apps,
                    wallpapers,
                    homeContentInsets,
                    minimizedHomeBounds,
                    extras,
                    transitionInfo,
                )
            } catch (e: RuntimeException) {
                if (firstError == null) firstError = e
            }
        }
        throw firstError ?: IllegalStateException("Unable to parse onAnimationStart")
    }

    private fun sdkFullProperty(): String = try {
        Class.forName("android.os.SystemProperties")
            .getDeclaredMethod("get", String::class.java)
            .invoke(null, "ro.build.version.sdk_full") as String
    } catch (_: Throwable) {
        ""
    }
}
