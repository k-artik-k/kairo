package app.kairo.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight, bespoke editorial UI vector icons so Kairo stays tiny offline
 * without pulling in the multi-megabyte material-icons-extended artifact.
 */
object KairoIcons {
    val Today: ImageVector by lazy {
        strokeIcon("Today") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = false, 20f, 12f)
                moveTo(15f, 4f)
                lineTo(20f, 4f)
                lineTo(20f, 9f)
                moveTo(12f, 8.5f)
                lineTo(12f, 12f)
                lineTo(14.8f, 13.8f)
            }
        }
    }

    val Habits: ImageVector by lazy {
        strokeIcon("Habits") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6f); lineTo(10f, 6f); lineTo(10f, 10f); lineTo(4f, 10f); close()
                moveTo(14f, 6f); lineTo(20f, 6f); lineTo(20f, 10f); lineTo(14f, 10f); close()
                moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 18f); lineTo(4f, 18f); close()
                moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 18f); lineTo(14f, 18f); close()
            }
        }
    }

    val Insights: ImageVector by lazy {
        strokeIcon("Insights") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 19f); lineTo(5f, 13f)
                moveTo(10f, 19f); lineTo(10f, 8f)
                moveTo(15f, 19f); lineTo(15f, 11f)
                moveTo(20f, 19f); lineTo(20f, 5f)
            }
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("History") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 20f); lineTo(4f, 20f); close()
                moveTo(4f, 10f); lineTo(20f, 10f)
                moveTo(8f, 3.5f); lineTo(8f, 6f)
                moveTo(16f, 3.5f); lineTo(16f, 6f)
                moveTo(8.5f, 14.5f); lineTo(10.5f, 16.5f); lineTo(15.5f, 12.5f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 9f)
                arcTo(3f, 3f, 0f, true, false, 12f, 15f)
                arcTo(3f, 3f, 0f, true, false, 12f, 9f)
                moveTo(12f, 3.2f)
                lineTo(19.6f, 7.6f)
                lineTo(19.6f, 16.4f)
                lineTo(12f, 20.8f)
                lineTo(4.4f, 16.4f)
                lineTo(4.4f, 7.6f)
                close()
            }
        }
    }

    val Add: ImageVector by lazy {
        strokeIcon("Add") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
            }
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
            }
        }
    }

    val Undo: ImageVector by lazy {
        strokeIcon("Undo") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 14f); lineTo(4.5f, 9.5f); lineTo(9f, 5f)
                moveTo(5f, 9.5f); lineTo(14.5f, 9.5f)
                arcTo(5f, 5f, 0f, false, true, 14.5f, 19.5f)
                lineTo(11f, 19.5f)
            }
        }
    }

    val Widget: ImageVector by lazy {
        strokeIcon("Widget") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
                moveTo(8f, 10f); lineTo(13f, 10f)
                moveTo(8f, 14f); lineTo(11f, 14f)
                moveTo(15.5f, 11f); arcTo(1.5f, 1.5f, 0f, true, false, 15.5f, 14f); arcTo(1.5f, 1.5f, 0f, true, false, 15.5f, 11f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16.5f, 3.5f); lineTo(20.5f, 7.5f); lineTo(8.5f, 19.5f); lineTo(4.5f, 19.5f); lineTo(4.5f, 15.5f); close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 6.5f); lineTo(19.5f, 6.5f)
                moveTo(9f, 6.5f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 6.5f)
                moveTo(6.5f, 6.5f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 6.5f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(10.5f, 4.5f); arcTo(6f, 6f, 0f, true, false, 10.5f, 16.5f); arcTo(6f, 6f, 0f, true, false, 10.5f, 4.5f)
                moveTo(15f, 15f); lineTo(20f, 20f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        strokeIcon("ChevronLeft") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        strokeIcon("ArrowUp") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 14f); lineTo(12f, 9f); lineTo(17f, 14f)
            }
        }
    }

    val ArrowDown: ImageVector by lazy {
        strokeIcon("ArrowDown") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
            }
        }
    }

    val Pause: ImageVector by lazy {
        strokeIcon("Pause") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(9f, 6f); lineTo(9f, 18f)
                moveTo(15f, 6f); lineTo(15f, 18f)
            }
        }
    }

    val Play: ImageVector by lazy {
        strokeIcon("Play") {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(7.5f, 5.5f); lineTo(18.5f, 12f); lineTo(7.5f, 18.5f); close()
            }
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("Bell") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 15f); lineTo(6f, 10f); arcTo(6f, 6f, 0f, false, true, 18f, 10f); lineTo(18f, 15f)
                lineTo(20f, 17f); lineTo(4f, 17f); close()
                moveTo(10f, 17.5f); arcTo(2f, 2f, 0f, false, false, 14f, 17.5f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f); lineTo(19f, 6.5f); lineTo(19f, 12f)
                curveTo(19f, 16.2f, 15.8f, 19.3f, 12f, 20.5f)
                curveTo(8.2f, 19.3f, 5f, 16.2f, 5f, 12f); lineTo(5f, 6.5f); close()
            }
        }
    }

    val More: ImageVector by lazy {
        strokeIcon("More") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 5.2f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 7.8f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 5.2f)
                moveTo(12f, 10.7f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 13.3f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 10.7f)
                moveTo(12f, 16.2f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 18.8f); arcTo(1.3f, 1.3f, 0f, true, false, 12f, 16.2f)
            }
        }
    }

    val Snooze: ImageVector by lazy {
        strokeIcon("Snooze") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 5f)
                arcTo(7f, 7f, 0f, true, false, 12f, 19f)
                arcTo(7f, 7f, 0f, true, false, 12f, 5f)
                moveTo(12f, 8.5f); lineTo(12f, 12.2f); lineTo(14.8f, 13.8f)
                moveTo(5.5f, 4.5f); lineTo(3.5f, 6.5f)
                moveTo(18.5f, 4.5f); lineTo(20.5f, 6.5f)
            }
        }
    }

    private inline fun strokeIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()
}
