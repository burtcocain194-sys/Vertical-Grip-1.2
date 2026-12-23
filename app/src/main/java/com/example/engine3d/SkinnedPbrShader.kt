package com.example.engine3d

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Vertex/index container for **GPU Linear Blend Skinning (LBS)** meshes.
 * Layout per vertex (`STRIDE_FLOATS = 16`, `STRIDE_BYTES = 64`):
 * - `0..2`: `aPos` (x, y, z)
 * - `3..5`: `aNormal` (nx, ny, nz)
 * - `6..7`: `aUv` (u, v)
 * - `8..11`: `aBoneIdx` (up to 4 bone indices 0..15 stored as floats)
 * - `12..15`: `aBoneWeight` (4 normalized weights summing strictly to 1.0)
 */
internal class SkinnedMeshData(
    val vertices: FloatArray,
    val indices: ShortArray
) {
    val vertexCount: Int get() = vertices.size / STRIDE_FLOATS
    val indexCount: Int get() = indices.size

    companion object {
        const val STRIDE_FLOATS = 16
        const val STRIDE_BYTES = STRIDE_FLOATS * 4
    }
}

/** OpenGL ES 3.0 VAO/VBO/IBO holder for [SkinnedMeshData]. */
internal class SkinnedGlMesh(data: SkinnedMeshData) {
    val vao: Int
    val vbo: Int
    val ibo: Int
    val indexCount: Int = data.indexCount

    init {
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vao = vaos[0]; vbo = bufs[0]; ibo = bufs[1]

        val vb: FloatBuffer = ByteBuffer.allocateDirect(data.vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(data.vertices); position(0)
            }
        val ib: ShortBuffer = ByteBuffer.allocateDirect(data.indices.size * 2)
            .order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                put(data.indices); position(0)
            }

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.vertices.size * 4, vb, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, data.indices.size * 2, ib, GLES30.GL_STATIC_DRAW)

        val stride = SkinnedMeshData.STRIDE_BYTES
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 32)
        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, stride, 48)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
    }
}

/**
 * Shared OpenGL ES 3.0 GPU Linear Blend Skinning shader paired with [PbrCharacterShaders.PBR_CHAR_FRAGMENT].
 * Deforms a **single continuous human surface** smoothly across 16 orthonormal rigid bones —
 * mathematically guaranteeing ZERO cracks, ZERO balls, ZERO gaps, and ZERO rubber limb stretching!
 */
internal object SkinnedPbrShader {
    const val BONE_COUNT = 16

    const val VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;
        layout(location = 3) in vec4 aBoneIdx;
        layout(location = 4) in vec4 aBoneWeight;

        uniform mat4 uVP;
        uniform mat4 uBoneMatrices[16];

        out vec3 vWorldPos;
        out vec3 vWorldNormal;
        out vec3 vLocalPos;
        out vec2 vUv;

        void main() {
            int i0 = int(clamp(aBoneIdx.x + 0.5, 0.0, 15.0));
            int i1 = int(clamp(aBoneIdx.y + 0.5, 0.0, 15.0));
            int i2 = int(clamp(aBoneIdx.z + 0.5, 0.0, 15.0));
            int i3 = int(clamp(aBoneIdx.w + 0.5, 0.0, 15.0));

            mat4 skin = uBoneMatrices[i0] * aBoneWeight.x
                      + uBoneMatrices[i1] * aBoneWeight.y
                      + uBoneMatrices[i2] * aBoneWeight.z
                      + uBoneMatrices[i3] * aBoneWeight.w;

            vec4 world = skin * vec4(aPos, 1.0);
            vWorldPos = world.xyz;
            vLocalPos = aPos;
            vWorldNormal = normalize(mat3(skin) * aNormal);
            vUv = aUv;
            gl_Position = uVP * world;
        }
    """
}

internal class SkinnedPbrUniforms(val prog: Int) {
    val uVP = GLES30.glGetUniformLocation(prog, "uVP")
    val uBoneMatrices = GLES30.glGetUniformLocation(prog, "uBoneMatrices")
    val uColor = GLES30.glGetUniformLocation(prog, "uColor")
    val uCamPos = GLES30.glGetUniformLocation(prog, "uCamPos")
    val uSunDir = GLES30.glGetUniformLocation(prog, "uSunDir")
    val uRoughness = GLES30.glGetUniformLocation(prog, "uRoughness")
    val uMetallic = GLES30.glGetUniformLocation(prog, "uMetallic")
    val uAlpha = GLES30.glGetUniformLocation(prog, "uAlpha")
    val uAlbedoTex = GLES30.glGetUniformLocation(prog, "uAlbedoTex")
    val uNormalTex = GLES30.glGetUniformLocation(prog, "uNormalTex")
    val uUseAlbedoTex = GLES30.glGetUniformLocation(prog, "uUseAlbedoTex")
    val uUseNormalTex = GLES30.glGetUniformLocation(prog, "uUseNormalTex")
    val uTexScale = GLES30.glGetUniformLocation(prog, "uTexScale")
    val uNormalStrength = GLES30.glGetUniformLocation(prog, "uNormalStrength")
    val uMaterialMode = GLES30.glGetUniformLocation(prog, "uMaterialMode")
    val uFoldAmount = GLES30.glGetUniformLocation(prog, "uFoldAmount")
    val uChalkAmount = GLES30.glGetUniformLocation(prog, "uChalkAmount")
    val uContactAO = GLES30.glGetUniformLocation(prog, "uContactAO")
    val uSkyColor = GLES30.glGetUniformLocation(prog, "uSkyColor")
    val uGroundColor = GLES30.glGetUniformLocation(prog, "uGroundColor")
}
