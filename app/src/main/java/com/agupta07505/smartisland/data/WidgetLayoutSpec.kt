/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.data

enum class WidgetWidth { Full, Half }
enum class WidgetHeight { Compact, Standard, Tall, ExtraTall }

data class WidgetLayoutSpec(
    val width: WidgetWidth = WidgetWidth.Full,
    val height: WidgetHeight = WidgetHeight.Standard
) {
    fun encode(): String = "${width.name}_${height.name}"

    companion object {
        val Default = WidgetLayoutSpec()
        fun decode(value: String?): WidgetLayoutSpec {
            val parts = value?.split('_').orEmpty()
            return WidgetLayoutSpec(
                width = parts.getOrNull(0)?.let { runCatching { WidgetWidth.valueOf(it) }.getOrNull() }
                    ?: WidgetWidth.Full,
                height = parts.getOrNull(1)?.let { runCatching { WidgetHeight.valueOf(it) }.getOrNull() }
                    ?: WidgetHeight.Standard
            )
        }
    }
}
