package com.adrian.thDanmakuCraft.client.renderer.type;

import com.adrian.thDanmakuCraft.client.compat.IrisCompat;
import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.raycasting.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.events.TickEvents;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.Blend;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.BlendMode;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

import java.util.function.Function;

import static net.minecraft.client.renderer.RenderType.*;

@OnlyIn(Dist.CLIENT)
public class RenderTypes extends RenderStateShard{

    public RenderTypes(String p_110161_, Runnable p_110162_, Runnable p_110163_) {
        super(p_110161_, p_110162_, p_110163_);
    }

    public record RENDER_TYPE_2D_DANMAKU_CONTEXT(ResourceLocation textureLocation, BlendMode blendMode) {
    }

    public static final ShaderStateShard DANMAKU_DEPTH_OUTLINE_SHADER = new ShaderStateShard(() -> ShaderLoader.DANMAKU_DEPTH_OUTLINE_SHADER);
    public static final ShaderStateShard BACKGROUND_WARP_EFFECT_SHADER = new ShaderStateShard(() -> {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        ShaderInstance shader = ShaderLoader.BACKGROUND_WARP_EFFECT;
        float timer = TickEvents.clientTicks+Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        shader.safeGetUniform("Timer").set(timer);
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        shader.safeGetUniform("CameraPosition").set((float) cameraPos.x,(float) cameraPos.y,(float) cameraPos.z);
        //System.out.println(timer);
        shader.setSampler("DepthBuffer", IrisCompat.depthTextureId());
        shader.setSampler("AuraDepthBuffer", MyRenderTargets.AURA_DEPTH_BUFFER_TARGET.getDepthTextureId());
        shader.setSampler("ScreenBuffer",target.getColorTextureId());
        return shader;
    });

    public static final ShaderStateShard NORMAL_MAP_SHADER = new ShaderStateShard(() -> {
        return (ShaderInstance) ShaderLoader.NORMAL_MAP_SHADER;
    });

    public static final ShaderStateShard CURVY_LASER_SHADER = new ShaderStateShard(() ->
            ShaderLoader.CURVY_LASER_SHADER);

    public static final ShaderStateShard CURVY_LASER_TUBE_SHADER = new ShaderStateShard(() ->
            ShaderLoader.CURVY_LASER_TUBE_SHADER);

    public static final ShaderStateShard RENDER_ELLIPSOID_SHADER = new ShaderStateShard(() -> {
        ShaderInstance shader = ShaderLoader.DANMAKU_RAY_CASTING_SHADER;
        if(shader != null) {
            shader.setSampler("DepthBuffer", IrisCompat.depthTextureId());
            float timer = TickEvents.clientTicks+Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
            shader.safeGetUniform("Timer").set(timer);
            debug1(shader);
        }
        return shader ;
    });

    public static void debug1(ShaderInstance shader){
        //GL33.glEnableVertexAttribArray(1);
        //GL33.glVertexAttribDivisor(2,4);
    }

    public static final ShaderStateShard RENDER_ELLIPSOID_SHADER_2 = new ShaderStateShard(() -> {
        ShaderInstance shader = ShaderLoader.RENDER_ELLIPSOID_SHADER_2;
        debug2(shader);
        shader.setSampler("DepthBuffer", IrisCompat.depthTextureId());
        return shader ;
    });

    public static void debug2(ShaderInstance shader){
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        if (Minecraft.getInstance().options.bobView().get()) {
            PoseStack posestack = new PoseStack();
            if(!IrisCompat.isShaderPackInUse()) {
                RayCastingHelper.bobView(posestack, Minecraft.getInstance().gameRenderer.getMainCamera().getPartialTickTime());
            }
            projection.mul(posestack.last().pose().invert());
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        }
        shader.safeGetUniform("ProjectionMat").set(projection);
    }

    public static final Function<RENDER_TYPE_2D_DANMAKU_CONTEXT, RenderType> RENDER_TYPE_THOBJECT = Util.memoize((context) ->
            RenderType.create("render_type_thobject", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new TextureStateShard(context.textureLocation, true, true))
                    .setTransparencyState(
                            new TransparencyStateShard("custom_transparency", () -> {
                                RenderSystem.enableBlend();
                                context.blendMode.apply();
                            }, () -> {
                                RenderSystem.disableBlend();
                                RenderSystem.defaultBlendFunc();
                            }))
                    .setCullState(CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    //.setOutputState(TRANSLUCENT_TARGET)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .createCompositeState(true)
    ));

