package com.adrian.thDanmakuCraft.client.renderer.entity;

import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.Blend;
import com.adrian.thDanmakuCraft.world.entity.EntityExample;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;

@OnlyIn(Dist.CLIENT)
public class EntityExampleRenderer extends EntityRenderer<EntityExample> {
    private static final ResourceLocation TEXTURE_LOCATION = ResourceLocationUtil.thdanmakucraft("textures/danmaku/ball_mid.png");
    private static final ResourceLocation TEXTURE_LOCATION2 = ResourceLocationUtil.thdanmakucraft("textures/danmaku/arrow_big.png");
    private static final RenderType RENDER_TYPE = RenderType.entityCutout(TEXTURE_LOCATION);

    public EntityExampleRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(@NotNull EntityExample entity, float p_114706_, float p_114707_, @NotNull PoseStack poseStack, @NotNull MultiBufferSource bufferSource, int p_114710_){
        super.render(entity, p_114706_, p_114707_, poseStack, bufferSource, p_114710_);
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull EntityExample p_114482_) {
        return TEXTURE_LOCATION;
    }
}
