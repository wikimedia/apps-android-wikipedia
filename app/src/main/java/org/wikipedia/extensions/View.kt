package org.wikipedia.extensions

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.drawable.toDrawable
import androidx.core.text.layoutDirection
import androidx.core.view.children
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.wikipedia.util.L10nUtil
import java.util.Locale
import kotlin.coroutines.CoroutineContext

fun View.coroutineScope(coroutineContext: CoroutineContext = Dispatchers.Main): CoroutineScope {
    return (context as? AppCompatActivity)?.lifecycleScope ?: findViewTreeLifecycleOwner()?.lifecycleScope ?: CoroutineScope(coroutineContext)
}

fun View.setTextDirectionByLang(lang: String) {
    textDirection = if (L10nUtil.isLangRTL(lang)) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
}

fun View.setLayoutDirectionByLang(lang: String) {
    layoutDirection = Locale(lang).layoutDirection
}

fun View.ensureSoftwareBitmaps() {
    when (this) {
        is ViewGroup -> {
            children.forEach {
                it.ensureSoftwareBitmaps()
            }
        }
        is ImageView -> {
            val drawable = drawable
            if (drawable is BitmapDrawable) {
                val bmp = drawable.bitmap
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp?.config == Bitmap.Config.HARDWARE) {
                    val softwareCopy = bmp.copy(Bitmap.Config.ARGB_8888, false)
                    setImageDrawable(softwareCopy.toDrawable(resources))
                }
            }
        }
    }
}

val View.hostActivity: ComponentActivity?
    get() = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<ComponentActivity>()
        .firstOrNull()
