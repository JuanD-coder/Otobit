package com.juandev.otobit.presentation.ui.components

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape

/** Scalloped "cookie" shape for small artworks, as in Metrolist (Material 3 Expressive Cookie9Sided). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberCookieShape(): Shape = MaterialShapes.Cookie9Sided.toShape()
