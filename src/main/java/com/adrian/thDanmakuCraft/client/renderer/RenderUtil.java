package com.adrian.thDanmakuCraft.client.renderer;

import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.util.ConstantUtil;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.apache.commons.compress.utils.Lists;
import org.joml.*;
import org.lwjgl.opengl.GL11;

import java.lang.Math;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class RenderUtil {

    /**
     * 畫完之後釋放 MeshData（連同底層 ByteBufferBuilder 的 native buffer）。
     *
     * <p>1.21.1 的 {@code MeshData.close()} 只 release 它的 Result，不會 free
     * {@code ByteBufferBuilder}；而 {@code LegacyBufferBuilder.end()} 是每次新建一個 builder，
     * 所以只呼叫 {@code BufferUploader.drawWithShader(...)} 會每幀洩漏一塊原生記憶體。</p>
     */
    public static void drawAndClose(MeshData mesh) {
        if (mesh == null) {
            return;
        }
        try (mesh) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** 同上，但走 {@code BufferUploader.draw(...)}。 */
    public static void drawPlainAndClose(MeshData mesh) {
        if (mesh == null) {
            return;
        }
        try (mesh) {
            BufferUploader.draw(mesh);
        }
    }

    /** 只收尾、不繪製。 */
    public static void close(MeshData mesh) {
        if (mesh != null) {
            mesh.close();
        }
    }

    public static Vector3f calculateNormal(Vector3f vertex1, Vector3f vertex2, Vector3f vertex3, Vector3f vertex4){
        Vector3f edge1_1 = new Vector3f(vertex2).sub(vertex1);
        Vector3f edge2_1 = new Vector3f(vertex3).sub(vertex1);
        Vector3f normal1 = edge1_1.cross(edge2_1);

        // Triangle 2: vertices v0, v2, v3
        Vector3f edge1_2 = new Vector3f(vertex3).sub(vertex1);
        Vector3f edge2_2 = new Vector3f(vertex4).sub(vertex1);
        Vector3f normal2 = edge1_2.cross(edge2_2);

        return new Vector3f(
                (normal1.x + normal2.x) / 2,
                (normal1.y + normal2.y) / 2,
                (normal1.z + normal2.z) / 2
        ).normalize();
    }
}
