package com.adrian.thDanmakuCraft.world.danmaku;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.RandomSource;

public class RandomManager {

    private final RandomSource random = RandomSource.create();
    private long randomSeed = 0L;

    RandomManager(long randomSeed) {
        this.randomSeed = randomSeed;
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

    public void tickRandom(int timer){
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
        return min + this.random.nextFloat()  * (max - min);
    }

    public Double randomDouble(double min, double max) {
        return min + this.random.nextDouble()  * (max - min);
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

    public void load(CompoundTag tag){
        this.randomSeed = tag.contains("RandomSeed") ? tag.getLong("RandomSeed") : this.randomSeed;
    }
}
