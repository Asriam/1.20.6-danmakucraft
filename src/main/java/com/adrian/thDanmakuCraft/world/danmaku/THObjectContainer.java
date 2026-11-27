package com.adrian.thDanmakuCraft.world.danmaku;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.init.THObjectInit;
import com.adrian.thDanmakuCraft.script.IScript;
import com.adrian.thDanmakuCraft.lua.LuaCore;
import com.adrian.thDanmakuCraft.lua.LuaManager;
import com.adrian.thDanmakuCraft.world.lua.LuaValueHelper;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.lua.ILuaValue;
import com.adrian.thDanmakuCraft.world.lua.LuaKeys;
import com.adrian.thDanmakuCraft.world.lua.LuaBridge;
import com.adrian.thDanmakuCraft.world.data.ISerializable;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObjectType;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.bullet.THBullet;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THLaser;
import com.adrian.thDanmakuCraft.world.entity.EntityTHObjectContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.compress.utils.Lists;
import org.luaj.vm2.LuaFunction;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.lib.*;

import javax.annotation.Nullable;
import java.util.*;

import static com.adrian.thDanmakuCraft.world.lua.LuaValueHelper.*;

public class THObjectContainer implements ITHObjectContainer, IScript, ILuaValue, ITHContainerProvider, ISerializable, LuaValueSyncedDataManager.ILuaValueSyncedData {
    private Entity hostEntity;
    private static final int MAX_OBJECT_AMOUNT_LIMIT = 10000;
    private int maxObjectAmount = 2000;
    //this.parameterManager  = new AdditionalParameterManager(this);
    private final TargetUserManager targetUserManager = new TargetUserManager(this);
    private final THObjectManager objectManager = new THObjectManager(this);
    private final TaskManager<THObjectContainer> taskManager = new TaskManager<>(this);
    //protected final LuaManager scriptManager;
    //protected final THTasker.THTaskerManager taskerManager;
    //protected final AdditionalParameterManager parameterManager;
    //this.scriptManager     = new LuaManager();
    //private final LuaValueStorageHelper luaValueStorageHelper = new LuaValueStorageHelper(this);
    private final LuaValueSyncedDataManager luaValueSyncedDataManager = new LuaValueSyncedDataManager(this);
    protected final RandomManager randomManager;
    //protected final RandomSource random = RandomSource.create();
    private String spellCardName = "";
    protected int timer = 0;
    protected int lifetime = 120;
    /** 決定性隨機種子：client / server 必須一致（由 encode/decode 同步）。 */
    //private long randomSeed = 0L;
    public AABB aabb = new AABB(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
    public AABB bound = new AABB(-60.0D,-60.0D,-60.0D,60.0D,60.0D,60.0D);
    public boolean autoRemove = true;
    public int autoRemoveLife = 1200;
    private List<Entity> entitiesInBound = Lists.newArrayList();
    private LuaValue luaValueForm;
    private LuaValue luaClass;
    private String luaClassName = "";
    private boolean isInitialized = false;
    private final List<Player> playersInBound = Lists.newArrayList();

    public boolean shouldRenderMagicAura = true;
    public boolean shouldRenderLineAura = true;
    public boolean shouldApplyBackgroundWarpEffect = true;

    public THObjectContainer(Entity hostEntity) {
        this.hostEntity = hostEntity;
        this.randomManager = new RandomManager(hostEntity != null ?
                (hostEntity.getUUID().getMostSignificantBits() ^ hostEntity.getUUID().getLeastSignificantBits()) : 0L);
        this.setMaxObjectAmount(10000);
        taskManager.canRegister = true;
        this.registerTasks();
        taskManager.canRegister = false;
        //this.luaValueForm = this.ofLuaClass();
    }

    public THObjectContainer(Entity hostEntity, String luaClassKey){
        this(hostEntity);
        this.setLuaClass(luaClassKey);
        this.scriptInit();
    }

    public void registerTasks(){
        /*this.taskManager.registerTask("test_task", new TaskManager.Task<>(120, (self, timer) ->{
            THDanmakuCraftMod.LOGGER.warn("test task!! timer:"+timer+" ggfnsdfiysdgfsangudbfygxczufggxdyufggdsfuysgyngy");
        }));*/
    }

    public void registerLuaTasks(){
        taskManager.canRegister = true;
        this.invokeScriptEvent("onRegisterTasks", this.ofLuaValue(), this.taskManager.ofLuaValue());
        taskManager.canRegister = false;
        this.taskManager.restartLazyTasks();
    }

    public void onAddToWorld(){
        //this.scriptInit();
    }

    public int getMaxObjectAmount() {
        return this.maxObjectAmount;
    }

    public void setMaxObjectAmount(int maxObjectAmount) {
        if(maxObjectAmount > MAX_OBJECT_AMOUNT_LIMIT){
            THDanmakuCraftMod.LOGGER.warn("Max object amount is too large, it will be set to {}", MAX_OBJECT_AMOUNT_LIMIT);
        }
        this.maxObjectAmount = Math.min(maxObjectAmount, MAX_OBJECT_AMOUNT_LIMIT);
    }

    public int getTimer() {
        return timer;
    }

    public void setTimer(int timer) {
        this.timer = timer;
    }

    public void setLifetime(int timer){
        this.lifetime = timer;
    }

    public int getLifetime(){
        return this.lifetime;
    }

    public boolean isInLifeTime(){
        return this.timer < this.lifetime;
    }

    public void scriptInit(){
        if(!this.isInitialized) {
            this.invokeScriptEvent("onInit", this.ofLuaValue());
            this.isInitialized = true;
        }
    }

    public void setLuaClass(String className){
        this.luaClassName = className;
        LuaValue luaClass1 = LuaCore.getInstance().getLuaClass(className);
        this.luaClass = luaClass1 == null ? LuaValue.NIL : luaClass1;
    }

    public String getLuaClassName() {
        return this.luaClassName;
    }

    public LuaValue getLuaClass(){
        if (LuaValueHelper.isNotValid(this.luaClass)) {
            LuaValue luaClass1 = LuaCore.getInstance().getLuaClass(this.getLuaClassName());
            if (luaClass1 != null && !luaClass1.isnil()) {
                this.luaClass = luaClass1;
            }else {
                return LuaValue.NIL;
            }
        }
        return this.luaClass;
    }

    //private final Map<String,LuaValue> scriptEventCache = Maps.newHashMap();
    private LuaFunction resolveScriptEvent(String eventName) {
        if(LuaValueHelper.isNotValid(this.luaClass)) {
            LuaValue luaClass1 = LuaCore.getInstance().getLuaClass(this.getLuaClassName());
            if (luaClass1 == null) {
                return null;
            }
            this.luaClass = luaClass1;
        }

        String className = this.getLuaClassName();
        LuaValue cached = LuaEventCache.getScriptEvent(className, eventName);
        if (cached != null) {
            return cached.isnil() ? null : cached.checkfunction();
        }
        LuaValue value = this.luaClass.get(LuaKeys.of(eventName));
        if (value.isfunction()) {
            LuaFunction function = value.checkfunction();
            LuaEventCache.putScriptEvent(className, eventName, function);
            return function;
        }
        LuaEventCache.putScriptEvent(className, eventName, LuaValue.NIL);
        return null;
    }

    public void invokeScriptEvent(String eventName, Varargs args) {
        LuaFunction event = this.resolveScriptEvent(eventName);
        if (event == null) return;
        try {
            event.invoke(args);
        } catch (Exception e) {
            THDanmakuCraftMod.LOGGER.error("Failed invoke script!", e);
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.sendSystemMessage(Component.literal("Failed invoke script! \n" + e.getMessage()));
            }
            this.discard();
        }
    }

