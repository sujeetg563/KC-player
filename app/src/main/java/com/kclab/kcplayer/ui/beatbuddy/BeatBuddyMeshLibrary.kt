package com.kclab.kcplayer.ui.beatbuddy

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-smoothness procedural 3D mesh set for OpenGL ES 2.0.
 *
 * Every solid primitive uses verified outward-facing counter-clockwise (CCW) triangle winding
 * and smooth vertex normals so back-face culling always hides interior faces and renders
 * completely solid, velvety 3D characters with zero hollow see-through artifacts.
 */
class BeatBuddyMesh(
    val vertexBuffer: FloatBuffer, // interleaved: x, y, z, nx, ny, nz
    val indexBuffer: ShortBuffer,
    val indexCount: Int
) {
    fun draw(posHandle: Int, normalHandle: Int) {
        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, vertexBuffer)

        vertexBuffer.position(3)
        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, vertexBuffer)

        indexBuffer.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, indexBuffer)

        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisableVertexAttribArray(normalHandle)
    }

    companion object {
        private const val STRIDE_BYTES = 6 * 4
    }
}

class BeatBuddyMeshLibrary {
    val sphere: BeatBuddyMesh = createSphere(latBands = 24, lonBands = 32)
    val capsule: BeatBuddyMesh = createCapsule(segments = 24, capRings = 8, halfLength = 0.5f, radius = 0.5f)
    val cone: BeatBuddyMesh = createCone(segments = 24)
    val box: BeatBuddyMesh = createBox()
    val ring: BeatBuddyMesh = createTorus(majorRadius = 1.0f, minorRadius = 0.044f, majorSegs = 48, minorSegs = 14)
    val thickArch: BeatBuddyMesh = createHalfTorus(majorRadius = 1.0f, minorRadius = 0.11f, majorSegs = 28, minorSegs = 12)
    val disc: BeatBuddyMesh = createDisc(segments = 40)

