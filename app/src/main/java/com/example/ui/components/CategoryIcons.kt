package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.graphics.vector.ImageVector
import java.util.Locale

object CategoryIcons {
    fun forCategory(category: String): ImageVector {
        val norm = category.lowercase(Locale.US)
        return when {
            norm.contains("food") || norm.contains("dining") || norm.contains("restaurant") || norm.contains("cafe") -> Icons.Default.Fastfood
            norm.contains("grocery") || norm.contains("supermarket") -> Icons.Default.ShoppingCart
            norm.contains("shopping") || norm.contains("fashion") || norm.contains("electronics") -> Icons.Default.ShoppingBag
            norm.contains("travel") || norm.contains("flight") || norm.contains("hotel") || norm.contains("cab") -> Icons.Default.Flight
            norm.contains("bill") || norm.contains("utility") || norm.contains("electric") || norm.contains("recharge") -> Icons.AutoMirrored.Filled.ReceiptLong
            norm.contains("transfer") || norm.contains("self") -> Icons.Default.SwapHoriz
            norm.contains("store") || norm.contains("retail") -> Icons.Default.Storefront
            else -> Icons.Default.Receipt
        }
    }
}
