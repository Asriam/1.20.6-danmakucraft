package com.adrian.thDanmakuCraft.world.entity.mount;

import com.adrian.thDanmakuCraft.client.renderer.entity.mount.BroomMountChargeFX;
import com.adrian.thDanmakuCraft.network.PacketHandler;
import com.adrian.thDanmakuCraft.network.packets.BroomMountMovePacket;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * 掃帚坐騎：類似鞘翅的飛行坐騎。
 *
 * <p><b>操作完全在客戶端模擬</b>（移動、碰撞、蓄力、衝刺），每一 tick 把
 * 座標 / 朝向 / 速度用 {@code BroomMountMovePacket} 送到伺服器；伺服器只做距離驗證後套用，
 * 不跑任何移動邏輯。</p>
 *
 * <ul>
 *   <li>前進 / 後退鍵：沿玩家視線方向前進 / 後退</li>
 *   <li>Shift：減速（不會下車）</li>
 *   <li>Ctrl（衝刺鍵）：加速</li>
 *   <li>按住空白：蓄力，放開衝刺（上限 {@value #MAX_CHARGE_TICKS} tick）</li>
 *   <li>X：下車</li>
 * </ul>
 */
public class BroomMount extends Entity {

    public static final int INPUT_FORWARD = 1;
    public static final int INPUT_BACKWARD = 2;
    public static final int INPUT_LEFT = 64;
    public static final int INPUT_RIGHT = 128;
    public static final int INPUT_SHIFT = 4;
    public static final int INPUT_CTRL = 8;
    public static final int INPUT_JUMP = 16;
    public static final int INPUT_DISMOUNT = 32;

    /** 蓄力上限（tick）。 */
    public static final int MAX_CHARGE_TICKS = 30;
    /** 低於這個蓄力時間放開就不會衝刺。 */
    public static final int MIN_CHARGE_TICKS = 5;

    private static final double BASE_SPEED = 0.45D;
    private static final double SHIFT_MULT = 0.45D;
    private static final double CTRL_MULT = 2.0D;
    private static final double BOOST_EXTRA = 8.4D;
    private static final double DRAG = 0.90D;

    private float rollOld = 0.0f;
    private float roll = 0.0f;

    // 以下全部是「客戶端模擬用」的狀態，不需要同步
    private int inputMask = 0;
    private int chargeTicks = 0;
    private int chargeTicksO = 0;
    private int boostTicks = 0;
    private int boostTicksO = 0;
    private int boostTicksMax = 0;
    private double boostSpeed = 0.0D;
    private boolean wasJumpHeld = false;
    private boolean fullChargePinged = false;

    public static final EntityDataAccessor<Float> CHARGE_PROGRESS = SynchedEntityData.defineId(BroomMount.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> CHARGE_PROGRESS_OLD = SynchedEntityData.defineId(BroomMount.class, EntityDataSerializers.FLOAT);

    public final THCurvyLaser.NodeManager[] nodeManager = new THCurvyLaser.NodeManager[2];
    /**
     * 伺服器專用：> 0 表示還要等幾個 tick 才補送絕對座標。
     * 一定要等到「下車那一 tick 的 ServerEntity.sendChanges() 跑完」再送，
     * 否则伺服器的 positionCodec 基準點還沒更新，客戶端套用下一個增量時會多跳一格。
     */
    private int pendingClientPositionSyncTicks = 0;

    // ---- 衝撞傷害（衝刺時撞到實體會扣血） ----
    /** 伺服器端鏡像的衝刺 tick 數（客戶端透過封包送來，伺服器用它判斷是否在衝刺）。 */
    private int boostTicksServer = 0;
    /** 這次衝刺由多少蓄力換來（0～1），決定衝撞傷害與擊退。 */
    private float boostChargeServer = 0.0F;
    /** 已經撞過的實體冷卻時間，避免每 tick 重複扣血。 */
    private final java.util.Map<java.util.UUID, Integer> ramCooldowns = new java.util.HashMap<>();
    private static final int RAM_COOLDOWN_TICKS = 20;
    private static final float RAM_BASE_DAMAGE = 3.0F;
    private static final float RAM_EXTRA_DAMAGE = 5.0F;
    private static final double RAM_HIT_RANGE = 1.25D;
    /** 衝刺開始後，騎士免疫物理攻擊的剩餘 tick（伺服器端）。 */
    private static final int RAM_IMMUNE_TICKS = 5;
    private int ramImmuneTicks = 0;

    public BroomMount(EntityType<? extends BroomMount> type, Level level) {
        super(type, level);
        for(int i=0; i<nodeManager.length; i++) {
            nodeManager[i] = new THCurvyLaser.NodeManager(null);
        }
    }

    // ---------------------------------------------------------------- 同步 / 存檔

    @Override
    protected void defineSynchedData(SynchedEntityData.@NotNull Builder builder) {
        builder.define(CHARGE_PROGRESS, 0.0f);
        builder.define(CHARGE_PROGRESS_OLD, 0.0f);
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag tag) {
    }

    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag tag) {
    }

    // ---------------------------------------------------------------- 騎乘

    public Vec3 getMotion(){
        return this.getPosition(1.0f).subtract(this.getPosition(0.0f));
    }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() {
        Entity first = this.getFirstPassenger();
        return first instanceof LivingEntity living ? living : null;
    }

    @Override
    protected boolean canAddPassenger(@NotNull Entity passenger) {
        return this.getPassengers().isEmpty();
    }

    @Override
    protected @NotNull Vec3 getPassengerAttachmentPoint(@NotNull Entity passenger, @NotNull EntityDimensions dimensions, float scale) {
        return new Vec3(0.0D, 0.75D, 0.0D);
    }

    @Override
    public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
        if (!this.level().isClientSide && this.getPassengers().isEmpty()) {
            player.startRiding(this);
            return InteractionResult.SUCCESS;
        }
        return this.level().isClientSide ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return super.isPushable();
    }

    // ---------------------------------------------------------------- tick

    public Vec3 vector3fToVec3(Vector3f vector3f){
        return new Vec3(vector3f.x,vector3f.y,vector3f.z);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            if (this.isControlledByLocalInstance()) {
                this.clientControlTick();
            }
            Matrix4f rotateMat = BroomMountChargeFX.modelRotation(this,1.0f);

            Vector3f offset = new Vector3f(0.0f,1.8f,-3.0f);
            this.nodeManager[0].updateNode(
                    BroomMountChargeFX.toModelPos(this,1.0f,rotateMat,new Vector3f(offset))
            );
            for(int i=0; i<6; i++){
                this.nodeManager[1].addNode(new THCurvyLaser.NodeManager.LaserNode(
                        BroomMountChargeFX.toModelPos(this,1.0f,rotateMat,new Vector3f(random.nextFloat(),random.nextFloat(),0.0f))));
            }
            if(this.nodeManager[1].getNodeCount() > 120) {
                for (int i=0; i<this.nodeManager[1].getNodeCount()-120;i++)
                    this.nodeManager[1].removeNode(1);
            }
            return;
        }

        // 衝刺狀態倒數（客戶端送的鏡像）+ 衝撞冷卻倒數
        if (this.boostTicksServer > 0 && --this.boostTicksServer == 0) {
            this.boostChargeServer = 0.0F;
        }
        if (this.ramImmuneTicks > 0) {
            this.ramImmuneTicks--;
        }
        if (!this.ramCooldowns.isEmpty()) {
            this.ramCooldowns.replaceAll((id, t) -> t - 1);
            this.ramCooldowns.values().removeIf(t -> t <= 0);
        }

        // 下車後補一個「絕對座標」封包給客戶端。
        // 客戶端在騎乘期間會忽略伺服器送來的增量移動封包（isControlledByLocalInstance），
        // 它的 VecDeltaCodec 基準點因此停在出生點；直接套用下一個增量會把實體拉回原點。
        // 延後 2 tick：先讓這 tick 的 sendChanges() 把伺服器端基準點推到最終位置，
        // 再送 TeleportEntity 讓客戶端重設基準點，兩邊才對得上。
        if (this.pendingClientPositionSyncTicks > 0 && --this.pendingClientPositionSyncTicks == 0) {
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.getChunkSource().broadcast(this, new ClientboundTeleportEntityPacket(this));
            }
        }

        // 伺服器：不模擬移動；沒人騎時只讓它慢慢停下
        if (this.getControllingPassenger() == null) {
            // 沒人騎就把同步的蓄力歸零：下車時剛好在蓄力、或玩家直接斷線，
            // 其他玩家那邊才不會留一個永遠轉著的環
            if (this.entityData.get(CHARGE_PROGRESS) > 0.0F || this.entityData.get(CHARGE_PROGRESS_OLD) > 0.0F) {
                this.setChargeTicks(0, 0);
            }
            Vec3 slow = this.getDeltaMovement().scale(0.8D);
            if (slow.lengthSqr() < 1.0E-6D) {
                slow = Vec3.ZERO;
            }
            this.setDeltaMovement(slow);
            this.move(MoverType.SELF, slow);
            if (slow != Vec3.ZERO) {
                this.hasImpulse = true;
            }
        }
    }

    /** 客戶端：讀按鍵 → 算速度 → 移動 → 送移動封包。 */
    private void clientControlTick() {
        this.rollOld = this.roll;
        LivingEntity controller = this.getControllingPassenger();
        if (controller == null) {
            return;
        }

        /*Vec3 velo =  this.getDeltaMovement();
        double spd = velo.length();
        this.roll = (float) (velo.yRot(controller.getYRot()*Mth.DEG_TO_RAD).x * spd) * 0.6f;*/


        // --- 下車 ---
        if ((this.inputMask & INPUT_DISMOUNT) != 0) {
            // 座標送「掃帚自己」的，不是乘客的（乘客在掃帚上方 0.75，送乘客座標會讓伺服器的掃帚浮高）
            Vec3 dm = this.getDeltaMovement();
            PacketHandler.sendBroomMountMove(
                    new BroomMountMovePacket(
                            this.getX(), this.getY(), this.getZ(),
                            controller.getYRot(), controller.getXRot(),
                            dm.x, dm.y, dm.z,
                            0, 0,
                            true,
                            0, 0.0f));
            this.inputMask &= ~INPUT_DISMOUNT;
            return;
        }

        // 記住上一 tick 的值，渲染端才能用 partialTick 插值（不然 20Hz 會一格一格跳）
        this.chargeTicksO = this.chargeTicks;
        this.boostTicksO = this.boostTicks;

        Vec3 look = controller.getLookAngle();
        boolean jumpHeld = (this.inputMask & INPUT_JUMP) != 0;

        // --- 蓄力 / 放開衝刺 ---
        if (jumpHeld) {
            this.chargeTicks = Math.min(this.chargeTicks + 1, MAX_CHARGE_TICKS);
            this.wasJumpHeld = true;
            if (this.chargeTicks >= MAX_CHARGE_TICKS && !this.fullChargePinged) {
                this.fullChargePinged = true;
                this.level().playLocalSound(this.getX(), this.getY(), this.getZ(),
                        net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.55F, 1.65F, false);
            }
            nodeManager[1].clear();
        } else if (this.wasJumpHeld) {
            if (this.chargeTicks >= MIN_CHARGE_TICKS) {
                double t = (double) this.chargeTicks / (double) MAX_CHARGE_TICKS;
                this.boostSpeed = BASE_SPEED * (1.0D + BOOST_EXTRA * t);
                this.boostTicks = 10 + this.chargeTicks;
                this.boostTicksMax = this.boostTicks;
                // 放開瞬間的衝刺音：蓄得越滿，音調越高
                this.level().playLocalSound(this.getX(), this.getY(), this.getZ(),
                        net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_LAUNCH,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        0.85F, 0.55F + 0.75F * (float) t, false);
            }
            this.chargeTicksO = 0;
            this.chargeTicks = 0;
            this.wasJumpHeld = false;
            this.fullChargePinged = false;
            nodeManager[0].initNodeList(15, this.position());
        }

        // --- 速度 ---
        double speed = BASE_SPEED;
        if ((this.inputMask & INPUT_SHIFT) != 0) {
            speed *= SHIFT_MULT;
        }
        if (!jumpHeld && (this.inputMask & INPUT_CTRL) != 0) {
            speed *= CTRL_MULT;
        }

        Vec3 velocity;
        Vec3 baseVelocity = Vec3.ZERO;
        int dir = ((this.inputMask & INPUT_FORWARD) != 0 ? 1 : 0)
                - ((this.inputMask & INPUT_BACKWARD) != 0 ? 1 : 0);
        if (dir != 0) {
            baseVelocity = look.scale(dir * speed);
        }

        int dir2 = ((this.inputMask & INPUT_LEFT) != 0 ? 1 : 0) - ((this.inputMask & INPUT_RIGHT) != 0 ? 1 : 0);
        if (dir2 != 0) {
            baseVelocity = baseVelocity.add(new Vec3(0.0f,0.0f,-1.0f).yRot(
                    -(controller.getYRot() + 90.0f) * Mth.DEG_TO_RAD)
                    .scale(dir2 * speed));

            this.roll = (float) Math.clamp(this.roll + 0.3 * Math.abs(0.7*dir2 - this.roll) * dir2, -0.7, 0.7f);
        }else {
            this.roll *= 0.8f;
        }

        if(dir == 0 && dir2 == 0 && this.boostTicks <= 0) {
            baseVelocity = this.getDeltaMovement().scale(DRAG);
        }

        if (this.boostTicks > 0) {
            velocity = baseVelocity.add(
                    look.scale(this.boostSpeed * Math.pow((double) this.boostTicks / this.boostTicksMax,2.0f))
            );
            this.boostTicks--;
        } else {
            velocity = baseVelocity;
        }

        this.setDeltaMovement(velocity);
        this.move(MoverType.SELF, velocity);

        // 朝向跟隨玩家視角
        this.setYRot(controller.getYRot());
        // 跟 BroomMountRenderer 用的乘客視角一致（整段傾角），玩家模型才能對齊
        this.setXRot(controller.getViewXRot(0.0F));

        // --- 同步到伺服器 ---
        Vec3 dm = this.getDeltaMovement();
        PacketHandler.sendBroomMountMove(
                new BroomMountMovePacket(
                        this.getX(), this.getY(), this.getZ(),
                        controller.getYRot(), controller.getXRot(),
                        dm.x, dm.y, dm.z,
                        this.chargeTicksO, this.chargeTicks,
                        false,
                        this.boostTicks, this.getBoostCharge()));
    }

    // ---------------------------------------------------------------- 狀態

    public void setInputMask(int mask) {
        this.inputMask = mask;
    }

    /**
     * 要求伺服器在下一個 tick 補送一次絕對座標（{@code ClientboundTeleportEntityPacket}）。
     *
     * <p>騎乘期間客戶端是權威端，會忽略伺服器的增量封包；下車時如果直接讓客戶端
     * 接下一個增量，它會用「出生點」當基準解碼，實體就跳回原位。補一次絕對座標
     * 可以讓客戶端的 {@code VecDeltaCodec} 重新對齊。</p>
     */
    public void scheduleClientPositionSync() {
        if (!this.level().isClientSide) {
            this.pendingClientPositionSyncTicks = 2;
        }
    }

    public int getInputMask() {
        return this.inputMask;
    }

    public int getChargeTicks() {
        return this.chargeTicks;
    }

    public float getChargeProgress() {
        return (float) this.chargeTicks / (float) MAX_CHARGE_TICKS;
    }

    public void setChargeTicks(int chargeTicksOld, int chargeTicksNew) {
        this.chargeTicksO = chargeTicksOld;
        this.chargeTicks = chargeTicksNew;
        // 伺服器端把值寫進同步資料，其他玩家的客戶端才看得到蓄力進度。
        // 客戶端呼叫時不能寫（client 寫 entityData 不會送給伺服器），所以只在伺服器做。
        if (!this.level().isClientSide) {
            this.entityData.set(CHARGE_PROGRESS_OLD, this.getChargeProgress(0.0F));
            this.entityData.set(CHARGE_PROGRESS, this.getChargeProgress(1.0F));
        }
    }

    /** 用 partialTick 插值的蓄力進度（0～1），本地模擬值。 */
    public float getChargeProgress(float partialTicks) {
        float ticks = (float) Mth.lerp(partialTicks, this.chargeTicksO, this.chargeTicks);
        return Mth.clamp(ticks / (float) MAX_CHARGE_TICKS, 0.0F, 1.0F);
    }

    /**
     * 給渲染用的蓄力進度。
     *
     * <p>自己騎的掃帚用本地模擬值（零延遲）；其他玩家的掃帚用伺服器同步過來的
     * {@link #CHARGE_PROGRESS_OLD} / {@link #CHARGE_PROGRESS} 做插值。</p>
     */
    public float getSyncedChargeProgress(float partialTicks) {
        if (this.isControlledByLocalInstance()) {
            return this.getChargeProgress(partialTicks);
        }
        return Mth.lerp(partialTicks,
                this.entityData.get(CHARGE_PROGRESS_OLD),
                this.entityData.get(CHARGE_PROGRESS));
    }

    public boolean isBoosting() {
        return this.level().isClientSide ? this.boostTicks > 0 : this.boostTicksServer > 0;
    }

    /** 衝刺進度：0 = 剛放開，1 = 衝刺結束。沒在衝刺時回傳 0。 */
    public float getBoostProgress(float partialTicks) {
        if (this.boostTicksMax <= 0) {
            return 0.0F;
        }
        float ticks = Mth.lerp(partialTicks, this.boostTicksO, this.boostTicks);
        return Mth.clamp(1.0F - ticks / (float) this.boostTicksMax, 0.0F, 1.0F);
    }

    /** 這次衝刺由多少蓄力換來（0～1），給衝擊波大小與衝撞傷害用。 */
    public float getBoostCharge() {
        if (!this.level().isClientSide) {
            return this.boostChargeServer;
        }
        if (this.boostTicksMax <= 10) {
            return 0.0F;
        }
        return Mth.clamp((this.boostTicksMax - 10) / (float) (MAX_CHARGE_TICKS / 2), 0.0F, 1.0F);
    }

    /** 伺服器端：套用客戶端送來的衝刺狀態。 */
    public void setServerBoost(int boostTicks, float boostCharge) {
        // 衝刺剛開始（0 → >0）時，給騎士 5 tick 的物理攻擊免疫
        if (this.boostTicksServer <= 0 && boostTicks > 0) {
            this.ramImmuneTicks = RAM_IMMUNE_TICKS;
        }
        this.boostTicksServer = Math.max(0, boostTicks);
        this.boostChargeServer = Mth.clamp(boostCharge, 0.0F, 1.0F);
    }

    /** 騎士目前是否處於「衝刺免疫物理攻擊」的視窗內。 */
    public boolean isRamImmune() {
        return this.ramImmuneTicks > 0;
    }

    /**
     * 伺服器端：衝刺時撞到其他生物就扣血 + 擊退。
     *
     * <p>只在伺服器執行（傷害必須權威）。用掃帚當下的速度方向當擊退方向，
     * 對玩家會尊重 PvP 設定；同一個目標撞過之後有 {@value #RAM_COOLDOWN_TICKS} tick 冷卻，
     * 不會每 tick 重複扣血。</p>
     */
    public float handleBoostCollision(Player rider) {
        if (this.level().isClientSide || this.boostTicksServer <= 0) {
            return 0.0F;
        }

        AABB box = this.getBoundingBox().inflate(RAM_HIT_RANGE);
        boolean pvp = this.level().getServer() != null && this.level().getServer().isPvpAllowed();
        float hitStrength = 0.0F;

        for (LivingEntity victim : this.level().getEntitiesOfClass(
                LivingEntity.class, box, e -> e != (Entity) this && e != rider)) {
            if (this.ramCooldowns.containsKey(victim.getUUID())) {
                continue;
            }
            if (victim instanceof Player && !pvp) {
                continue;
            }

            float charge = this.boostChargeServer;
            float damage = RAM_BASE_DAMAGE + RAM_EXTRA_DAMAGE * charge;

            Vec3 dir = this.getDeltaMovement();
            if (dir.lengthSqr() < 1.0e-4D) {
                dir = new Vec3(rider.getLookAngle().x, 0.0D, rider.getLookAngle().z).normalize();
            } else {
                dir = dir.normalize();
            }

            victim.hurt(victim.damageSources().playerAttack(rider), damage);
            victim.knockback(0.5D + 1.0D * charge, dir.x, dir.z);
            victim.hasImpulse = true;

            this.ramCooldowns.put(victim.getUUID(), RAM_COOLDOWN_TICKS);
            hitStrength = Math.max(hitStrength, charge);
        }
        return hitStrength;
    }

    /** 客戶端：撞到實體的回饋——小幅減速 + 命中音效（由伺服器命中後發封包觸發）。 */
    public void onRamHit(float strength) {
        if (!this.level().isClientSide) {
            return;
        }
        // 小幅度減速：縮短衝刺、降低衝刺速度
        this.boostSpeed *= 0.75D;
        if (this.boostTicks > 2) {
            this.boostTicks -= 3;
        }
        this.level().playLocalSound(this.getX(), this.getY(), this.getZ(),
                net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                net.minecraft.sounds.SoundSource.PLAYERS,
                1.0F, 0.85F + 0.4F * Mth.clamp(strength, 0.0F, 1.0F), false);
    }

    public float getRoll(float partialTicks) {
        return Mth.lerp(partialTicks,this.rollOld,this.roll);
    }

    public Vector3f getRotation(float  partialTicks) {
        LivingEntity passenger = this.getControllingPassenger();
        float roll = this.getRoll(partialTicks);
        if (passenger != null) {
            return new Vector3f(-passenger.getViewXRot(partialTicks) * Mth.DEG_TO_RAD,
                    -(passenger.getViewYRot(partialTicks) + 180.0f) * Mth.DEG_TO_RAD,
                    roll);
        }
        return new Vector3f(
                -this.getViewXRot(partialTicks) * Mth.DEG_TO_RAD,
                -(this.getViewYRot(partialTicks) + 180.0f) * Mth.DEG_TO_RAD,
                roll);
    }

    public Vec3 getPositionA(float partialTick){
        LivingEntity passenger = this.getControllingPassenger();
        return passenger == null ? super.getPosition(partialTick) : passenger.getPosition(partialTick);
    }

    public void setOldPosition(double x, double y, double z) {
        this.xo = x;
        this.yo = y;
        this.zo = z;
    }
    /**
     * 模型額外的俯仰（度）。蓄力時往後仰、放開衝刺時往前壓。
     *
     * <p>{@code BroomMountRenderer} 把這個角度套在模型上，{@code BroomMountChargeFX}
     * 也算同一份，特效才會跟模型黏在一起。</p>
     */
    public float getVisualLean(float partialTicks) {
        float charge = this.getSyncedChargeProgress(partialTicks);
        float boost = this.isBoosting() ? 1.0F - this.getBoostProgress(partialTicks) : 0.0F;
        return charge * 9.0F - boost * boost * 22.0F;
    }
}
