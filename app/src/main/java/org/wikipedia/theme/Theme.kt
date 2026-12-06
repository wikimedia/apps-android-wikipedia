package org.wikipedia.theme

import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import org.wikipedia.R
import org.wikipedia.model.EnumCode

enum class Theme(val marshallingId: Int, val tag: String, @field:StyleRes @get:StyleRes
@param:StyleRes val resourceId: Int, @field:StringRes @get:StringRes @param:StringRes val nameId: Int) : EnumCode {

    LIGHT(0, "light", 0, R.string.color_theme_light),
    DARK(1, "dark", R.style.ThemeDark, R.string.color_theme_dark),
    BLACK(2, "black", R.style.ThemeBlack, R.string.color_theme_black),
    SEPIA(3, "sepia", R.style.ThemeSepia, R.string.color_theme_sepia),
    SOLARIZED_LIGHT(4, "solarized-light", R.style.ThemeSolarizedLight, R.string.color_theme_solarized_light),
    SOLARIZED_DARK(5, "solarized-dark", R.style.ThemeSolarizedDark, R.string.color_theme_solarized_dark);

    override fun code(): Int {
        return marshallingId
    }

    val isDefault: Boolean
        get() = this == fallback

    val isDark: Boolean
        get() = this == DARK || this == BLACK || this == SOLARIZED_DARK

    val pageLibraryTag: String
        get() = when (this) {
            SOLARIZED_LIGHT -> LIGHT.tag
            SOLARIZED_DARK -> DARK.tag
            else -> tag
        }

    companion object {
        val fallback: Theme
            get() = LIGHT

        fun ofMarshallingId(id: Int): Theme? {
            return entries.find { it.marshallingId == id }
        }
    }
}
