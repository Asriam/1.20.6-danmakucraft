package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser.curvy_laser;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

public class CurvyLaserDataBuffer {

    public static void encodeBuffer(List<List<THCurvyLaser.NodeManager.LaserNode>> allNodes){
        RenderSystem.assertOnRenderThread();
        ShaderInstance shader = ShaderLoader.CURVY_LASER_DATA_ENCODE_SHADER;
        if(shader == null) return;
        RenderTarget bufferTarget = MyRenderTargets.CURVY_LASER_DATA_BUFFER_TARGET;
        GlStateManager._viewport(0, 0, bufferTarget.width, bufferTarget.height);
        shader.safeGetUniform("BufferTextureSize").set(bufferTarget.width, bufferTarget.height);
        shader.apply();
        BufferBuilder builder = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, ModVertexFormats.CURVY_LASER_DATA_BUFFER_ENCODE_VERTEXTFORMAT);
        builder.addVertex(0.0F, 0.0F, 0.0F);
        BufferUploader.draw(builder.buildOrThrow());
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
    }

    public static Vector3f WorldPosToViewSpace(Matrix4f ModelViewMat, Vec3 camPos, Vec3 worldPos) {
        Vector3f relativePos  = worldPos.subtract(camPos).toVector3f();
        return ModelViewMat.transformDirection(relativePos );
    }
}
