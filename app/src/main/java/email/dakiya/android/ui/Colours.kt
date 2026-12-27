package email.dakiya.android.ui

import email.dakiya.android.i18n.t

/**
 * The name of each colour Dakiya offers as a swatch (folders, tags, accounts, calendars, text and highlight), for
 * TalkBack. A colour not offered is said by its code. Named on each call, in the language now chosen. The same as the
 * web's (apps/web/src/lib/colours.ts).
 */
fun colourName(hex: String): String = when (hex.lowercase()) {
    // Folders, tags, accounts and calendars (FOLDER_COLORS and ACCOUNT_COLORS), and the shared calendars' own.
    "#e5604d" -> t("Red")
    "#e8894a", "#e8825a" -> t("Orange")
    "#d9a938", "#e0a040" -> t("Gold")
    "#a8b545" -> t("Olive")
    "#58b368", "#5fb760" -> t("Green")
    "#3fb7a0", "#3fb5a3" -> t("Teal")
    "#4bb4d1" -> t("Cyan")
    "#6fb1ff" -> t("Sky blue")
    "#6f8df7", "#4f9cf0" -> t("Blue")
    "#8f8df5" -> t("Periwinkle")
    "#b07fe8", "#b47ad8" -> t("Purple")
    "#d58fd0" -> t("Orchid")
    "#e57fa3", "#e2637f" -> t("Pink")
    "#b98a6a" -> t("Brown")
    "#8c98a8" -> t("Slate")
    "#c9ccd2" -> t("Silver")
    // Text colours while writing.
    "#d93025" -> t("Red")
    "#e8710a" -> t("Orange")
    "#b06000" -> t("Brown")
    "#188038" -> t("Green")
    "#129eaf" -> t("Teal")
    "#1a73e8" -> t("Blue")
    "#9334e6" -> t("Purple")
    "#c5221f" -> t("Dark red")
    "#5f6368" -> t("Grey")
    // Highlights while writing.
    "#fff475" -> t("Yellow")
    "#fbbc04" -> t("Amber")
    "#ccff90" -> t("Light green")
    "#a7ffeb" -> t("Mint")
    "#cbf0f8" -> t("Light cyan")
    "#aecbfa" -> t("Light blue")
    "#d7aefb" -> t("Lavender")
    "#fdcfe8" -> t("Light pink")
    "#e8eaed" -> t("Light grey")
    else -> t("Colour {color}", "color" to hex)
}
