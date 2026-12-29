package io.github.semuyi.hyperkit.hook

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent

/** Request a separate freeform task while retaining the original notification's destination. */
internal fun freeformOptions(loader: ClassLoader, context: Context, target: String): ActivityOptions {
    val vendor = runCatching {
        loader.loadClass("android.util.MiuiMultiWindowUtils")
            .getMethod("getActivityOptions", Context::class.java, String::class.java, Boolean::class.java, Boolean::class.java)
            .invoke(null, context, target, true, false) as? ActivityOptions
    }.getOrNull()
    val options = vendor ?: ActivityOptions.makeBasic()
    ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.java).invoke(options, 5)
    try {
        ActivityOptions::class.java.getMethod("setPendingIntentLaunchFlags", Int::class.java)
            .invoke(options, Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
    } catch (_: ReflectiveOperationException) {
        // A ROM without this optional method still has the freeform window mode.
    }
    return options
}
