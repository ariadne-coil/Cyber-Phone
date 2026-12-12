package android.support.v4.content

import android.content.Context

/**
 * The pattern lock of the app lock screen was built for the old support library and calls this one method of it.
 * That library itself is excluded in build.gradle.kts, because it conflicts with AndroidX.
 */
object ContextCompat {
    @JvmStatic
    fun getColor(context: Context, id: Int): Int = context.getColor(id)
}