    public static final Function<RENDER_TYPE_2D_DANMAKU_CONTEXT, RenderType> RENDER_TYPE_SPELLCARD_AURA = Util.memoize((context) ->
            RenderType.create("render_type_thobject", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                    CompositeState.builder()
                            .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                            .setTextureState(new TextureStateShard(context.textureLocation, true, true))
                            .setTransparencyState(
                                    new TransparencyStateShard("custom_transparency", () -> {
                                        RenderSystem.enableBlend();
                                        context.blendMode.apply();
                                    }, () -> {
                                        RenderSystem.disableBlend();
                                        RenderSystem.defaultBlendFunc();
                                    }))
                            .setCullState(CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(NO_OVERLAY)
                            .setWriteMaskState(COLOR_DEPTH_WRITE)
                            //.setOutputState(TRANSLUCENT_TARGET)
                            .setOutputState(ITEM_ENTITY_TARGET)
                            .createCompositeState(true)
            ));

    public static final Function<RENDER_TYPE_2D_DANMAKU_CONTEXT, RenderType> RENDER_TYPE_BROOM_RING = Util.memoize((context) ->
            RenderType.create("render_type_thobject", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                    CompositeState.builder()
                            .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                            .setTextureState(new TextureStateShard(context.textureLocation, true, true))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(NO_OVERLAY)
                            .setWriteMaskState(COLOR_DEPTH_WRITE)
                            //.setOutputState(TRANSLUCENT_TARGET)
                            .setOutputState(ITEM_ENTITY_TARGET)
                            .createCompositeState(true)
            ));

    public static final RenderType RENDER_TYPE_BACKGROUND_WARP_EFFECT = RenderType.create("render_type_background_warp_effect", ModVertexFormats.SPELLCARD_AURA_VERTEXTFORMAT, VertexFormat.Mode.QUADS, 256, false, false,
                    CompositeState.builder()
                            .setShaderState(BACKGROUND_WARP_EFFECT_SHADER)
                            .setTransparencyState(
                                    new TransparencyStateShard("custom_transparency", () -> {
                                        RenderSystem.enableBlend();
                                        THBlendMode.getBlendMode(Blend.normal).apply();
                                    }, () -> {
                                        RenderSystem.disableBlend();
                                        RenderSystem.defaultBlendFunc();
                                    }))
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(NO_OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .setDepthTestState(NO_DEPTH_TEST)
                            //.setOutputState(TRANSLUCENT_TARGET)
                            //.setOutputState(ITEM_ENTITY_TARGET)
                            .setOutputState(ITEM_ENTITY_TARGET)
                            .createCompositeState(true)
            );

    public static final Function<RENDER_TYPE_2D_DANMAKU_CONTEXT, RenderType> RENDER_TYPE_2D_DANMAKU = Util.memoize((context) ->
            RenderType.create("render_type_2d_danmaku", ModVertexFormats.POSITION_COLOR_COLOR_TEX, VertexFormat.Mode.QUADS, 256, false, false,
                    CompositeState.builder()
                            .setShaderState(new ShaderStateShard(() -> ShaderLoader.DANMAKU_TEXTURE_SHADER))
                            .setTextureState(new TextureStateShard(context.textureLocation, true, true))
                            .setTransparencyState(/*TRANSLUCENT_TRANSPARENCY*/
                                    new TransparencyStateShard("custom_transparency", () -> {
                                        RenderSystem.enableBlend();
                                        context.blendMode.apply();
                                    }, () -> {
                                        RenderSystem.disableBlend();
                                        RenderSystem.defaultBlendFunc();
                                    }))
                            .setCullState(CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(NO_OVERLAY)
                            .setWriteMaskState(COLOR_DEPTH_WRITE)
                            .setOutputState(ITEM_ENTITY_TARGET)
                            //.setOutputState(ITEM_ENTITY_TARGET)
                            .createCompositeState(true)
            ));

    public static final RenderType TEST_RENDER_TYPE = RenderType.create("lightning_3", ModVertexFormats.TEST_FORMAT, VertexFormat.Mode.QUADS, 786432, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(DANMAKU_DEPTH_OUTLINE_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    //.setDepthTestState(EQUAL_DEPTH_TEST)
                    //.setWriteMaskState(COLOR_WRITE)
                    //.setOutputState(TRANSLUCENT_TARGET)
                    .createCompositeState(false)
    );

    public record TEST_RENDER_TYPE_FUNCTION_CONTEXT(BlendMode blendMode, boolean shouldCull) {

        public boolean equals(Object object){
            if(this == object) return true;
            if(object instanceof TEST_RENDER_TYPE_FUNCTION_CONTEXT(BlendMode mode, boolean cull)){
                return this.blendMode.equals(mode) && this.shouldCull == cull;
            }
            return false;
        }
    }

    public static final Function<TEST_RENDER_TYPE_FUNCTION_CONTEXT,RenderType> TEST_RENDER_TYPE_FUNCTION = Util.memoize((context) ->
            RenderType.create("lightning_3", ModVertexFormats.TEST_FORMAT, VertexFormat.Mode.QUADS, 786432, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(DANMAKU_DEPTH_OUTLINE_SHADER)
                    .setTransparencyState(/*LIGHTNING_TRANSPARENCY*/
                        new RenderStateShard.TransparencyStateShard("custom_transparency", () -> {
                            RenderSystem.enableBlend();
                            context.blendMode.apply();
                        }, () -> {
                            RenderSystem.disableBlend();
                            RenderSystem.defaultBlendFunc();
                        }))
                    .setCullState(new RenderStateShard.CullStateShard(context.shouldCull))
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    //.setWriteMaskState(COLOR_WRITE)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    //.setWriteMaskState(COLOR_DEPTH_WRITE)
                    //.setDepthTestState(NO_DEPTH_TEST)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    //.setOutputState(TRANSLUCENT_TARGET)
                    .createCompositeState(true)
            )
    );

    public static final RenderType LIGHTNING2 = RenderType.create("lightning_2", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 786432, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    //.setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
    );

    public static final RenderType DEBUG_NORMAL_DEPTH = create(
            "debug_aaa",
            ModVertexFormats.POSITION_NORMAL,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(NORMAL_MAP_SHADER)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .createCompositeState(false)
    );

    public static final Function<TEST_RENDER_TYPE_FUNCTION_CONTEXT,RenderType> TEST_ELLIPSOID_FUNCTION = Util.memoize((context) ->
            RenderType.create(
                    "test_ellipsoid_1",
                    ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDER_ELLIPSOID_SHADER)
                            .setLayeringState(POLYGON_OFFSET_LAYERING)
                            //.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            //.setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setTransparencyState(/*LIGHTNING_TRANSPARENCY*/
                                    new RenderStateShard.TransparencyStateShard("custom_transparency", () -> {
                                        RenderSystem.enableBlend();
                                        context.blendMode.apply();
                                    }, () -> {
                                        RenderSystem.disableBlend();
                                        RenderSystem.defaultBlendFunc();
                                    }))
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(NO_OVERLAY)
                            //.setWriteMaskState(COLOR_WRITE)
                            //.setDepthTestState(NO_DEPTH_TEST)
                            .setOutputState(ITEM_ENTITY_TARGET)
                            .createCompositeState(false)
            )
    );

    public static final RenderType CURVY_LASER_TUBE = create(
            "thdanmakucraft_curvy_laser_tube",
            ModVertexFormats.POSITION_NORMAL_COLOR,
            VertexFormat.Mode.QUADS,
            786432,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(CURVY_LASER_TUBE_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .createCompositeState(false));

    public static final RenderType TEST_ELLIPSOID = create(
            "test_ellipsoid_1",
            ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDER_ELLIPSOID_SHADER)
                    .setLayeringState(POLYGON_OFFSET_LAYERING)
                    //.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    //.setWriteMaskState(COLOR_WRITE)
                    //.setDepthTestState(NO_DEPTH_TEST)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .createCompositeState(false));

    /*public static final RenderType TEST_ELLIPSOID = create(
            "test_ellipsoid_1",
            ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDER_ELLIPSOID_SHADER)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    //.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    //.setWriteMaskState(COLOR_WRITE)
                    //.setDepthTestState(NO_DEPTH_TEST)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .createCompositeState(false)
    );*/

    public static final RenderType TEST_ELLIPSOID_2 = create(
            "test_ellipsoid_2",
            ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT_2,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDER_ELLIPSOID_SHADER_2)
                    .setLayeringState(POLYGON_OFFSET_LAYERING)
                    //.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    //.setWriteMaskState(COLOR_WRITE)
                    //.setDepthTestState(NO_DEPTH_TEST)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .createCompositeState(false)
    );
    public static final RenderType CURVY_LASER = create(
            "curvy_laser",
            ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(CURVY_LASER_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .createCompositeState(false)
    );

}
