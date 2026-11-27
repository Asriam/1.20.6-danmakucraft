package com.adrian.thDanmakuCraft.world.danmaku;

import com.adrian.thDanmakuCraft.world.lua.ILuaValue;
import com.adrian.thDanmakuCraft.world.lua.LuaBridge;
import com.adrian.thDanmakuCraft.world.lua.LuaFunctions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.RandomSource;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.LibFunction;
import org.luaj.vm2.lib.OneArgFunction;
import org.luaj.vm2.lib.ThreeArgFunction;
import org.luaj.vm2.lib.TwoArgFunction;

/**
 * 容器層級的隨機數管理器：client / server 用同一個 seed，每個 tick 用 (seed, timer) 重新播種，
 * 所以兩邊在同一個 tick 內的隨機序列完全一致。
 */
public class RandomManager implements ILuaValue {

    private final RandomSource random = RandomSource.create();
    private long randomSeed = 0L;
    private final LuaValue luaValueForm;

    RandomManager(long randomSeed) {
        this.randomSeed = randomSeed;
        this.luaValueForm = this.ofLuaClass();
    }

    public RandomSource getRandomSource() {
        return this.random;
    }

    public long getRandomSeed() {
        return this.randomSeed;
    }

    public void setRandomSeed(long seed) {
        this.randomSeed = seed;
    }

    public void tickRandom(int timer) {
        this.random.setSeed(this.randomSeed ^ ((long) timer * 0x9E3779B97F4A7C15L));
    }

    public float nextFloat() {
        return this.random.nextFloat();
    }

    public double nextDouble() {
        return this.random.nextDouble();
    }

    public int nextInt(int bound) {
        return bound <= 0 ? 0 : this.random.nextInt(bound);
    }

    public int nextIntRange(int min, int max) {
        return min >= max ? min : min + this.random.nextInt(max - min);
    }

    public float nextFloatRange(float min, float max) {
        return min + this.random.nextFloat() * (max - min);
    }

    public double nextGaussian() {
        return this.random.nextGaussian();
    }

    public boolean nextBoolean() {
        return this.random.nextBoolean();
    }

    public float randomFloat(float min, float max) {
        return min + this.random.nextFloat() * (max - min);
    }

    public Double randomDouble(double min, double max) {
        return min + this.random.nextDouble() * (max - min);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeLong(this.randomSeed);
    }

    public void decode(FriendlyByteBuf buffer) {
        this.randomSeed = buffer.readLong();
    }

    public void save(CompoundTag tag) {
        tag.putLong("RandomSeed", this.randomSeed);
    }

    public void load(CompoundTag tag) {
        this.randomSeed = tag.contains("RandomSeed") ? tag.getLong("RandomSeed") : this.randomSeed;
    }

    // ------------------------------------------------------------------
    // Lua API
    // ------------------------------------------------------------------

    public static RandomManager checkRandomManager(LuaValue value) {
        return LuaBridge.target(value, RandomManager.class);
    }

    private static final LibFunction nextFloatFn = new OneArgFunction() {
        @Override
        public LuaValue call(LuaValue self) {
            return LuaValue.valueOf(checkRandomManager(self).nextFloat());
        }
    };

    private static final LibFunction nextDoubleFn = new OneArgFunction() {
        @Override
        public LuaValue call(LuaValue self) {
            return LuaValue.valueOf(checkRandomManager(self).nextDouble());
        }
    };

    private static final LibFunction nextGaussianFn = new OneArgFunction() {
        @Override
        public LuaValue call(LuaValue self) {
            return LuaValue.valueOf(checkRandomManager(self).nextGaussian());
        }
    };

    private static final LibFunction nextBooleanFn = new OneArgFunction() {
        @Override
        public LuaValue call(LuaValue self) {
            return LuaValue.valueOf(checkRandomManager(self).nextBoolean());
        }
    };

    private static final LibFunction nextIntFn = new TwoArgFunction() {
        @Override
        public LuaValue call(LuaValue self, LuaValue bound) {
            return LuaValue.valueOf(checkRandomManager(self).nextInt(bound.checkint()));
        }
    };

    private static final LibFunction nextIntRangeFn = new ThreeArgFunction() {
        @Override
        public LuaValue call(LuaValue self, LuaValue min, LuaValue max) {
            return LuaValue.valueOf(checkRandomManager(self).nextIntRange(min.checkint(), max.checkint()));
        }
    };

    private static final LibFunction nextFloatRangeFn = new ThreeArgFunction() {
        @Override
        public LuaValue call(LuaValue self, LuaValue min, LuaValue max) {
            return LuaValue.valueOf(checkRandomManager(self).nextFloatRange((float) min.checkdouble(), (float) max.checkdouble()));
        }
    };

    private static final LibFunction randomFloatFn = new ThreeArgFunction() {
        @Override
        public LuaValue call(LuaValue self, LuaValue min, LuaValue max) {
            return LuaValue.valueOf(checkRandomManager(self).randomFloat((float) min.checkdouble(), (float) max.checkdouble()));
        }
    };

    private static final LibFunction randomDoubleFn = new ThreeArgFunction() {
        @Override
        public LuaValue call(LuaValue self, LuaValue min, LuaValue max) {
            return LuaValue.valueOf(checkRandomManager(self).randomDouble(min.checkdouble(), max.checkdouble()));
        }
    };

    private static final LibFunction getSeedFn = new OneArgFunction() {
        @Override
        public LuaValue call(LuaValue self) {
            return LuaValue.valueOf(checkRandomManager(self).getRandomSeed());
        }
    };

    private static final LibFunction setSeedFn = new TwoArgFunction() {
        @Override
        public LuaValue call(LuaValue self, LuaValue seed) {
            checkRandomManager(self).setRandomSeed(seed.checklong());
            return LuaValue.NIL;
        }
    };

    public static LuaValue functions() {
        return LuaFunctions.create()
                .add("nextFloat", nextFloatFn)
                .add("nextDouble", nextDoubleFn)
                .add("nextGaussian", nextGaussianFn)
                .add("nextBoolean", nextBooleanFn)
                .add("nextInt", nextIntFn)
                .add("nextIntRange", nextIntRangeFn)
                .add("nextFloatRange", nextFloatRangeFn)
                .add("randomFloat", randomFloatFn)
                .add("randomDouble", randomDoubleFn)
                .add("getSeed", getSeedFn)
                .add("setSeed", setSeedFn)
                .build();
    }

    public static final LuaValue meta = ILuaValue.setMeta(functions());

    @Override
    public LuaValue getMeta() {
        return meta;
    }

    @Override
    public LuaValue ofLuaClass() {
        return LuaBridge.proxy(this);
    }

    @Override
    public LuaValue ofLuaValue() {
        return this.luaValueForm != null ? this.luaValueForm : this.ofLuaClass();
    }
}