    companion object {
        private fun buildMesh(verts: FloatArray, indices: ShortArray): BeatBuddyMesh {
            val vb = ByteBuffer.allocateDirect(verts.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(verts)
                    position(0)
                }
            val ib = ByteBuffer.allocateDirect(indices.size * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .apply {
                    put(indices)
                    position(0)
                }
            return BeatBuddyMesh(vb, ib, indices.size)
        }

        private fun createSphere(latBands: Int, lonBands: Int): BeatBuddyMesh {
            val verts = ArrayList<Float>((latBands + 1) * (lonBands + 1) * 6)
            val indices = ArrayList<Short>(latBands * lonBands * 6)

            for (lat in 0..latBands) {
                val theta = lat * PI / latBands
                val sinT = sin(theta).toFloat()
                val cosT = cos(theta).toFloat()

                for (lon in 0..lonBands) {
                    val phi = lon * 2.0 * PI / lonBands
                    val x = (cos(phi) * sinT).toFloat()
                    val y = cosT
                    val z = (sin(phi) * sinT).toFloat()
                    verts.add(x); verts.add(y); verts.add(z)
                    verts.add(x); verts.add(y); verts.add(z)
                }
            }

            // Outward CCW winding: (first, first+1, second) and (second, first+1, second+1)
            val stride = lonBands + 1
            for (lat in 0 until latBands) {
                for (lon in 0 until lonBands) {
                    val first = (lat * stride + lon).toShort()
                    val second = ((lat + 1) * stride + lon).toShort()
                    indices.add(first)
                    indices.add((first + 1).toShort())
                    indices.add(second)

                    indices.add(second)
                    indices.add((first + 1).toShort())
                    indices.add((second + 1).toShort())
                }
            }
            return buildMesh(verts.toFloatArray(), indices.toShortArray())
        }

        private fun createCapsule(
            segments: Int,
            capRings: Int,
            halfLength: Float,
            radius: Float
        ): BeatBuddyMesh {
            val totalRings = capRings * 2 + 1
            val verts = ArrayList<Float>((totalRings + 1) * (segments + 1) * 6)
            val indices = ArrayList<Short>(totalRings * segments * 6)

            for (r in 0..totalRings) {
                val (y, ringR, ny) = when {
                    r <= capRings -> {
                        val theta = (r.toDouble() / capRings) * (PI / 2.0)
                        val cy = halfLength + radius * cos(theta).toFloat()
                        val cr = radius * sin(theta).toFloat()
                        Triple(cy, cr, cos(theta).toFloat())
                    }
                    else -> {
                        val b = r - capRings - 1
                        val theta = (PI / 2.0) + (b.toDouble() / capRings) * (PI / 2.0)
                        val cy = -halfLength + radius * cos(theta).toFloat()
                        val cr = radius * sin(theta).toFloat()
                        Triple(cy, cr, cos(theta).toFloat())
                    }
                }
                val nHoriz = sqrt((1f - ny * ny).coerceAtLeast(0f))
                for (s in 0..segments) {
                    val phi = s * 2.0 * PI / segments
                    val cx = cos(phi).toFloat()
                    val cz = sin(phi).toFloat()
                    verts.add(cx * ringR); verts.add(y); verts.add(cz * ringR)
                    verts.add(cx * nHoriz); verts.add(ny); verts.add(cz * nHoriz)
                }
            }

            // Outward CCW winding
            val stride = segments + 1
            for (r in 0 until totalRings) {
                for (s in 0 until segments) {
                    val a = (r * stride + s).toShort()
                    val b = ((r + 1) * stride + s).toShort()
                    indices.add(a); indices.add((a + 1).toShort()); indices.add(b)
                    indices.add(b); indices.add((a + 1).toShort()); indices.add((b + 1).toShort())
                }
            }
            return buildMesh(verts.toFloatArray(), indices.toShortArray())
        }

        private fun createCone(segments: Int): BeatBuddyMesh {
            val verts = ArrayList<Float>()
            val indices = ArrayList<Short>()
            val slopeNormY = 0.4472f
            val slopeNormR = 0.8944f

            // Side surface (outward CCW: tip -> rim(i+1) -> rim(i))
            for (i in 0..segments) {
                val angle = i * 2.0 * PI / segments
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                // Tip
                verts.add(0f); verts.add(1f); verts.add(0f)
                verts.add(c * slopeNormR); verts.add(slopeNormY); verts.add(s * slopeNormR)
                // Base rim
                verts.add(c); verts.add(-1f); verts.add(s)
                verts.add(c * slopeNormR); verts.add(slopeNormY); verts.add(s * slopeNormR)
            }
            for (i in 0 until segments) {
                val base = (i * 2).toShort()
                indices.add(base)
                indices.add((base + 3).toShort())
                indices.add((base + 1).toShort())
            }

            // Base cap (outward -Y normal, CCW from below: center -> rim(i) -> rim(i+1))
            val centerIdx = (verts.size / 6).toShort()
            verts.add(0f); verts.add(-1f); verts.add(0f)
            verts.add(0f); verts.add(-1f); verts.add(0f)
            val rimStart = (verts.size / 6).toShort()
            for (i in 0..segments) {
                val angle = i * 2.0 * PI / segments
                verts.add(cos(angle).toFloat()); verts.add(-1f); verts.add(sin(angle).toFloat())
                verts.add(0f); verts.add(-1f); verts.add(0f)
            }
            for (i in 0 until segments) {
                indices.add(centerIdx)
                indices.add((rimStart + i).toShort())
                indices.add((rimStart + i + 1).toShort())
            }
            return buildMesh(verts.toFloatArray(), indices.toShortArray())
        }

        private fun createBox(): BeatBuddyMesh {
            val verts = floatArrayOf(
                // Front (+Z)
                -1f, -1f,  1f,  0f,  0f,  1f,
                 1f, -1f,  1f,  0f,  0f,  1f,
                 1f,  1f,  1f,  0f,  0f,  1f,
                -1f,  1f,  1f,  0f,  0f,  1f,
                // Back (-Z)
                 1f, -1f, -1f,  0f,  0f, -1f,
                -1f, -1f, -1f,  0f,  0f, -1f,
                -1f,  1f, -1f,  0f,  0f, -1f,
                 1f,  1f, -1f,  0f,  0f, -1f,
                // Left (-X)
                -1f, -1f, -1f, -1f,  0f,  0f,
                -1f, -1f,  1f, -1f,  0f,  0f,
                -1f,  1f,  1f, -1f,  0f,  0f,
                -1f,  1f, -1f, -1f,  0f,  0f,
                // Right (+X)
                 1f, -1f,  1f,  1f,  0f,  0f,
                 1f, -1f, -1f,  1f,  0f,  0f,
                 1f,  1f, -1f,  1f,  0f,  0f,
                 1f,  1f,  1f,  1f,  0f,  0f,
                // Top (+Y)
                -1f,  1f,  1f,  0f,  1f,  0f,
                 1f,  1f,  1f,  0f,  1f,  0f,
                 1f,  1f, -1f,  0f,  1f,  0f,
                -1f,  1f, -1f,  0f,  1f,  0f,
                // Bottom (-Y)
                -1f, -1f, -1f,  0f, -1f,  0f,
                 1f, -1f, -1f,  0f, -1f,  0f,
                 1f, -1f,  1f,  0f, -1f,  0f,
                -1f, -1f,  1f,  0f, -1f,  0f
            )
            val indices = shortArrayOf(
                0, 1, 2, 0, 2, 3,
                4, 5, 6, 4, 6, 7,
                8, 9, 10, 8, 10, 11,
                12, 13, 14, 12, 14, 15,
                16, 17, 18, 16, 18, 19,
                20, 21, 22, 20, 22, 23
            )
            return buildMesh(verts, indices)
        }

        private fun createTorus(
            majorRadius: Float,
            minorRadius: Float,
            majorSegs: Int,
            minorSegs: Int
        ): BeatBuddyMesh {
            val verts = ArrayList<Float>((majorSegs + 1) * (minorSegs + 1) * 6)
            val indices = ArrayList<Short>(majorSegs * minorSegs * 6)

            for (i in 0..majorSegs) {
                val u = i * 2.0 * PI / majorSegs
                val cosU = cos(u).toFloat()
                val sinU = sin(u).toFloat()
                for (j in 0..minorSegs) {
                    val v = j * 2.0 * PI / minorSegs
                    val cosV = cos(v).toFloat()
                    val sinV = sin(v).toFloat()
                    val r = majorRadius + minorRadius * cosV
                    val x = r * cosU
                    val y = minorRadius * sinV
                    val z = r * sinU
                    val nx = cosV * cosU
                    val ny = sinV
                    val nz = cosV * sinU
                    verts.add(x); verts.add(y); verts.add(z)
                    verts.add(nx); verts.add(ny); verts.add(nz)
                }
            }

            // Outward CCW winding
            val stride = minorSegs + 1
            for (i in 0 until majorSegs) {
                for (j in 0 until minorSegs) {
                    val a = (i * stride + j).toShort()
                    val b = ((i + 1) * stride + j).toShort()
                    indices.add(a); indices.add((a + 1).toShort()); indices.add(b)
                    indices.add(b); indices.add((a + 1).toShort()); indices.add((b + 1).toShort())
                }
            }
            return buildMesh(verts.toFloatArray(), indices.toShortArray())
        }

        private fun createHalfTorus(
            majorRadius: Float,
            minorRadius: Float,
            majorSegs: Int,
            minorSegs: Int
        ): BeatBuddyMesh {
            val verts = ArrayList<Float>((majorSegs + 1) * (minorSegs + 1) * 6)
            val indices = ArrayList<Short>(majorSegs * minorSegs * 6)

            for (i in 0..majorSegs) {
                val u = i * PI / majorSegs // 0..PI arch over X-Y plane
                val cosU = cos(u).toFloat()
                val sinU = sin(u).toFloat()
                for (j in 0..minorSegs) {
                    val v = j * 2.0 * PI / minorSegs
                    val cosV = cos(v).toFloat()
                    val sinV = sin(v).toFloat()
                    val r = majorRadius + minorRadius * cosV
                    val x = r * cosU
                    val y = r * sinU
                    val z = minorRadius * sinV
                    val nx = cosV * cosU
                    val ny = cosV * sinU
                    val nz = sinV
                    verts.add(x); verts.add(y); verts.add(z)
                    verts.add(nx); verts.add(ny); verts.add(nz)
                }
            }

            // Outward CCW winding for X-Y arch parameterization
            val stride = minorSegs + 1
            for (i in 0 until majorSegs) {
                for (j in 0 until minorSegs) {
                    val a = (i * stride + j).toShort()
                    val b = ((i + 1) * stride + j).toShort()
                    indices.add(a); indices.add(b); indices.add((a + 1).toShort())
                    indices.add(b); indices.add((b + 1).toShort()); indices.add((a + 1).toShort())
                }
            }
            return buildMesh(verts.toFloatArray(), indices.toShortArray())
        }

        private fun createDisc(segments: Int): BeatBuddyMesh {
            val verts = ArrayList<Float>((segments + 2) * 6)
            val indices = ArrayList<Short>(segments * 3)
            verts.add(0f); verts.add(0f); verts.add(0f)
            verts.add(0f); verts.add(1f); verts.add(0f)
            for (i in 0..segments) {
                val angle = i * 2.0 * PI / segments
                verts.add(cos(angle).toFloat()); verts.add(0f); verts.add(sin(angle).toFloat())
                verts.add(0f); verts.add(1f); verts.add(0f)
            }
            for (i in 0 until segments) {
                indices.add(0)
                indices.add((i + 2).toShort())
                indices.add((i + 1).toShort())
            }
            return buildMesh(verts.toFloatArray(), indices.toShortArray())
        }
    }
}
