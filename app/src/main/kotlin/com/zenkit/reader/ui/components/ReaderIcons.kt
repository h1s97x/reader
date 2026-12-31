package com.zenkit.reader.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 套件不依赖 material-icons-extended，这里按统一线性风格自绘所需的少量矢量图标。 */
enum class ReaderIconKind(val vector: ImageVector) {
    Back(
        build("Back") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 11f)
                lineTo(7.83f, 11f)
                lineTo(13.42f, 5.41f)
                lineTo(12f, 4f)
                lineTo(4f, 12f)
                lineTo(12f, 20f)
                lineTo(13.41f, 18.59f)
                lineTo(7.83f, 13f)
                lineTo(19f, 13f)
                close()
            }
        },
    ),
    Plus(
        build("Plus") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 13f)
                lineTo(13f, 13f)
                lineTo(13f, 19f)
                lineTo(11f, 19f)
                lineTo(11f, 13f)
                lineTo(5f, 13f)
                lineTo(5f, 11f)
                lineTo(11f, 11f)
                lineTo(11f, 5f)
                lineTo(13f, 5f)
                lineTo(13f, 11f)
                lineTo(19f, 11f)
                close()
            }
        },
    ),
    Close(
        build("Close") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 6.41f)
                lineTo(17.59f, 5f)
                lineTo(12f, 10.59f)
                lineTo(6.41f, 5f)
                lineTo(5f, 6.41f)
                lineTo(10.59f, 12f)
                lineTo(5f, 17.59f)
                lineTo(6.41f, 19f)
                lineTo(12f, 13.41f)
                lineTo(17.59f, 19f)
                lineTo(19f, 17.59f)
                lineTo(13.41f, 12f)
                close()
            }
        },
    ),
    Trash(
        build("Trash") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 19f)
                curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f)
                lineTo(16f, 21f)
                curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f)
                lineTo(18f, 7f)
                lineTo(6f, 7f)
                close()
                moveTo(19f, 4f)
                lineTo(15.5f, 4f)
                lineTo(14.5f, 3f)
                lineTo(9.5f, 3f)
                lineTo(8.5f, 4f)
                lineTo(5f, 4f)
                lineTo(5f, 6f)
                lineTo(19f, 6f)
                close()
            }
        },
    ),
    Sort(
        build("Sort") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4f, 6f)
                lineTo(20f, 6f)
                lineTo(20f, 8f)
                lineTo(4f, 8f)
                close()
                moveTo(4f, 11f)
                lineTo(15f, 11f)
                lineTo(15f, 13f)
                lineTo(4f, 13f)
                close()
                moveTo(4f, 16f)
                lineTo(10f, 16f)
                lineTo(10f, 18f)
                lineTo(4f, 18f)
                close()
            }
        },
    ),
    Settings(
        build("Settings") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 6f)
                lineTo(7f, 6f)
                lineTo(7f, 4.5f)
                lineTo(11f, 4.5f)
                lineTo(11f, 6f)
                lineTo(21f, 6f)
                lineTo(21f, 8f)
                lineTo(11f, 8f)
                lineTo(11f, 9.5f)
                lineTo(7f, 9.5f)
                lineTo(7f, 8f)
                lineTo(3f, 8f)
                close()
                moveTo(3f, 11f)
                lineTo(13f, 11f)
                lineTo(13f, 9.5f)
                lineTo(17f, 9.5f)
                lineTo(17f, 11f)
                lineTo(21f, 11f)
                lineTo(21f, 13f)
                lineTo(17f, 13f)
                lineTo(17f, 14.5f)
                lineTo(13f, 14.5f)
                lineTo(13f, 13f)
                lineTo(3f, 13f)
                close()
                moveTo(3f, 16f)
                lineTo(7f, 16f)
                lineTo(7f, 14.5f)
                lineTo(11f, 14.5f)
                lineTo(11f, 16f)
                lineTo(21f, 16f)
                lineTo(21f, 18f)
                lineTo(11f, 18f)
                lineTo(11f, 19.5f)
                lineTo(7f, 19.5f)
                lineTo(7f, 18f)
                lineTo(3f, 18f)
                close()
            }
        },
    ),
    Bookmark(
        build("Bookmark") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 3f)
                lineTo(7f, 3f)
                curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f)
                lineTo(5f, 21f)
                lineTo(12f, 17f)
                lineTo(19f, 21f)
                lineTo(19f, 5f)
                curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f)
                close()
            }
        },
    ),
    Toc(
        build("Toc") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 5f)
                lineTo(21f, 5f)
                lineTo(21f, 7f)
                lineTo(3f, 7f)
                close()
                moveTo(3f, 11f)
                lineTo(21f, 11f)
                lineTo(21f, 13f)
                lineTo(3f, 13f)
                close()
                moveTo(3f, 17f)
                lineTo(21f, 17f)
                lineTo(21f, 19f)
                lineTo(3f, 19f)
                close()
            }
        },
    ),
    Check(
        build("Check") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 16.17f)
                lineTo(4.83f, 12f)
                lineTo(3.41f, 13.41f)
                lineTo(9f, 19f)
                lineTo(21f, 7f)
                lineTo(19.59f, 5.59f)
                close()
            }
        },
    ),
    ChevronLeft(
        build("ChevronLeft") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.41f, 7.41f)
                lineTo(14f, 6f)
                lineTo(8f, 12f)
                lineTo(14f, 18f)
                lineTo(15.41f, 16.59f)
                lineTo(10.83f, 12f)
                close()
            }
        },
    ),
    ChevronRight(
        build("ChevronRight") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8.59f, 16.59f)
                lineTo(10f, 18f)
                lineTo(16f, 12f)
                lineTo(10f, 6f)
                lineTo(8.59f, 7.41f)
                lineTo(13.17f, 12f)
                close()
            }
        },
    ),
    Tune(
        build("Tune") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 5.5f)
                lineTo(10f, 5.5f)
                lineTo(10f, 4f)
                lineTo(14f, 4f)
                lineTo(14f, 5.5f)
                lineTo(21f, 5.5f)
                lineTo(21f, 8.5f)
                lineTo(14f, 8.5f)
                lineTo(14f, 10f)
                lineTo(10f, 10f)
                lineTo(10f, 8.5f)
                lineTo(3f, 8.5f)
                close()
                moveTo(3f, 15.5f)
                lineTo(8f, 15.5f)
                lineTo(8f, 14f)
                lineTo(12f, 14f)
                lineTo(12f, 15.5f)
                lineTo(21f, 15.5f)
                lineTo(21f, 18.5f)
                lineTo(12f, 18.5f)
                lineTo(12f, 20f)
                lineTo(8f, 20f)
                lineTo(8f, 18.5f)
                lineTo(3f, 18.5f)
                close()
            }
        },
    ),
    Book(
        build("Book") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18f, 2f)
                lineTo(6f, 2f)
                curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
                lineTo(4f, 20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
                lineTo(18f, 22f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                lineTo(20f, 4f)
                curveTo(20f, 2.9f, 19.1f, 2f, 18f, 2f)
                close()
                moveTo(18f, 20f)
                lineTo(6f, 20f)
                lineTo(6f, 18f)
                lineTo(18f, 18f)
                close()
            }
        },
    ),
    Search(
        build("Search") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.5f, 14f)
                lineTo(14.71f, 14f)
                lineTo(14.43f, 13.73f)
                curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
                curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
                curveTo(5.91f, 3f, 3f, 5.91f, 3f, 9.5f)
                curveTo(3f, 13.09f, 5.91f, 16f, 9.5f, 16f)
                curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
                lineTo(14f, 14.71f)
                lineTo(14f, 15.5f)
                lineTo(19f, 20.49f)
                lineTo(20.49f, 19f)
                close()
                moveTo(9.5f, 14f)
                curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
                curveTo(5f, 7.01f, 7.01f, 5f, 9.5f, 5f)
                curveTo(11.99f, 5f, 14f, 7.01f, 14f, 9.5f)
                curveTo(14f, 11.99f, 11.99f, 14f, 9.5f, 14f)
                close()
            }
        },
    ),
    Folder(
        build("Folder") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 4f)
                lineTo(4f, 4f)
                curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
                lineTo(2f, 18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
                lineTo(20f, 20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
                lineTo(22f, 8f)
                curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
                lineTo(12f, 6f)
                close()
            }
        },
    ),
    Edit(
        build("Edit") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 17.25f)
                lineTo(3f, 21f)
                lineTo(6.75f, 21f)
                lineTo(17.81f, 9.94f)
                lineTo(14.06f, 6.19f)
                close()
                moveTo(20.71f, 7.04f)
                curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
                lineTo(18.37f, 3.29f)
                curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
                lineTo(15.13f, 5.12f)
                lineTo(18.88f, 8.87f)
                close()
            }
        },
    ),
    Globe(
        build("Globe") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                fill = null,
            ) {
                moveTo(3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 3f, 12f)
                close()
                moveTo(12f, 3f)
                arcTo(4f, 9f, 0f, true, true, 12f, 21f)
                arcTo(4f, 9f, 0f, true, true, 12f, 3f)
                close()
                moveTo(3f, 12f)
                lineTo(21f, 12f)
            }
        },
    ),
    More(
        build("More") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 8f)
                curveTo(13.1f, 8f, 14f, 7.1f, 14f, 6f)
                curveTo(14f, 4.9f, 13.1f, 4f, 12f, 4f)
                curveTo(10.9f, 4f, 10f, 4.9f, 10f, 6f)
                curveTo(10f, 7.1f, 10.9f, 8f, 12f, 8f)
                close()
                moveTo(12f, 10f)
                curveTo(10.9f, 10f, 10f, 10.9f, 10f, 12f)
                curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f)
                curveTo(13.1f, 14f, 14f, 13.1f, 14f, 12f)
                curveTo(14f, 10.9f, 13.1f, 10f, 12f, 10f)
                close()
                moveTo(12f, 16f)
                curveTo(10.9f, 16f, 10f, 16.9f, 10f, 18f)
                curveTo(10f, 19.1f, 10.9f, 20f, 12f, 20f)
                curveTo(13.1f, 20f, 14f, 19.1f, 14f, 18f)
                curveTo(14f, 16.9f, 13.1f, 16f, 12f, 16f)
                close()
            }
        },
    ),
    ArrowRight(
        build("ArrowRight") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 4f)
                lineTo(10.59f, 5.41f)
                lineTo(16.17f, 11f)
                lineTo(4f, 11f)
                lineTo(4f, 13f)
                lineTo(16.17f, 13f)
                lineTo(10.59f, 18.59f)
                lineTo(12f, 20f)
                lineTo(20f, 12f)
                close()
            }
        },
    ),
    Layers(
        build("Layers") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.99f, 18.54f)
                lineTo(4.62f, 11.73f)
                lineTo(3f, 13.24f)
                lineTo(12f, 21.49f)
                lineTo(21f, 13.24f)
                lineTo(19.37f, 11.73f)
                close()
                moveTo(12f, 16.49f)
                lineTo(19.36f, 9.68f)
                lineTo(21f, 8.16f)
                lineTo(12f, 0f)
                lineTo(3f, 8.16f)
                lineTo(4.63f, 9.68f)
                close()
                moveTo(12f, 2.98f)
                lineTo(17.74f, 8.16f)
                lineTo(12f, 13.49f)
                lineTo(6.26f, 8.16f)
                close()
            }
        },
    ),
    Info(
        build("Info") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
                curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
                curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
                close()
                moveTo(12f, 20f)
                curveTo(7.59f, 20f, 4f, 16.41f, 4f, 12f)
                curveTo(4f, 7.59f, 7.59f, 4f, 12f, 4f)
                curveTo(16.41f, 4f, 20f, 7.59f, 20f, 12f)
                curveTo(20f, 16.41f, 16.41f, 20f, 12f, 20f)
                close()
                moveTo(11f, 7f)
                lineTo(13f, 7f)
                lineTo(13f, 9f)
                lineTo(11f, 9f)
                close()
                moveTo(11f, 11f)
                lineTo(13f, 11f)
                lineTo(13f, 17f)
                lineTo(11f, 17f)
                close()
            }
        },
    ),
    ChevronDown(
        build("ChevronDown") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7.41f, 8.59f)
                lineTo(12f, 13.17f)
                lineTo(16.59f, 8.59f)
                lineTo(18f, 10f)
                lineTo(12f, 16f)
                lineTo(6f, 10f)
                close()
            }
        },
    ),
    Download(
        build("Download") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 9f)
                lineTo(15f, 9f)
                lineTo(15f, 3f)
                lineTo(9f, 3f)
                lineTo(9f, 9f)
                lineTo(5f, 9f)
                lineTo(12f, 16f)
                close()
                moveTo(5f, 18f)
                lineTo(5f, 20f)
                lineTo(19f, 20f)
                lineTo(19f, 18f)
                close()
            }
        },
    ),
    Play(
        build("Play") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8f, 5f)
                lineTo(8f, 19f)
                lineTo(19f, 12f)
                close()
            }
        },
    ),
    Pause(
        build("Pause") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 19f)
                lineTo(10f, 19f)
                lineTo(10f, 5f)
                lineTo(6f, 5f)
                close()
                moveTo(14f, 5f)
                lineTo(14f, 19f)
                lineTo(18f, 19f)
                lineTo(18f, 5f)
                close()
            }
        },
    ),
    Stop(
        build("Stop") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 6f)
                lineTo(18f, 6f)
                lineTo(18f, 18f)
                lineTo(6f, 18f)
                close()
            }
        },
    ),
    Headphones(
        build("Headphones") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
                lineTo(3f, 19f)
                curveTo(3f, 20.66f, 4.34f, 22f, 6f, 22f)
                lineTo(9f, 22f)
                lineTo(9f, 14f)
                lineTo(5f, 14f)
                lineTo(5f, 12f)
                curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
                lineTo(19f, 14f)
                lineTo(15f, 14f)
                lineTo(15f, 22f)
                lineTo(18f, 22f)
                curveTo(19.66f, 22f, 21f, 20.66f, 21f, 19f)
                lineTo(21f, 12f)
                curveTo(21f, 7.03f, 16.97f, 3f, 12f, 3f)
                close()
            }
        },
    ),
}

private fun build(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = "Reader/$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

@Composable
fun ReaderIcon(
    kind: ReaderIconKind,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    size: Dp = 22.dp,
) {
    Icon(
        imageVector = kind.vector,
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}
