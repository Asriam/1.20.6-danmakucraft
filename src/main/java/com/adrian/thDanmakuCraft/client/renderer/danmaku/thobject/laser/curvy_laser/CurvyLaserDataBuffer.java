package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser.curvy_laser;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import com.google.common.collect.Lists;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.List;

public class CurvyLaserDataBuffer {
    public static final List<List<THCurvyLaser.NodeManager.LaserNode>> ALL_LASER_NODE = Lists.newArrayList();
    private static final LegacyBufferBuilder BUFFER = new LegacyBufferBuilder(16384);
    public static final int MAX_SINGLE_LASER_NODE_COUNT = 2000;
    public static final int MAX_LASER_COUNT = 2000;

    /**
     * 把整條 curvy laser 的 node 資料編碼進一張 data texture：
     *
     * <pre>
     *   (0,0)        : blue = allNodes.length()（總段數），red = 第 0 段的 node 數
     *   (0, row i)   : red  = allNodes.get(i).length（這段的 node 數）
     *   (1+j, row i) : rgb  = WorldPosToViewSpace(...)（node 的 view space 位置）
     *                  a    = node.width
     * </pre>
     *
     * 每個 vertex 寫一格像素（gl_PointSize = 1，用 glDrawArrays(GL_POINTS) 畫）。
     */
    public static void encodeBuffer(List<List<THCurvyLaser.NodeManager.LaserNode>> allNodes, float partialTick){
        RenderSystem.assertOnRenderThread();
        ShaderInstance shader = ShaderLoader.CURVY_LASER_DATA_ENCODE_SHADER;
        if(shader == null) return;
        RenderTarget lastTarget = MyRenderTargets.getCurrentWritingRenderTarget();
        RenderTarget dataBufferTarget = MyRenderTargets.CURVY_LASER_DATA_BUFFER_TARGET;

        Vec3 camPos = Minecraft.getInstance().getEntityRenderDispatcher().camera.getPosition();
        Matrix4f modelViewMat = RenderSystem.getModelViewMatrix();

        shader.safeGetUniform("BufferTextureSize").set(dataBufferTarget.width, dataBufferTarget.height);

        BUFFER.begin(VertexFormat.Mode.QUADS, ModVertexFormats.CURVY_LASER_DATA_BUFFER_ENCODE_VERTEXTFORMAT);
        VertexBuilder builder = new VertexBuilder(BUFFER);

        int totalRows = allNodes.size();
        int vertexCount = 0;

        // (0,0)：blue = 總段數；同時它也是第 0 行的 header（red = 第 0 行的 node 數）
        if (totalRows > 0) {
            writePixel(builder, 0, 0, (float) allNodes.getFirst().size(), (float) totalRows, 0.0f ,  1.0f);
            vertexCount++;
        }

        for (int row = 0; row < Math.min(totalRows, MAX_LASER_COUNT); row++) {
            List<THCurvyLaser.NodeManager.LaserNode> nodes = allNodes.get(row);
            int nodeCount = nodes.size();

            // 每行 u=0 的 header：red = 這行的 node 數
            if (row > 0) {
                writePixel(builder, 0, row, (float) nodeCount, 0.0f, 0.0f, 1.0f);
                vertexCount++;
            }

            //rgba = laser color rgba
            writePixel(builder, 1, row, 1.0f,1.0f,1.0f,1.0f);
            //r = laser shape id
            writePixel(builder, 2, row, 1.0f,1.0f,1.0f,1.0f);

            // u >= 1：每個 node 一格；rgb = view space 位置、alpha = node.width
            for (int column = 0; column < Math.min(nodeCount,MAX_SINGLE_LASER_NODE_COUNT-3); column++) {
                THCurvyLaser.NodeManager.LaserNode node = nodes.get(column);
                Vector3f view = WorldPosToViewSpace(modelViewMat, camPos, node.getOffsetPosition(partialTick));
                writePixel(builder, 3 + column, row, view.x, view.y, view.z, node.getWidth());
                vertexCount++;
            }
        }

        MeshData mesh = BUFFER.end();
        if (mesh == null) {
            return;
        }

        // 每個 vertex = 一格像素：VertexFormat.Mode 沒有 POINTS，直接 glDrawArrays(GL_POINTS)
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);

        dataBufferTarget.setClearColor(0.0f,0.0f,0.0f,0.0f);
        dataBufferTarget.clear(true);
        dataBufferTarget.bindWrite(true);

        VertexBuffer vertexBuffer = mesh.drawState().format().getImmediateDrawVertexBuffer();
        vertexBuffer.bind();
        vertexBuffer.upload(mesh);   // upload 內部會把 mesh close

        RenderSystem.setShader(() -> shader);
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS,
                RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
                Minecraft.getInstance().getWindow());
        shader.apply();
        GL11.glDrawArrays(GL11.GL_POINTS, 0, vertexCount);
        shader.clear();
        VertexBuffer.unbind();

        //bufferTarget.unbindWrite();
        lastTarget.bindWrite(true);
        GlStateManager._depthMask(true);
        GlStateManager._enableDepthTest();

        //Vector4f color = readPixel(dataBufferTarget,0,0);
        //THDanmakuCraftMod.LOGGER.info(color.toString());
    }

    /** 在 (px, py) 那一格寫一筆 data（Position = 像素中心，ObjectData = RGBA data）。 */
    private static void writePixel(VertexBuilder builder, int px, int py, float r, float g, float b, float a) {
        builder.vec2(px + 0.5f, py + 0.5f).vec4(r, g, b, a).endVertex();
        /*GL11.glRasterPos2i(px, py);
        ByteBuffer buf = BufferUtils.createByteBuffer(16);   // 4 個 float
        buf.putFloat(0, r);
        buf.putFloat(4, g);
        buf.putFloat(8, b);
        buf.putFloat(12, a);
        GL11.glDrawPixels(1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, buf);*/
    }

    public static Vector3f WorldPosToViewSpace(Matrix4f ModelViewMat, Vec3 camPos, Vec3 worldPos) {
        Vector3f relativePos  = worldPos.subtract(camPos).toVector3f();
        return ModelViewMat.transformDirection(relativePos );
    }


    public static Vector4f readPixel(RenderTarget target, int x, int y) {
        // glReadPixels 的原點在「左下角」，跟你 encode 時 py=0 在「上」是反的，所以要翻轉
        //int glY = target.height - 1 - y;
        //int glX = target.width - 1 - x;

        RenderTarget lastTarget = MyRenderTargets.getCurrentWritingRenderTarget();

        target.bindWrite(true);   // 綁 FBO（GL_FRAMEBUFFER = read + draw）
        ByteBuffer buf = BufferUtils.createByteBuffer(16);   // 4 個 float
        GlStateManager._readPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, buf);
        lastTarget.bindWrite(true);

        return new Vector4f(
                buf.getFloat(0),
                buf.getFloat(4),
                buf.getFloat(8),
                buf.getFloat(12)
        );
    }
}
