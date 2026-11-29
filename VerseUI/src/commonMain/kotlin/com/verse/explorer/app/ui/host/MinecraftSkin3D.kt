package com.verse.explorer.app.ui.host

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Minecraft 皮肤 3D 预览：按原版模型比例把皮肤纹理贴到 6 个方块上，
 * 用正交投影 + 画家算法绘制，手指拖动可旋转（松手后缓慢自转）。
 *
 * 不依赖 OpenGL / SceneKit，两端共用；纹理按 64×64 布局取样，
 * 64×32 旧版皮肤左右肢体回退到右肢纹理。
 */
@Composable
fun MinecraftSkin3D(
    skin: ImageBitmap,
    modifier: Modifier = Modifier,
    autoRotate: Boolean = true
) {
    var yaw by remember { mutableStateOf(-28f) }
    var pitch by remember { mutableStateOf(12f) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(autoRotate) {
        while (autoRotate) {
            delay(16)
            if (!dragging) yaw += 0.45f
        }
    }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { dragging = true },
                onDragEnd = { dragging = false },
                onDragCancel = { dragging = false }
            ) { change, drag ->
                change.consume()
                yaw += drag.x * 0.45f
                pitch = (pitch - drag.y * 0.45f).coerceIn(-25f, 25f)
            }
        }
    ) {
        if (skin.width > 0 && skin.height > 0) {
            drawSkinFaces(skin, this, yaw, pitch)
        }
    }
}

private fun drawSkinFaces(
    skin: ImageBitmap,
    scope: androidx.compose.ui.graphics.drawscope.DrawScope,
    yaw: Float,
    pitch: Float
) {
    val legacy = skin.height < 64
    val faces = buildSkinFaces(legacy)
    val scale = min(scope.size.width / 28f, scope.size.height / 42f)
    val centerX = scope.size.width / 2f
    val centerY = scope.size.height / 2f

    val projected = ArrayList<ProjectedFace>(faces.size)
    for (face in faces) {
        val normal = rotate(face.normal, yaw, pitch)
        if (normal.z <= 0.02f) continue
        val p0 = rotate(face.origin, yaw, pitch)
        val p1 = rotate(add(face.origin, face.u), yaw, pitch)
        val p3 = rotate(add(face.origin, face.v), yaw, pitch)
        val s0 = Vec2(centerX + p0.x * scale, centerY - p0.y * scale)
        val s1 = Vec2(centerX + p1.x * scale, centerY - p1.y * scale)
        val s3 = Vec2(centerX + p3.x * scale, centerY - p3.y * scale)
        projected += ProjectedFace(
            face = face,
            depth = (p0.z + p1.z + p3.z) / 3f,
            origin = s0,
            edgeU = Vec2(s1.x - s0.x, s1.y - s0.y),
            edgeV = Vec2(s3.x - s0.x, s3.y - s0.y)
        )
    }
    projected.sortBy { it.depth }

    for (item in projected) {
        val face = item.face
        val matrix = Matrix(
            floatArrayOf(
                1f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0f, 0f, 0f, 1f
            )
        )
        matrix.set(0, 0, item.edgeU.x / face.srcW)
        matrix.set(1, 0, item.edgeU.y / face.srcW)
        matrix.set(0, 1, item.edgeV.x / face.srcH)
        matrix.set(1, 1, item.edgeV.y / face.srcH)
        matrix.set(0, 3, item.origin.x)
        matrix.set(1, 3, item.origin.y)

        scope.withTransform({ transform(matrix) }) {
            drawImage(
                image = skin,
                srcOffset = IntOffset(face.srcX, face.srcY),
                srcSize = IntSize(face.srcW, face.srcH),
                dstOffset = IntOffset(0, 0),
                dstSize = IntSize(face.srcW, face.srcH),
                filterQuality = FilterQuality.None
            )
        }
    }
}

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class Vec2(val x: Float, val y: Float)

/** 一个待绘制面：纹理区域 + 模型空间的三条边 + 外法线 */
private data class SkinFace(
    val srcX: Int,
    val srcY: Int,
    val srcW: Int,
    val srcH: Int,
    val origin: Vec3,
    val u: Vec3,
    val v: Vec3,
    val normal: Vec3
)

