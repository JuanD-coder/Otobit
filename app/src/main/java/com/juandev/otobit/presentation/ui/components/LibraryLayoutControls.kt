package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.ArtistShape
import com.juandev.otobit.domain.model.LibraryLayout

/** Button of a library screen that picks between the list and a grid of 2 to 4 columns. */
@Composable
fun LibraryLayoutButton(layout: LibraryLayout, onChange: (LibraryLayout) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val check = painterResource(R.drawable.ic_chunky_check)
    val grid = painterResource(R.drawable.ic_chunky_grid)
    val list = painterResource(R.drawable.ic_chunky_list)
    Box(modifier) {
        ChunkyIconButton(onClick = { open = true }) { Icon(if (layout.list) list else grid, contentDescription = "Change layout") }
        OtobitMenu(expanded = open, onDismissRequest = { open = false }) {
            OtobitMenuItem("List", { open = false; onChange(layout.copy(list = true)) }, if (layout.list) check else list)
            LibraryLayout.COLUMNS.forEach { columns ->
                val selected = !layout.list && layout.columns == columns
                OtobitMenuItem("Grid of $columns", { open = false; onChange(LibraryLayout(false, columns)) }, if (selected) check else grid)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArtistShape.toShape(): Shape = when (this) {
    ArtistShape.CIRCLE -> CircleShape
    ArtistShape.SQUARE -> RoundedCornerShape(16)
    ArtistShape.COOKIE -> MaterialShapes.Cookie9Sided.toShape()
    ArtistShape.SCALLOP -> MaterialShapes.Cookie12Sided.toShape()
    ArtistShape.CLOVER -> MaterialShapes.Clover4Leaf.toShape()
    ArtistShape.FLOWER -> MaterialShapes.Flower.toShape()
    ArtistShape.SUNNY -> MaterialShapes.Sunny.toShape()
    ArtistShape.BURST -> MaterialShapes.SoftBurst.toShape()
    ArtistShape.ARCH -> MaterialShapes.Arch.toShape()
    ArtistShape.GEM -> MaterialShapes.Gem.toShape()
}