    public void invokeScriptEvent(String eventName, LuaValue... args){
        if (args.length == 0) {
            this.invokeScriptEvent(eventName);
        } else {
            this.invokeScriptEvent(eventName, LuaValue.varargsOf(args));
        }
    }

    /** 無參數事件：不建立 Varargs 陣列。 */
    public void invokeScriptEvent(String eventName) {
        LuaFunction event = this.resolveScriptEvent(eventName);
        if (event == null) return;
        try {
            event.call();
        } catch (Exception e) {
            THDanmakuCraftMod.LOGGER.error("Failed invoke script!", e);
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.sendSystemMessage(Component.literal("Failed invoke script! \n" + e.getMessage()));
            }
            this.discard();
        }
    }

    public List<Player> getPlayersInBound(){
        return playersInBound;
    }

    public void tick() {
        if(this.hostEntity == null){
            THDanmakuCraftMod.LOGGER.warn("Host Entity is null!");
            return;
        }

        // 每 tick 用 (seed, timer) 重新播種 → client / server 的隨機序列完全一致
        this.randomManager.tickRandom(this.timer);

        this.targetUserManager.loadUserAndTarget(this.level());

        if (timer == 0){
            this.scriptInit();
        }
        this.setBound(this.position(),this.bound);
        this.playersInBound.clear();
        this.entitiesInBound = this.level().getEntities(this.hostEntity,this.getContainerBound()).stream().filter((entity -> {
            if (entity instanceof Player player) {this.playersInBound.add(player);}
            return !(entity.equals(this.hostEntity)) && !(entity instanceof EntityTHObjectContainer);
        })).toList();

        this.objectManager.tickTHObjects();

        if (this.timer > this.lifetime){
            if(this.timer > this.lifetime+20){
                for (THObject object : this.objectManager.getTHObjects()) {
                    object.setDead();
                }
            }
            if(this.timer > this.lifetime+40){
                this.discard();
            }
        }else {
            this.invokeScriptEvent("onTick", this.ofLuaValue());
            this.taskManager.tickTasks();
        }

        //this.objectManager.tickTHObjects();

        if(this.autoRemove) {
            if (this.objectManager.isEmpty() && --this.autoRemoveLife < 0) {
                this.discard();
                //this.getHostEntity().remove(Entity.RemovalReason.DISCARDED);
            }
        }
        this.timer++;
        this.ofLuaValue().set(LuaKeys.TIMER, LuaValue.valueOf(this.timer));
        this.ofLuaValue().set(LuaKeys.POSITION, LuaValueHelper.Vec3ToLuaValue(this.getPosition()));
        /*if (this.level().isClientSide()) {
            PacketHandler.sendToServer(new THObjectContainerPacket(this));
        }*/
    }

    public void hurtEntity(Entity entity, float damage) {
        entity.hurt(this.level().damageSources().magic(), damage);
    }

    public void setSpellCardName(String name){
        this.spellCardName = name;
    }

    public String getSpellCardName(){
        return this.spellCardName;
    }

    public String getTranslatedSpellCardName(){
        return Component.translatable(this.spellCardName).getString();
    }

    public boolean isNonSpellCard(){
        return this.spellCardName.isEmpty();
    }

    public boolean isSpellCard(){
        return !this.spellCardName.isEmpty();
    }

    public void clearObjects(){
        this.getObjectManager().clearStorage();
    }

    public Vec3 position() {
        if(this.hostEntity != null) {
            return this.hostEntity.position();
        }
        return Vec3.ZERO;
    }

    public Level level(){
        if(this.hostEntity == null){
            return Minecraft.getInstance().level;
        }
        return this.hostEntity.level();
    }

    public final void setBound(AABB boundingBox) {
        this.aabb = boundingBox;
    }

    public final void setBound(Vec3 pos, Vec3 size) {
        setBound(new AABB(
                pos.x - size.x / 2, pos.y - size.y / 2, pos.z - size.z / 2,
                pos.x + size.x / 2, pos.y + size.y / 2, pos.z + size.z / 2
        ));
    }

    public final void setBound(Vec3 pos, AABB aabb) {
        setBound(new AABB(
                pos.x + aabb.minX, pos.y + aabb.minY, pos.z + aabb.minZ,
                pos.x + aabb.maxX, pos.y + aabb.maxY, pos.z + aabb.maxZ
        ));
    }

    public final AABB getContainerBound(){
        return this.aabb;
    }

    @Override
    public RandomManager getRandomManager() {
        return this.randomManager;
    }

    public THObjectManager getObjectManager(){
        return this.objectManager;
    }

    public void setUser(Entity entity){
        this.targetUserManager.setUser(entity);
    }

    @Nullable
    public Entity getUser(){
        //THDanmakuCraftCore.LOGGER.info(""+this.targetUserManager.safeGetUser());
        return this.targetUserManager.unsafeGetUser();
    }

    public void setTarget(Entity target) {
        this.targetUserManager.setTarget(target);
    }

    @Nullable
    public Entity getTarget() {
        return this.targetUserManager.unsafeGetTarget();
    }

    public List<Entity> getEntitiesInBound(){
        return this.entitiesInBound;//this.level().getEntities(this,this.getAabb()).stream().filter((entity -> !(entity instanceof EntityTHObjectContainer))).toList();
    }

    public Entity getHostEntity(){
        return this.hostEntity;
    }

    private void setHostEntity(Entity entity){
        this.hostEntity = entity;
    }

    public void initHostEntity(Entity entity){
        if(this.hostEntity == null){
            this.setHostEntity(entity);
        }
    }

    public THObject createTHObject(Vec3 pos) {
        return new THObject(this,pos);
    }

    public THBullet createTHBullet(Vec3 pos, String style, int color) {
        return new THBullet(this, THBullet.DefaultBulletStyle.valueOf(style), THBullet.BULLET_INDEX_COLOR.getColorByIndex(color));
    }

    public THCurvyLaser createTHCurvedLaser(Vec3 pos, int color, int length, float width) {
        return new THCurvyLaser(this, pos, THBullet.BULLET_INDEX_COLOR.getColorByIndex(color),length,width);
    }

    public THLaser createTHLaser() {
        return new THLaser(this);
    }

    public void spawnTHObject(THObject object){
        object.isSpawned = true;
        if (!this.getObjectManager().contains(object)) {
            object.setContainer(this);
            this.getObjectManager().addTHObject(object);
        }
    }

    public void discard(){
        this.hostEntity.remove(Entity.RemovalReason.DISCARDED);
    }

    public <T extends THObject> T getObjectByUUID(UUID uuid) {
        for(THObject object:this.getObjectManager().getTHObjects()){
            if (object.getUUID().equals(uuid)){
                return (T) object;
            }
        }
        return null;
    }

    public <T extends THObject> T getObjectFromUUID(String uuid) {
        return this.getObjectByUUID(UUID.fromString(uuid));
    }

    public <T extends THObject> T getObjectByIndex(int index){
        if (index >= this.getObjectManager().getTHObjects().size()){
            return null;
        }
        return (T) this.getObjectManager().getTHObject(index);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(this.luaClassName);
        buffer.writeUtf(this.spellCardName);
        buffer.writeInt(this.maxObjectAmount);
        buffer.writeInt(this.timer);
        buffer.writeInt(this.lifetime);
        buffer.writeBoolean(this.isInitialized);
        //buffer.writeLong(this.randomSeed);
        this.randomManager.encode(buffer);
        this.targetUserManager.encode(buffer);
        //this.luaValueStorageHelper.encodeLuaTable(buffer, this.ofLuaValue().get("params").checktable());
        this.objectManager.encode(buffer);
        this.luaValueSyncedDataManager.encode(buffer);
        this.taskManager.encode(buffer);
        //buffer.writeInt(2666);
        //this.scriptManager.encode(buffer);
        //this.parameterManager.encode(buffer);
        //this.taskerManager.writeData(buffer);
   }

    public void decode(FriendlyByteBuf buffer) {
        this.luaClassName = buffer.readUtf();
        this.spellCardName = buffer.readUtf();
        this.maxObjectAmount = buffer.readInt();
        this.timer = buffer.readInt();
        this.lifetime = buffer.readInt();
        this.isInitialized = buffer.readBoolean();
        //this.randomSeed = buffer.readLong();
        this.randomManager.decode(buffer);
        this.targetUserManager.decode(buffer);
        //this.ofLuaValue().set("params", luaValueStorageHelper.decodeLuaTable(buffer));
        this.objectManager.decode(buffer);
        this.luaValueSyncedDataManager.decode(buffer);
        this.taskManager.decode(buffer);
        //System.out.println(buffer.readInt());
        //this.scriptManager.decode(buffer);
        //this.parameterManager.decode(buffer);
        //this.taskerManager.readData(additionalData);
        this.setBound(this.position(),this.bound);
    }

    public void save(CompoundTag tag) {
        tag.putBoolean("Inited",this.isInitialized);
        tag.putString("SpellCardName", this.spellCardName);
        tag.putInt("Timer",this.timer);
        tag.putInt("Lifetime",this.lifetime);
        //tag.putLong("RandomSeed", this.randomSeed);
        tag.putInt("MaxObjectAmount",this.maxObjectAmount);
        tag.putString("LuaClassName", luaClassName);
        tag.put("object_storage", this.objectManager.save(new CompoundTag()));
        tag.put("user_target", this.targetUserManager.save(new CompoundTag()));
        //tag.put("script",this.scriptManager.save(new CompoundTag()));
        //tag.put("parameters", this.parameterManager.save(new CompoundTag()));
        //tag.put("params", luaValueStorageHelper.saveLuaTable(this.ofLuaValue().get("params")));
        this.randomManager.save(tag);
        this.luaValueSyncedDataManager.save(tag);
        this.taskManager.save(tag);
    }

    public void load(CompoundTag tag) {
        this.isInitialized = tag.getBoolean("Inited");
        this.spellCardName = tag.getString("SpellCardName");
        this.timer = tag.contains("MaxObjectAmount") ? tag.getInt("Timer") : this.timer;
        this.lifetime = tag.contains("MaxObjectAmount") ? tag.getInt("Lifetime") : this.lifetime;
        //this.randomSeed = tag.contains("RandomSeed") ? tag.getLong("RandomSeed") : this.randomSeed;
        this.maxObjectAmount = tag.contains("MaxObjectAmount") ? tag.getInt("MaxObjectAmount") : this.maxObjectAmount;
        this.luaClassName = tag.getString("LuaClassName");
        this.objectManager.load(tag.getCompound("object_storage"));
        this.targetUserManager.load(tag.getCompound("user_target"));
        //this.scriptManager.load(tag.getCompound("script"));
        //this.parameterManager.load(tag.getCompound("parameters"));
        //this.ofLuaValue().set("params", luaValueStorageHelper.loadLuaTable(tag.getCompound("params")));
        this.randomManager.load(tag);
        this.luaValueSyncedDataManager.load(tag);
        this.taskManager.load(tag);
    }

    public void injectScript(String script) {
        //this.scriptManager.setScript(script);
    }

    @Override
    public LuaManager getScriptManager() {
        //return this.scriptManager;
        return null;
    }

    public void setPosition(Vec3 position) {
        this.hostEntity.setPos(position);
    }

    public Vec3 getPosition(){
        return this.position();
    }

    @Deprecated
    public AdditionalParameterManager getParameterManager() {
        //return this.parameterManager;
        return null;
    }

    @Override
    public LuaValueSyncedDataManager getLuaValueSyncedDataManager() {
        return this.luaValueSyncedDataManager;
    }

    public static class LuaAPI {
        private static THObjectContainer checkTHObjectContainer(LuaValue luaValue) {
            return LuaBridge.target(luaValue, THObjectContainer.class);
        }
        private static void initTHObject(THObject object, String luaClassKey, Varargs args) {
            object.setLuaClass(luaClassKey);
            object.onInitLua(args);
            object.spawn();
        }
        protected static final LibFunction setPosition = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs varargs) {
                checkTHObjectContainer(varargs.arg(1)).setPosition(LuaValueToVec3(varargs.arg(2)));
                return LuaValue.NIL;
            }
        };
        private static final LibFunction getMaxObjectAmount = new OneArgFunction() {

            @Override
            public LuaValue call(LuaValue luaValue) {
                return LuaValue.valueOf(checkTHObjectContainer(luaValue).getMaxObjectAmount());
            }
        };
        private static final LibFunction getPosition = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue) {
                return Vec3ToLuaValue(checkTHObjectContainer(luaValue).getPosition());
            }
        };
        private static final LibFunction getTimer = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue) {
                return LuaValue.valueOf(checkTHObjectContainer(luaValue).getTimer());
            }
        };
        private static final LibFunction setTimer = new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue, LuaValue luaValue1) {
                checkTHObjectContainer(luaValue).setTimer(luaValue1.checkint());
                return LuaValue.NIL;
            }
        };
        private static final LibFunction clearObjects = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue) {
                checkTHObjectContainer(luaValue).clearObjects();
                return LuaValue.NIL;
            }
        };
        private static final LibFunction createTHObject = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs varargs) {
                String luaClassKey = ILuaValue.getLuaClassName(varargs.arg(2));
                THObject object = checkTHObjectContainer(varargs.arg(1)).createTHObject(LuaValueToVec3(varargs.arg(4)));
                initTHObject(object, luaClassKey, varargs.arg(3).checktable().unpack());
                return object.ofLuaValue();
            }
        };
        private static final LibFunction createTHBullet = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs varargs) {
                String luaClassKey = ILuaValue.getLuaClassName(varargs.arg(2));
                THBullet bullet = checkTHObjectContainer(varargs.arg(1)).createTHBullet(
                        LuaValueToVec3(varargs.arg(4)),
                        varargs.arg(5).checkjstring(),
                        varargs.arg(6).checkint());
                initTHObject(bullet, luaClassKey, varargs.arg(3).checktable().unpack());
                return bullet.ofLuaValue();
            }
        };
        private static final LibFunction createTHCurvedLaser = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs varargs) {
                String luaClassKey = ILuaValue.getLuaClassName(varargs.arg(2));
                Vec3 pos = LuaValueToVec3(varargs.arg(4));
                int colorIndex = varargs.arg(5).checkint();
                int length = varargs.arg(6).checkint();
                float width = varargs.arg(7).tofloat();
                THCurvyLaser laser = checkTHObjectContainer(varargs.arg(1)).createTHCurvedLaser(pos, colorIndex, length, width);
                initTHObject(laser, luaClassKey, varargs.arg(3).checktable().unpack());
                return laser.ofLuaValue();
            }
        };
        private static final LibFunction createTHLaser = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs varargs) {
                String luaClassKey = ILuaValue.getLuaClassName(varargs.arg(2));
                THLaser laser = checkTHObjectContainer(varargs.arg(1)).createTHLaser();
                initTHObject(laser, luaClassKey, varargs.arg(3).checktable().unpack());
                return laser.ofLuaValue();
            }
        };
        private static final LibFunction getUser = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue) {
                return EntityToLuaValue(checkTHObjectContainer(luaValue).getUser());
            }
        };
        private static final LibFunction getTarget = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue) {
                return EntityToLuaValue(checkTHObjectContainer(luaValue).getTarget());
            }
        };
    /*private static final LibFunction getParameterManager = new OneArgFunction(){
        @Override
        public LuaValue call(LuaValue luaValue) {
            THObjectContainer container = checkTHObjectContainer(luaValue);
            return container.getParameterManager().ofLuaValue();
        }
    };*/
        private static final LibFunction discard = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue) {
                checkTHObjectContainer(luaValue).discard();
                return LuaValue.NIL;
            }
        };
        public static THObjectType<?> checkObjectType(LuaValue luaValue) {
            if (luaValue.isuserdata()) {
                return (THObjectType<?>) luaValue.checkuserdata();
            }

            if (luaValue.isstring()) {
                return THObjectType.getValue(ResourceLocationUtil.thdanmakucraft(luaValue.checkjstring()));
            }

            return null;
        }
        private static final LibFunction newTHObject = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs varargs) {
                LuaValue luaClass = varargs.arg(2);
                String luaClassKey = ILuaValue.getLuaClassName(luaClass);
                THObjectType<?> thobject_type = checkObjectType(luaClass.get("thobject_type"));
                if (thobject_type == null) {
                    thobject_type = THObjectInit.TH_OBJECT.get();
                }
                THObject object = thobject_type.create(checkTHObjectContainer(varargs.arg(1)));
                initTHObject(object, luaClassKey, varargs.subargs(1).subargs(1));
                return object.ofLuaValue();
            }
        };
        private static final LibFunction setSpellCardName = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs varargs) {
                checkTHObjectContainer(varargs.arg(1)).setSpellCardName(varargs.arg(2).checkjstring());
                return LuaValue.NIL;
            }
        };
        private static final LibFunction setLifetime = new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue0, LuaValue luaValue) {
                checkTHObjectContainer(luaValue0).setLifetime(luaValue.checkint());
                return LuaValue.NIL;
            }
        };
        private static final LibFunction getLifetime = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue0) {
                return LuaValue.valueOf(checkTHObjectContainer(luaValue0).getLifetime());
            }
        };
        protected static final LibFunction isClientSide = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue0) {
                return LuaValue.valueOf(checkTHObjectContainer(luaValue0).level().isClientSide());
            }
        };
        private static final LibFunction getPlayersInBound = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue0) {
                List<Player> players = checkTHObjectContainer(luaValue0).getPlayersInBound();
                if (players.isEmpty()) return LuaValue.NIL;
                LuaValue playerTable = LuaValue.tableOf();
                int index = 1;
                for (Player player : players) {
                    playerTable.set(index, EntityToLuaValue(player));
                    index++;
                }
                return playerTable;
            }
        };

        private static final LibFunction getEntitiesInBound = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue0) {
                List<Entity> entities = checkTHObjectContainer(luaValue0).getEntitiesInBound();
                if (entities.isEmpty()) return LuaValue.NIL;
                LuaValue playerTable = LuaValue.tableOf();
                int index = 1;
                for (Entity entity : entities) {
                    playerTable.set(index, EntityToLuaValue(entity));
                    index++;
                }
                return playerTable;
            }
        };

        private static final LibFunction setMaxObjectAmount = new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue luaValue0,  LuaValue luaValue1) {
                checkTHObjectContainer(luaValue0).setMaxObjectAmount(luaValue1.checkint());
                return LuaValue.NIL;
            }
        };

        private static LuaValue functions() {
            LuaValue library = LuaValue.tableOf();
            library.set("setPosition", setPosition);
            library.set("getMaxObjectAmount", getMaxObjectAmount);
            library.set("getPosition", getPosition);
            //library.set( "setTimer", setTimer);
            library.set("getTimer", getTimer);
            library.set("getUser", getUser);
            library.set("getTarget", getTarget);
            library.set("clearObjects", clearObjects);
            library.set("createTHObject", createTHObject);
            library.set("createTHBullet", createTHBullet);
            library.set("createTHCurvedLaser", createTHCurvedLaser);
            library.set("createTHLaser", createTHLaser);
            //library.set("getParameterManager", getParameterManager);
            library.set("discard", discard);
            library.set("newTHObject", newTHObject);
            library.set("setSpellCardName", setSpellCardName);
            library.set("setLifetime", setLifetime);
            library.set("getLifetime", getLifetime);
            library.set("isClientSide", isClientSide);
            library.set("getPlayersInBound", getPlayersInBound);
            library.set("getEntitiesInBound", getEntitiesInBound);
            library.set("setMaxObjectAmount", setMaxObjectAmount);
            library.set("synchronize",LuaValueSyncedDataManager.ILuaValueSyncedData.synchronize);
            return library;
        }
    }

    public void initLuaValue() {
        this.luaValueForm = this.ofLuaClass();
        this.invokeScriptEvent("onConstruct", this.luaValueForm);
        this.registerLuaTasks();
    }

    public static final LuaValue meta = ILuaValue.setMeta(LuaAPI.functions());
    @Override
    public LuaValue ofLuaClass() {
        LuaValue library = LuaValue.tableOf();
        library.setmetatable(this.getMeta());
        //fields
        library.set("isTHObjectContainer", LuaValue.TRUE);
        library.set("class", this.getLuaClass());
        library.set("type", "thobject_container");
        library.set("source", LuaValue.userdataOf(this));
        //library.set("parameterManager", this.getParameterManager().ofLuaValue());
        //library.set("autosave", this.luaValueSyncedDataManager.ofLuaValue());
        library.set("taskManager", this.taskManager.ofLuaValue());
        library.set("random", this.randomManager.ofLuaValue());
        library.set("timer",this.timer);
        //library.set("params", LuaValue.tableOf());
        return library;
    }

    public LuaValue getMeta(){
        return meta;
    }

    @Override
    public LuaValue ofLuaValue() {
        if (this.luaValueForm == null) {
            this.initLuaValue();
        }
        return luaValueForm;
    }

    @Override
    public ITHObjectContainer getContainer() {
        return this;
    }
}
