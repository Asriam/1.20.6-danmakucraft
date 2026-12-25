package com.adrian.thDanmakuCraft.world.entity;

import com.adrian.thDanmakuCraft.init.EntityInit;
import com.adrian.thDanmakuCraft.network.PacketHandler;
import com.adrian.thDanmakuCraft.network.packets.THObjectContainerPacket;
import com.adrian.thDanmakuCraft.world.danmaku.THObjectContainer;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class EntityTHObjectContainer extends Entity implements IEntityWithComplexSpawn {
    //private static final EntityDataAccessor<THObjectContainer> DATA_THOBJECT_CONTAINER = SynchedEntityData.defineId(EntityTHObjectContainer.class, MyEntityDataSerializers.THOBJECT_CONTAINER);

    private final THObjectContainer container;
    public EntityTHObjectContainer(EntityType<?> type, Level level) {
        super(type, level);
        this.container = new THObjectContainer(this);
        this.setBoundingBox(this.getContainer().getContainerBound());
    }

    public EntityTHObjectContainer(Level level, Vec3 pos) {
        this(EntityInit.ENTITY_THOBJECT_CONTAINER.get(),level);
        this.setPos(pos);
    }

    public THObjectContainer getContainer() {
        return this.container;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        //builder.define(DATA_THOBJECT_CONTAINER, new THObjectContainer(this));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> dataAccessor) {

    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        this.getContainer().onAddToWorld();
    }

    @Override
    public void tick(){
        this.getContainer().tick();
        //this.setBoundingBox(this.getContainer().getContainerBound());
        if(this.getContainer() != null && FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
            //PacketHandler.sendToAllClient(new THObjectContainerPacket(this.getContainer()));
        }
    }

    @NotNull
    public Level getLevel() {
        return this.level();
    }
    /*
    @Override
    public final EntityDimensions getDimensions(Pose pose) {
        //return EntityType.SLIME.getDimensions().scale(100.0f);
        return super.getDimensions(pose);
    }*/

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.getContainer().load(tag);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        this.getContainer().save(tag);
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        //this.container.encode(buffer);
        ByteBufOutputStream bos = new ByteBufOutputStream(buffer);
        try (GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
            FriendlyByteBuf tempBuffer = new FriendlyByteBuf(Unpooled.buffer());
            this.container.encode(tempBuffer);
            gzip.write(tempBuffer.array());
        } catch (IOException e) {
            throw new RuntimeException("Compressing failed!", e);
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        //this.container.decode(buffer);
        ByteBufInputStream bis = new ByteBufInputStream(buffer);
        try (GZIPInputStream gzip = new GZIPInputStream(bis)) {
            FriendlyByteBuf tempBuffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(gzip.readAllBytes()));
            this.container.decode(tempBuffer);
        } catch (IOException e) {
            throw new RuntimeException("Decompressing failed!",e);
        }
    }
}
