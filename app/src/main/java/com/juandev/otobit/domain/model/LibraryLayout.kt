package com.juandev.otobit.domain.model

/** The library screens whose layout the user can choose. */
enum class LibrarySection { ARTISTS, ALBUMS, PLAYLISTS }

/** A list, or a grid of [columns] (kept while the list shows, so switching back restores it). */
data class LibraryLayout(val list: Boolean = false, val columns: Int = 2) {
    fun encode() = "${if (list) "LIST" else "GRID"}:$columns"

    companion object {
        val COLUMNS = 2..4

        /** Null or unreadable text gives [default]. */
        fun decode(text: String?, default: LibraryLayout = LibraryLayout()): LibraryLayout {
            val (kind, columns) = text?.split(':')?.takeIf { it.size == 2 } ?: return default
            if (kind != "LIST" && kind != "GRID") return default
            return LibraryLayout(kind == "LIST", columns.toIntOrNull()?.coerceIn(COLUMNS) ?: return default)
        }

        fun default(section: LibrarySection) = LibraryLayout(columns = if (section == LibrarySection.ARTISTS) 3 else 2)
    }
}

/** How artist pictures are cut in the artists screen. */
enum class ArtistShape(val label: String) {
    CIRCLE("Circle"), SQUARE("Square"), COOKIE("Cookie"), SCALLOP("Scallop"), CLOVER("Clover"),
    FLOWER("Flower"), SUNNY("Sunny"), BURST("Burst"), ARCH("Arch"), GEM("Gem"),
}

/** How the color scheme is built from the seed color (the Material palette styles). */
enum class ColorStyle(val label: String) {
    FAITHFUL("Faithful"), CONTENT("Content"), TONAL("Tonal spot"), VIBRANT("Vibrant"), EXPRESSIVE("Expressive"),
    RAINBOW("Rainbow"), FRUIT_SALAD("Fruit salad"), NEUTRAL("Neutral"), MONOCHROME("Monochrome"),
}
