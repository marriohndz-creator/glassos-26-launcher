package com.glassos.launcher.system

import android.content.ComponentName
import android.content.Intent
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Parcelable

/**
 * Lets the system animate a closing app into its icon when the user swipes home.
 *
 * With gesture navigation the system launcher owns that animation. For third-party launchers it sends the
 * HOME intent with this contract (AOSP Launcher3, GestureNavContract) and flies the real app window to
 * whatever position we answer. Nothing is faked on our side; without an answer the default close plays.
 *
 * Skipped on Android 11-12L, where a system bug can leave the icon floating over the launcher.
 */
class HomeReturnContract private constructor(
    val packageName: String,
    private val callback: Message
) {
    fun answer(iconPosition: RectF, onArrived: () -> Unit) {
        val finish = Message.obtain().apply {
            replyTo = Messenger(Handler(Looper.getMainLooper()) {
                onArrived()
                true
            })
        }
        val reply = Message.obtain().apply {
            copyFrom(this@HomeReturnContract.callback)
            data = Bundle().apply {
                putParcelable(EXTRA_ICON_POSITION, iconPosition)
                putParcelable(EXTRA_ON_FINISH, finish)
            }
        }
        runCatching { callback.replyTo.send(reply) }
    }

    companion object {
        private const val EXTRA_CONTRACT = "gesture_nav_contract_v1"
        private const val EXTRA_ICON_POSITION = "gesture_nav_contract_icon_position"
        private const val EXTRA_ON_FINISH = "gesture_nav_contract_finish_callback"
        private const val EXTRA_REMOTE_CALLBACK = "android.intent.extra.REMOTE_CALLBACK"

        fun from(intent: Intent): HomeReturnContract? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
            return runCatching {
                val extras = intent.getBundleExtra(EXTRA_CONTRACT) ?: return null
                intent.removeExtra(EXTRA_CONTRACT)
                val component = extras.parcelable<ComponentName>(Intent.EXTRA_COMPONENT_NAME) ?: return null
                val callback = extras.parcelable<Message>(EXTRA_REMOTE_CALLBACK) ?: return null
                if (callback.replyTo == null) return null
                HomeReturnContract(component.packageName, callback)
            }.getOrNull()
        }

        @Suppress("DEPRECATION")
        private fun <T : Parcelable> Bundle.parcelable(key: String): T? = getParcelable(key)
    }
}

/** Bridge between the activity, which receives the intent, and the screen, which knows where icons are. */
class HomeReturnTargets {
    var resolve: ((packageName: String) -> RectF?)? = null
    var onArrived: (() -> Unit)? = null

    /** True while the system is flying an app into one of our icons. */
    var isFlying = false
        private set

    fun handle(intent: Intent) {
        isFlying = false
        val contract = HomeReturnContract.from(intent) ?: return
        val target = resolve?.invoke(contract.packageName) ?: return
        isFlying = true
        contract.answer(target) {
            isFlying = false
            onArrived?.invoke()
        }
    }
}
