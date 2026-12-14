package com.kmab.upstream.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object UpstreamIcons {
    private val cache = mutableMapOf<String, ImageVector>()

    fun byName(name: String): ImageVector = cache.getOrPut(name) { buildIcon(name) }

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private val strokeBrush = SolidColor(Color.Black)

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float = 2f,
        pathData: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ) {
        path(
            fill = null,
            stroke = strokeBrush,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathData,
        )
    }

    private fun ImageVector.Builder.fillPath(
        pathData: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ) {
        path(
            fill = strokeBrush,
            pathFillType = PathFillType.NonZero,
            pathBuilder = pathData,
        )
    }

    private fun buildIcon(name: String): ImageVector = when (name) {
        "water" -> icon(name) {
            strokePath {
                moveTo(3f, 9f); curveTo(5.5f, 7f, 8.5f, 7f, 11f, 9f); curveTo(13.5f, 11f, 16.5f, 11f, 21f, 9f)
                moveTo(3f, 15f); curveTo(5.5f, 13f, 8.5f, 13f, 11f, 15f); curveTo(13.5f, 17f, 16.5f, 17f, 21f, 15f)
            }
        }
        "notifications", "notifications_active" -> icon(name) {
            strokePath {
                moveTo(6f, 16f); horizontalLineTo(18f); lineTo(16.8f, 14f); verticalLineTo(10f)
                curveTo(16.8f, 7.2f, 14.8f, 5.2f, 12f, 5.2f); curveTo(9.2f, 5.2f, 7.2f, 7.2f, 7.2f, 10f); verticalLineTo(14f); close()
                moveTo(10f, 19f); curveTo(10.5f, 20.2f, 13.5f, 20.2f, 14f, 19f)
                if (name == "notifications_active") {
                    moveTo(4f, 8.5f); curveTo(3.3f, 9.8f, 3.3f, 11.5f, 4f, 12.8f)
                    moveTo(20f, 8.5f); curveTo(20.7f, 9.8f, 20.7f, 11.5f, 20f, 12.8f)
                }
            }
        }
        "history" -> icon(name) {
            strokePath {
                moveTo(4f, 12f); curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f); curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f)
                curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f); curveTo(9.2f, 20f, 6.7f, 18.5f, 5.3f, 16.3f)
                moveTo(4f, 7.5f); verticalLineTo(12f); horizontalLineTo(8.5f)
                moveTo(12f, 8f); verticalLineTo(12.2f); lineTo(14.8f, 14f)
            }
        }
        "sensors" -> icon(name) {
            strokePath {
                moveTo(7.8f, 16.2f); curveTo(5.4f, 13.8f, 5.4f, 10.2f, 7.8f, 7.8f)
                moveTo(16.2f, 7.8f); curveTo(18.6f, 10.2f, 18.6f, 13.8f, 16.2f, 16.2f)
                moveTo(5f, 19f); curveTo(1.5f, 15.2f, 1.5f, 8.8f, 5f, 5f)
                moveTo(19f, 5f); curveTo(22.5f, 8.8f, 22.5f, 15.2f, 19f, 19f)
            }
            fillPath {
                moveTo(12f, 10f); curveTo(13.1f, 10f, 14f, 10.9f, 14f, 12f); curveTo(14f, 13.1f, 13.1f, 14f, 12f, 14f)
                curveTo(10.9f, 14f, 10f, 13.1f, 10f, 12f); curveTo(10f, 10.9f, 10.9f, 10f, 12f, 10f); close()
            }
        }
        "add" -> icon(name) {
            strokePath {
                moveTo(12f, 5f); verticalLineTo(19f)
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
        "remove" -> icon(name) {
            strokePath {
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
        "check" -> icon(name) {
            strokePath {
                moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
            }
        }
        "close" -> icon(name) {
            strokePath {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
        "expand_more" -> icon(name) {
            strokePath { moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f) }
        }
        "expand_less" -> icon(name) {
            strokePath { moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f) }
        }
        "chevron_right" -> icon(name) {
            strokePath { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }
        }
        "arrow_back" -> icon(name) {
            strokePath {
                moveTo(19f, 12f); horizontalLineTo(5f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }
        "verified" -> icon(name) {
            strokePath {
                moveTo(12f, 3f); lineTo(19f, 6f); verticalLineTo(11.5f)
                curveTo(19f, 16f, 16f, 19.3f, 12f, 21f)
                curveTo(8f, 19.3f, 5f, 16f, 5f, 11.5f); verticalLineTo(6f); close()
                moveTo(9f, 12f); lineTo(11f, 14f); lineTo(15.5f, 9.5f)
            }
        }
        "error" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(12f, 8f); verticalLineTo(12.5f)
                moveTo(12f, 15.8f); verticalLineTo(16.2f)
            }
        }
        "battery_saver" -> icon(name) {
            strokePath {
                moveTo(8f, 6f); horizontalLineTo(16f); verticalLineTo(20f); horizontalLineTo(8f); close()
                moveTo(10f, 4f); horizontalLineTo(14f)
                moveTo(12f, 10f); verticalLineTo(16f)
                moveTo(9f, 13f); horizontalLineTo(15f)
            }
        }
        "replay" -> icon(name) {
            strokePath {
                moveTo(12f, 6f); curveTo(15.6f, 6f, 18.5f, 8.9f, 18.5f, 12.5f)
                curveTo(18.5f, 16.1f, 15.6f, 19f, 12f, 19f); curveTo(8.4f, 19f, 5.5f, 16.1f, 5.5f, 12.5f)
                moveTo(12f, 3.5f); lineTo(9f, 6f); lineTo(12f, 8.5f)
            }
        }
        "timer_off" -> icon(name) {
            strokePath {
                moveTo(12f, 5.5f); curveTo(15.6f, 5.5f, 18.5f, 8.4f, 18.5f, 12f)
                curveTo(18.5f, 15.6f, 15.6f, 18.5f, 12f, 18.5f); curveTo(8.4f, 18.5f, 5.5f, 15.6f, 5.5f, 12f)
                curveTo(5.5f, 8.4f, 8.4f, 5.5f, 12f, 5.5f); close()
                moveTo(10f, 3f); horizontalLineTo(14f)
                moveTo(5f, 5f); lineTo(19f, 19f)
            }
        }
        "info" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(12f, 11f); verticalLineTo(16f)
                moveTo(12f, 8f); verticalLineTo(8.3f)
            }
        }
        "more_vert" -> icon(name) {
            fillPath {
                for (cy in listOf(6f, 12f, 18f)) {
                    moveTo(12f, cy - 1.6f); curveTo(12.9f, cy - 1.6f, 13.6f, cy - 0.9f, 13.6f, cy)
                    curveTo(13.6f, cy + 0.9f, 12.9f, cy + 1.6f, 12f, cy + 1.6f)
                    curveTo(11.1f, cy + 1.6f, 10.4f, cy + 0.9f, 10.4f, cy)
                    curveTo(10.4f, cy - 0.9f, 11.1f, cy - 1.6f, 12f, cy - 1.6f); close()
                }
            }
        }
        "check_circle" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(8.5f, 12.3f); lineTo(10.8f, 14.6f); lineTo(15.6f, 9.5f)
            }
        }
        "cancel" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(9f, 9f); lineTo(15f, 15f)
                moveTo(15f, 9f); lineTo(9f, 15f)
            }
        }
        "pause_circle" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(10f, 9f); verticalLineTo(15f)
                moveTo(14f, 9f); verticalLineTo(15f)
            }
        }
        "skip_next" -> icon(name) {
            strokePath {
                moveTo(6f, 7f); lineTo(13f, 12f); lineTo(6f, 17f); close()
                moveTo(17f, 7f); verticalLineTo(17f)
            }
        }
        "send" -> icon(name) {
            strokePath {
                moveTo(4f, 12f); lineTo(20f, 4.5f); lineTo(14.5f, 19.5f); lineTo(11f, 13.5f); close()
                moveTo(11f, 13.5f); lineTo(20f, 4.5f)
            }
        }
        "block" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(6.3f, 6.3f); lineTo(17.7f, 17.7f)
            }
        }
        "schedule", "alarm" -> icon(name) {
            strokePath {
                moveTo(12f, 4f); curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f)
                curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f); curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f)
                curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f); close()
                moveTo(12f, 8f); verticalLineTo(12.2f); lineTo(15f, 14f)
                if (name == "alarm") {
                    moveTo(5f, 4f); lineTo(3f, 6f)
                    moveTo(19f, 4f); lineTo(21f, 6f)
                }
            }
        }
        "timelapse" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(12f, 7.5f); verticalLineTo(12f); lineTo(15.2f, 15.2f)
            }
        }
        "pill", "medication" -> icon(name) {
            strokePath {
                moveTo(6.3f, 13.5f); lineTo(13.5f, 6.3f)
                curveTo(15.1f, 4.7f, 17.7f, 4.7f, 19.3f, 6.3f)
                curveTo(20.9f, 7.9f, 20.9f, 10.5f, 19.3f, 12.1f)
                lineTo(12.1f, 19.3f)
                curveTo(10.5f, 20.9f, 7.9f, 20.9f, 6.3f, 19.3f)
                curveTo(4.7f, 17.7f, 4.7f, 15.1f, 6.3f, 13.5f); close()
                moveTo(9.8f, 10f); lineTo(15.4f, 15.6f)
            }
        }
        "water_drop" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f)
                curveTo(12f, 3.5f, 18f, 10.2f, 18f, 14.5f)
                curveTo(18f, 17.8f, 15.3f, 20.5f, 12f, 20.5f)
                curveTo(8.7f, 20.5f, 6f, 17.8f, 6f, 14.5f)
                curveTo(6f, 10.2f, 12f, 3.5f, 12f, 3.5f); close()
            }
        }
        "fitness_center" -> icon(name) {
            strokePath {
                moveTo(7f, 12f); horizontalLineTo(17f)
                moveTo(5.5f, 8f); verticalLineTo(16f)
                moveTo(18.5f, 8f); verticalLineTo(16f)
                moveTo(3f, 10f); verticalLineTo(14f)
                moveTo(21f, 10f); verticalLineTo(14f)
            }
        }
        "directions_run" -> icon(name) {
            strokePath {
                moveTo(13.5f, 5.5f); curveTo(14.3f, 5.5f, 15f, 4.8f, 15f, 4f); curveTo(15f, 3.2f, 14.3f, 2.5f, 13.5f, 2.5f)
                curveTo(12.7f, 2.5f, 12f, 3.2f, 12f, 4f); curveTo(12f, 4.8f, 12.7f, 5.5f, 13.5f, 5.5f); close()
                moveTo(8f, 10f); lineTo(12.5f, 8.5f); lineTo(16.5f, 11f)
                moveTo(12f, 9f); lineTo(10.5f, 14f); lineTo(7f, 19f)
                moveTo(10.5f, 14f); lineTo(14.5f, 16f); lineTo(15.5f, 20.5f)
            }
        }
        "self_improvement" -> icon(name) {
            strokePath {
                moveTo(12f, 6f); curveTo(13f, 6f, 13.8f, 5.2f, 13.8f, 4.2f); curveTo(13.8f, 3.2f, 13f, 2.5f, 12f, 2.5f)
                curveTo(11f, 2.5f, 10.2f, 3.2f, 10.2f, 4.2f); curveTo(10.2f, 5.2f, 11f, 6f, 12f, 6f); close()
                moveTo(6f, 14f); curveTo(8.5f, 11f, 15.5f, 11f, 18f, 14f)
                moveTo(5f, 19f); curveTo(8.5f, 16.5f, 15.5f, 16.5f, 19f, 19f)
                moveTo(12f, 9f); verticalLineTo(16f)
            }
        }
        "bolt" -> icon(name) {
            strokePath {
                moveTo(13f, 3f); lineTo(6f, 13f); horizontalLineTo(12f); lineTo(11f, 21f); lineTo(18f, 11f); horizontalLineTo(12f); close()
            }
        }
        "smart_toy" -> icon(name) {
            strokePath {
                moveTo(5f, 9f); horizontalLineTo(19f); verticalLineTo(18f); horizontalLineTo(5f); close()
                moveTo(12f, 4f); verticalLineTo(9f)
                moveTo(9f, 13f); horizontalLineTo(9.1f)
                moveTo(15f, 13f); horizontalLineTo(15.1f)
                moveTo(9f, 16f); horizontalLineTo(15f)
            }
        }
        "battery_charging_full" -> icon(name) {
            strokePath {
                moveTo(8f, 6f); horizontalLineTo(16f); verticalLineTo(20f); horizontalLineTo(8f); close()
                moveTo(10f, 4f); horizontalLineTo(14f)
                moveTo(12.5f, 9f); lineTo(10.5f, 13f); horizontalLineTo(13.5f); lineTo(11.5f, 17f)
            }
        }
        "bedtime" -> icon(name) {
            strokePath {
                moveTo(16.5f, 16.5f); curveTo(12.5f, 16.5f, 9.5f, 13.5f, 9.5f, 9.5f)
                curveTo(9.5f, 7.6f, 10.2f, 5.9f, 11.4f, 4.6f)
                curveTo(7.4f, 5.1f, 4.5f, 8.5f, 4.5f, 12.6f)
                curveTo(4.5f, 17f, 8.1f, 20.5f, 12.5f, 20.5f)
                curveTo(15.9f, 20.5f, 18.8f, 18.3f, 19.8f, 15.2f)
                curveTo(18.8f, 16f, 17.7f, 16.5f, 16.5f, 16.5f); close()
            }
        }
        "potted_plant" -> icon(name) {
            strokePath {
                moveTo(7f, 14f); horizontalLineTo(17f); lineTo(15.5f, 20f); horizontalLineTo(8.5f); close()
                moveTo(12f, 14f); verticalLineTo(7f)
                moveTo(12f, 10f); curveTo(9f, 10f, 7f, 8f, 7f, 5.5f); curveTo(9.5f, 5.5f, 11.5f, 7.5f, 12f, 10f)
                moveTo(12f, 9f); curveTo(14.5f, 9f, 16.5f, 7f, 16.5f, 4.5f); curveTo(14f, 4.5f, 12.5f, 6.5f, 12f, 9f)
            }
        }
        "computer" -> icon(name) {
            strokePath {
                moveTo(4f, 5f); horizontalLineTo(20f); verticalLineTo(15f); horizontalLineTo(4f); close()
                moveTo(2f, 18.5f); horizontalLineTo(22f)
            }
        }
        "event" -> icon(name) {
            strokePath {
                moveTo(4f, 6f); horizontalLineTo(20f); verticalLineTo(20f); horizontalLineTo(4f); close()
                moveTo(4f, 10f); horizontalLineTo(20f)
                moveTo(8f, 4f); verticalLineTo(7f)
                moveTo(16f, 4f); verticalLineTo(7f)
            }
        }
        "check_box" -> icon(name) {
            strokePath {
                moveTo(4.5f, 4.5f); horizontalLineTo(19.5f); verticalLineTo(19.5f); horizontalLineTo(4.5f); close()
                moveTo(8f, 12.3f); lineTo(10.8f, 15f); lineTo(16f, 9.2f)
            }
        }
        "add_circle" -> icon(name) {
            strokePath {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(12f, 8.5f); verticalLineTo(15.5f)
                moveTo(8.5f, 12f); horizontalLineTo(15.5f)
            }
        }
        "edit" -> icon(name) {
            strokePath {
                moveTo(4f, 20f); lineTo(5f, 15.5f); lineTo(16.5f, 4f); lineTo(20f, 7.5f); lineTo(8.5f, 19f); close()
                moveTo(14f, 6.5f); lineTo(17.5f, 10f)
            }
        }
        "settings" -> icon(name) {
            strokePath {
                moveTo(12f, 8.5f); curveTo(13.9f, 8.5f, 15.5f, 10.1f, 15.5f, 12f)
                curveTo(15.5f, 13.9f, 13.9f, 15.5f, 12f, 15.5f); curveTo(10.1f, 15.5f, 8.5f, 13.9f, 8.5f, 12f)
                curveTo(8.5f, 10.1f, 10.1f, 8.5f, 12f, 8.5f); close()
                moveTo(12f, 3.5f); verticalLineTo(5.5f)
                moveTo(12f, 18.5f); verticalLineTo(20.5f)
                moveTo(3.5f, 12f); horizontalLineTo(5.5f)
                moveTo(18.5f, 12f); horizontalLineTo(20.5f)
                moveTo(6f, 6f); lineTo(7.5f, 7.5f)
                moveTo(16.5f, 16.5f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(16.5f, 7.5f)
                moveTo(7.5f, 16.5f); lineTo(6f, 18f)
            }
        }
        else -> icon(name) {
            strokePath {
                moveTo(12f, 4f); curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f)
                curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f); curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f)
                curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f); close()
            }
        }
    }
}
