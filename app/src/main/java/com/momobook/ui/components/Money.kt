package com.momobook.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/** Currency of the amounts on screen: the selected wallet's, or the selected "All" currency. */
val LocalCurrency = staticCompositionLocalOf { "UGX" }

/** "UGX 1,500" in the screen's currency. [minor] is in minor units (×100). */
@Composable @ReadOnlyComposable
fun money(minor: Long): String = Fmt.money(minor, LocalCurrency.current)

/** A hidden amount in the screen's currency: "UGX ****". */
@Composable @ReadOnlyComposable
fun maskedMoney(): String = "${LocalCurrency.current} $MASK"
