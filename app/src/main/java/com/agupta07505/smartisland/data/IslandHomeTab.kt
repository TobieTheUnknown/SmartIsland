/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.data

enum class IslandHomeTab(val id: String, val label: String) {
    Home("home", "Apps / Notifications"),
    Media("media", "Media"),
    Widgets("widgets", "Widgets");

    companion object {
        val defaultOrder = entries.map { it.id }
        fun fromId(id: String): IslandHomeTab? = entries.firstOrNull { it.id == id }

        fun visibleOrder(order: List<String>, mediaEnabled: Boolean): List<IslandHomeTab> =
            order.mapNotNull(::fromId)
                .filter { mediaEnabled || it != Media }
    }
}
