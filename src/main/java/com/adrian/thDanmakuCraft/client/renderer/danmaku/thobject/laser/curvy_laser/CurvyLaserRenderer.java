package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser.curvy_laser;

import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.raycasting.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.THObjectContainerRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.AbstractTHObjectRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.THObjectRendererProvider;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;

@OnlyIn(value = Dist.CLIENT)
public class CurvyLaserRenderer extends AbstractTHObjectRenderer<THCurvyLaser> {

    /** true = 螢幕空間 ribbon（新）；false = 原本的 ray casting。 */
    private static final boolean USE_RIBBON = true;

    private static final LegacyBufferBuilder RIBBON_BUFFER = new LegacyBufferBuilder(16384);
    /** 截面取樣位置（× 半寬）。 */
    public static final float[] RIBBON_OFFSETS = {-1.0F, -0.5F, 0.0F, 0.5F, 1.0F};
    /** 對應的 alpha 倍率（邊緣透明 → 中心不透明）。 */
    private static final float[] RIBBON_ALPHAS = {0.0F, 0.5F, 1.0F, 0.5F, 0.0F};

    public CurvyLaserRenderer(THObjectRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(THCurvyLaser laser, Vec3 laserPos, float partialTicks, PoseStack poseStack, VertexBuilder builder) {
        if (laser.color.a <= 0) {
            return;
        }

        poseStack.pushPose();
        Color indexColor = laser.getLaserColor();
        Color laserColor = new Color(
                laser.color.r * indexColor.r / 255,
                laser.color.g * indexColor.g / 255,
                laser.color.b * indexColor.b / 255,
                (int) (laser.color.a * 0.7f)
        );
        Color coreColor = laser.color;
        //VertexBuilder builder = new VertexBuilder(vertexConsumer);
        float width = laser.getOffsetWidth(partialTicks);
        var piecewiseNodeList = laser.getPiecewiseNodeList();
        CurvyLaserDataBuffer.ALL_LASER_NODE.addAll(piecewiseNodeList);
        //CurvyLaserDataBuffer.encodeBuffer(piecewiseNodeList, partialTicks);
        /*for (var NodeList : piecewiseNodeList) {
            if (USE_RIBBON) {
                renderRibbonCurvedLaser(NodeList, width / 2.0f, laserColor, coreColor, partialTicks);
            } else {
                renderCurvedLaser(builder, NodeList, width / 2.0f, laserColor, coreColor, partialTicks);
            }

        }*/
        float offSetTimer = laser.getTimer() + partialTicks;
        int duration = laser.getNodeCount();
        if(laser.spawnAnimation && offSetTimer < duration*1.1f){
            float _scale = width * 1.2f * circle(offSetTimer/duration,1.1f);
            Vector3f rotation = new Vector3f();
            Vector3f scale = new Vector3f(_scale);
            Vec3 camPos = this.getRenderDispatcher().camera.getPosition();
            Vector3f center = laser.getPrePosition().subtract(camPos).toVector3f();
            RayCastingHelper.renderEllipsoid(builder, center, rotation, scale, laserColor, coreColor, new Vector4f(0.5f, 2.0f, 0.0f, 2.0f));
        }
        //this.renderCurvedLaser(renderer,laserPos,bufferSource.getBuffer(THRenderType.TEST_RENDER_TYPE),poseStack,this.nodeManager.getNodes(),this.width,this.width*0.5f,edge, 1, color, coreColor,partialTicks,combinedOverlay,1.0f,0.95f);
        poseStack.popPose();

        //THDanmakuCraftMod.LOGGER.info("Hi");
    }

    //private static final LegacyBufferBuilder CURVY_QUAD = new LegacyBufferBuilder(1024);
    //private static long debugLastLog = 0L;
    public void renderCurvedLaser(VertexBuilder builder,
                                  List<THCurvyLaser.NodeManager.LaserNode> nodeList, float width,
                                  Color laserColor, Color coreColor, float partialTicks) {
        if (nodeList.size() < 2) {
            return;
        }

        VertexBuilder builder2 = new VertexBuilder(THObjectContainerRenderer.BUFFER_2);

        Vec3 camPos = this.getRenderDispatcher().camera.getPosition();
        //VertexBuilder builder = new VertexBuilder(vertexConsumer);
        //float totalLength = THCurvyLaser.getTotalLength(nodeList);
        Frustum frustum = Minecraft.getInstance().levelRenderer.getFrustum();

        int nodeListSize = nodeList.size();
        for (int i = 0; i + 1 < nodeListSize; i++) {
            THCurvyLaser.NodeManager.LaserNode n1 = nodeList.get(i);
            THCurvyLaser.NodeManager.LaserNode n2 = nodeList.get(i + 1);

            if(!frustum.isVisible(THCurvyLaser.NodeManager.boundingBox(n2.getOffsetPosition(partialTicks), n2.getWidth()))){
                continue;
            }

            float n1Width = n1.getWidth() < 0.0f ? width  : n1.getWidth();
            float n2Width = n2.getWidth() < 0.0f ? width  : n2.getWidth();

            if (!n1.isValid() || !n2.isValid()) {
                continue;
            }

            Vec3 p1 = n1.getOffsetPosition(partialTicks);
            Vec3 p2 = n2.getOffsetPosition(partialTicks);

            float c1 = n1Width * 0.5f;
            float c2 = n2Width * 0.5f;

            float w = Math.max((n1Width + n2Width) * 0.5f, 1.0e-3f);

            // 線段頭尾（相機相對座標）
            Vector3f head = new Vector3f((float) (p1.x - camPos.x), (float) (p1.y - camPos.y), (float) (p1.z - camPos.z));
            Vector3f tail = new Vector3f((float) (p2.x - camPos.x), (float) (p2.y - camPos.y), (float) (p2.z - camPos.z));

            Vec2 ang = THObject.VectorAngleToRadAngle(p1.vectorTo(p2));
            Vector3f segRot = new Vector3f(-ang.x, ang.y, 0.0f);

            float segLen = Math.max((float) p1.distanceTo(p2), 1.0e-3f);
            float halfLen = segLen * 0.5f;

            float a1 = (float) i /nodeListSize;
            float a2 = (float) (i+1) /nodeListSize;

            // 用貼著線段的細長 quad（renderShapeCapsule），而不是 1.6*max 的正方形：
            // 雷射一多，正方形 quad 的空白像素會讓 ray casting 的填充率爆掉。
            RayCastingHelper.renderShapeCapsule(
                    builder,
                    head, tail, w,
                    segRot,
                    new Vector3f(w, w, halfLen), laserColor, coreColor,
                    new Vector4f(a1, a2, 0.0f + nodeListSize, 1.0f), RayCastingHelper.Shape.CurvyLaser);
            float cw = (c1 + c2) * 0.5f;
            if (cw > 1.0e-3f) {
                RayCastingHelper.renderShapeCapsule(
                        builder2,
                        head, tail, cw,
                        segRot,
                        new Vector3f(cw, cw, halfLen), coreColor, coreColor,
                        new Vector4f(a1, a2, 0.0f + nodeListSize, 1.0f), RayCastingHelper.Shape.CurvyLaser);
            }
        }
    }

    /**
     * 螢幕空間 ribbon（方案 B）。
     *
     * <p>每個 node 只產生 5 個截面點（-1 / -0.5 / 0 / 0.5 / 1 倍半寬），相鄰 node 用 4 個 quad
     * 連成條帶。側向向量是「切線 × 視線」——因為頂點座標已經是相機相對座標、相機在原點，
     * 這個 side 永遠躺在畫面上，條帶正面對相機，轉彎處也不會露餡。</p>
     *
     * <p>成本：每段 16 個頂點、每段 4 個 quad，沒有 per-pixel ray casting，也沒有三角形帶的
     * 背面問題（用加法混合、邊緣 alpha 0 做柔邊）。</p>
     */
    public void renderRibbonCurvedLaser(List<THCurvyLaser.NodeManager.LaserNode> nodeList,
                                        float halfWidth, Color laserColor, Color coreColor, float partialTicks) {
        int count = nodeList.size();
        if (count < 2) {
            return;
        }

        Vec3 camPos = this.getRenderDispatcher().camera.getPosition();

        Vector3f[] points = new Vector3f[count];
        Vector3f[] sides = new Vector3f[count];
        float[] widths = new float[count];

        for (int i = 0; i < count; i++) {
            THCurvyLaser.NodeManager.LaserNode node = nodeList.get(i);
            Vec3 pos = node.getOffsetPosition(partialTicks).subtract(camPos);
            points[i] = new Vector3f((float) pos.x, (float) pos.y, (float) pos.z);

            float w = node.getWidth();
            widths[i] = Math.max(w < 0.0F ? halfWidth : w, 1.0e-3F) * ribbonTaper(i, count);
        }

        for (int i = 0; i < count; i++) {
            Vector3f tangent;
            if (i == 0) {
                tangent = new Vector3f(points[1]).sub(points[0]);
            } else if (i == count - 1) {
                tangent = new Vector3f(points[count - 1]).sub(points[count - 2]);
            } else {
                tangent = new Vector3f(points[i + 1]).sub(points[i - 1]);
            }
            if (tangent.lengthSquared() < 1.0e-8F) {
                tangent.set(0.0F, 0.0F, 1.0F);
            }
            tangent.normalize();

            // 相機在原點：視線方向 = -位置
            Vector3f view = new Vector3f(points[i]).negate();
            if (view.lengthSquared() < 1.0e-8F) {
                view.set(0.0F, 0.0F, 1.0F);
            } else {
                view.normalize();
            }

            Vector3f side = new Vector3f(tangent).cross(view);
            if (side.lengthSquared() < 1.0e-6F) {
                // 雷射幾乎正對相機：改用世界上方向 × 切線
                side.set(new Vector3f(0.0F, 1.0F, 0.0F).cross(tangent));
            }
            if (side.lengthSquared() < 1.0e-6F) {
                side.set(1.0F, 0.0F, 0.0F);
            }
            side.normalize();
            sides[i] = side;
        }

        // 截面顏色：中心用 coreColor、往邊緣漸變回 laserColor，最外圈 alpha 0
        int slices = RIBBON_OFFSETS.length;
        int[] reds = new int[slices];
        int[] greens = new int[slices];
        int[] blues = new int[slices];
        int[] alphas = new int[slices];
        for (int s = 0; s < slices; s++) {
            float k = 1.0F - Math.abs(RIBBON_OFFSETS[s]);   // 0 = 邊緣、1 = 中心
            reds[s] = (int) Mth.lerp(k, laserColor.r, coreColor.r);
            greens[s] = (int) Mth.lerp(k, laserColor.g, coreColor.g);
            blues[s] = (int) Mth.lerp(k, laserColor.b, coreColor.b);
            alphas[s] = (int) (laserColor.a * RIBBON_ALPHAS[s]);
        }

        RIBBON_BUFFER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        VertexBuilder ribbon = new VertexBuilder(RIBBON_BUFFER);

        for (int i = 0; i + 1 < count; i++) {
            Vector3f pA = points[i];
            Vector3f pB = points[i + 1];
            Vector3f sA = sides[i];
            Vector3f sB = sides[i + 1];
            float wA = widths[i];
            float wB = widths[i + 1];

            for (int s = 0; s + 1 < slices; s++) {
                float o0 = RIBBON_OFFSETS[s];
                float o1 = RIBBON_OFFSETS[s + 1];

                float ax0 = pA.x + sA.x * wA * o0;
                float ay0 = pA.y + sA.y * wA * o0;
                float az0 = pA.z + sA.z * wA * o0;
                float ax1 = pA.x + sA.x * wA * o1;
                float ay1 = pA.y + sA.y * wA * o1;
                float az1 = pA.z + sA.z * wA * o1;
                float bx0 = pB.x + sB.x * wB * o0;
                float by0 = pB.y + sB.y * wB * o0;
                float bz0 = pB.z + sB.z * wB * o0;
                float bx1 = pB.x + sB.x * wB * o1;
                float by1 = pB.y + sB.y * wB * o1;
                float bz1 = pB.z + sB.z * wB * o1;

                ribbon.vertex(ax0, ay0, az0).color(reds[s], greens[s], blues[s], alphas[s]).endVertex();
                ribbon.vertex(ax1, ay1, az1).color(reds[s + 1], greens[s + 1], blues[s + 1], alphas[s + 1]).endVertex();
                ribbon.vertex(bx1, by1, bz1).color(reds[s + 1], greens[s + 1], blues[s + 1], alphas[s + 1]).endVertex();
                ribbon.vertex(bx0, by0, bz0).color(reds[s], greens[s], blues[s], alphas[s]).endVertex();
            }
        }

        RenderTypes.LIGHTNING2.setupRenderState();
        RenderUtil.drawAndClose(RIBBON_BUFFER.end());
        RenderTypes.LIGHTNING2.clearRenderState();
    }

    /** 兩端收窄：端點是原半徑的 35%，中間是 100%。節點太少就不收窄。 */
    public static float ribbonTaper(int index, int count) {
        if (count <= 2) {
            return 1.0F;
        }
        float t = index / (float) (count - 1);
        return 0.35F + 0.65F * Mth.sin(t * Mth.PI);
    }

    static float circle(float x, float width) {
        float num = (x / width * 2 - 1 / width);
        return Mth.sqrt(1 - num * num);
    }

    @Override
    public RenderType getRenderType(THCurvyLaser laser){
        // 改用 ray casting（ellipsoid 格式），跟直線雷射用同一個 render type
        return RenderTypes.TEST_ELLIPSOID;
        //return THBulletRenderers.getBullet2DRenderer().getTestRenderType(laser);
    }

    @Override
    public boolean shouldRender(THCurvyLaser object, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void renderHitBox(THCurvyLaser laser, Vec3 objectPos, Vec3 camPos, float partialTicks){
        //renderTHCurvedLaserHitBoxes(laser, objectPos, partialTicks, this.getFrustum());
    }

    static void renderTHCurvedLaserHitBoxes(THCurvyLaser laser, Vec3 laserPos, PoseStack poseStack, VertexConsumer vertexConsumer, float partialTicks, Frustum frustum){
        /*List<THCurvyLaser.NodeManager.LaserNode> nodes = laser.nodeManager.getAllNodes();
        for(THCurvyLaser.NodeManager.LaserNode node: nodes){
            Vec3 pos = node.getPosition();
            AABB aabb = node.getBoundingBoxForCulling().inflate(0.5D);
            if (aabb.hasNaN() || aabb.getSize() == 0.0D) {
                aabb = new AABB(pos.x() - 2.0D, pos.y() - 2.0D, pos.z() - 2.0D, pos.x() + 2.0D, pos.y() + 2.0D, pos.z() + 2.0D);
            }

            if (node.isValid() && frustum.isVisible(aabb)) {
                poseStack.pushPose();
                AABB aabb2 = node.getBoundingBox().move(-pos.x(), -pos.y(), -pos.z());
                Vec3 offsetPos = laserPos.vectorTo(node.getOffsetPosition(partialTicks));
                poseStack.translate(offsetPos.x(), offsetPos.y(), offsetPos.z());
                LevelRenderer.renderLineBox(poseStack, vertexConsumer, aabb2, 0.0F, 1.0F, 1.0F, 1.0F);
                poseStack.popPose();
            }
        }*/
    }
}