private data class ProjectedFace(
    val face: SkinFace,
    val depth: Float,
    val origin: Vec2,
    val edgeU: Vec2,
    val edgeV: Vec2
)

private fun add(a: Vec3, b: Vec3) = Vec3(a.x + b.x, a.y + b.y, a.z + b.z)

private fun rotate(p: Vec3, yawDeg: Float, pitchDeg: Float): Vec3 {
    val yaw = yawDeg * (PI / 180f).toFloat()
    val pitch = pitchDeg * (PI / 180f).toFloat()
    val cy = cos(yaw)
    val sy = sin(yaw)
    val cp = cos(pitch)
    val sp = sin(pitch)
    val x1 = p.x * cy + p.z * sy
    val z1 = -p.x * sy + p.z * cy
    val y2 = p.y * cp - z1 * sp
    val z2 = p.y * sp + z1 * cp
    return Vec3(x1, y2, z2)
}

private fun buildSkinFaces(legacy: Boolean): List<SkinFace> {
    val faces = ArrayList<SkinFace>(36)
    // 头部 8×8×8
    faces += cuboid(-4f, 24f, -4f, 8f, 8f, 8f, 0, 0)
    // 身体 8×12×4
    faces += cuboid(-4f, 12f, -2f, 8f, 12f, 4f, 16, 16)
    // 右臂 4×12×4（角色右手位于 -x）
    faces += cuboid(-8f, 12f, -2f, 4f, 12f, 4f, 40, 16)
    // 左臂：现代皮肤 32,48；旧版回退到右臂纹理
    faces += if (legacy) {
        cuboid(4f, 12f, -2f, 4f, 12f, 4f, 40, 16)
    } else {
        cuboid(4f, 12f, -2f, 4f, 12f, 4f, 32, 48)
    }
    // 右腿 4×12×4
    faces += cuboid(-4f, 0f, -2f, 4f, 12f, 4f, 0, 16)
    // 左腿：现代皮肤 16,48；旧版回退到右腿纹理
    faces += if (legacy) {
        cuboid(0f, 0f, -2f, 4f, 12f, 4f, 0, 16)
    } else {
        cuboid(0f, 0f, -2f, 4f, 12f, 4f, 16, 48)
    }
    return faces
}

/**
 * 按 Minecraft 皮肤展开图生成 6 个面的纹理区域：
 * 顶/底在 unwrap 右侧，右/前/左/后在下方，顺序与原版模型一致。
 */
private fun cuboid(
    x: Float,
    y: Float,
    z: Float,
    w: Float,
    h: Float,
    d: Float,
    u0: Int,
    v0: Int
): List<SkinFace> {
    val x1 = x + w
    val y1 = y + h
    val z1 = z + d
    return listOf(
        SkinFace(u0 + d.toInt(), v0 + d.toInt(), w.toInt(), h.toInt(),
            Vec3(x, y1, z1), Vec3(w, 0f, 0f), Vec3(0f, -h, 0f), Vec3(0f, 0f, 1f)),
        SkinFace(u0 + d.toInt() + w.toInt() + d.toInt(), v0 + d.toInt(), w.toInt(), h.toInt(),
            Vec3(x1, y1, z), Vec3(-w, 0f, 0f), Vec3(0f, -h, 0f), Vec3(0f, 0f, -1f)),
        SkinFace(u0, v0 + d.toInt(), d.toInt(), h.toInt(),
            Vec3(x1, y1, z1), Vec3(0f, 0f, -d), Vec3(0f, -h, 0f), Vec3(1f, 0f, 0f)),
        SkinFace(u0 + d.toInt() + w.toInt(), v0 + d.toInt(), d.toInt(), h.toInt(),
            Vec3(x, y1, z), Vec3(0f, 0f, d), Vec3(0f, -h, 0f), Vec3(-1f, 0f, 0f)),
        SkinFace(u0 + d.toInt(), v0, w.toInt(), d.toInt(),
            Vec3(x, y1, z), Vec3(w, 0f, 0f), Vec3(0f, 0f, d), Vec3(0f, 1f, 0f)),
        SkinFace(u0 + d.toInt() + w.toInt(), v0, w.toInt(), d.toInt(),
            Vec3(x, y, z1), Vec3(w, 0f, 0f), Vec3(0f, 0f, -d), Vec3(0f, -1f, 0f))
    )
}
