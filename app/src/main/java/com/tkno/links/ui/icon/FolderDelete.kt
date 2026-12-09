package com.tkno.links.ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private var _folderDelete: ImageVector? = null

@Suppress("CheckReturnValue")
val FolderDeleteIcon: ImageVector
    get() {
        if (_folderDelete != null) {
            return _folderDelete!!
        }
        _folderDelete =
            ImageVector.Builder(
                name = "folder_delete",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            )
            .apply {
                path(
                    fill = SolidColor(Color.Black),
                    fillAlpha = 1f,
                    stroke = null,
                    strokeAlpha = 1f,
                    strokeLineWidth = 1f,
                    strokeLineCap = StrokeCap.Butt,
                    strokeLineJoin = StrokeJoin.Bevel,
                    strokeLineMiter = 1f,
                    pathFillType = PathFillType.Companion.NonZero,
                ) {
                    moveTo(14.5f, 17f)
                    horizontalLineToRelative(2f)
                    quadToRelative(0.63f, 0f, 1.06f, -0.44f)
                    reflectiveQuadTo(18f, 15.5f)
                    verticalLineToRelative(-4f)
                    horizontalLineToRelative(1f)
                    verticalLineTo(10f)
                    horizontalLineTo(16.5f)
                    verticalLineTo(9f)
                    horizontalLineToRelative(-2f)
                    verticalLineToRelative(1f)
                    horizontalLineTo(12f)
                    verticalLineToRelative(1.5f)
                    horizontalLineToRelative(1f)
                    verticalLineToRelative(4f)
                    quadToRelative(0f, 0.63f, 0.44f, 1.06f)
                    reflectiveQuadTo(14.5f, 17f)
                    close()
                    moveToRelative(0f, -5.5f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(4f)
                    horizontalLineToRelative(-2f)
                    verticalLineToRelative(-4f)
                    close()
                    moveTo(4f, 20f)
                    quadTo(3.18f, 20f, 2.59f, 19.41f)
                    reflectiveQuadTo(2f, 18f)
                    verticalLineTo(6f)
                    quadTo(2f, 5.18f, 2.59f, 4.59f)
                    reflectiveQuadTo(4f, 4f)
                    horizontalLineToRelative(6f)
                    lineToRelative(2f, 2f)
                    horizontalLineToRelative(8f)
                    quadToRelative(0.83f, 0f, 1.41f, 0.59f)
                    quadTo(22f, 7.18f, 22f, 8f)
                    verticalLineTo(18f)
                    quadToRelative(0f, 0.82f, -0.59f, 1.41f)
                    reflectiveQuadTo(20f, 20f)
                    horizontalLineTo(4f)
                    close()
                    moveTo(4f, 18f)
                    horizontalLineTo(20f)
                    verticalLineTo(8f)
                    horizontalLineTo(11.18f)
                    lineToRelative(-2f, -2f)
                    horizontalLineTo(4f)
                    verticalLineTo(18f)
                    close()
                    moveToRelative(0f, 0f)
                    verticalLineTo(6f)
                    verticalLineTo(8f)
                    verticalLineTo(18f)
                    close()
                }
            }
            .build()
        return _folderDelete!!
    }
