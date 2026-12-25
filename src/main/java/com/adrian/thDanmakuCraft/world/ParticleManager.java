package com.adrian.thDanmakuCraft.world;

import com.google.common.collect.Lists;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class ParticleManager<T extends ParticleManager.Particle> {
    public final List<T> particles = Lists.newArrayList();

    public ParticleManager() {}

    public void tick(){
        final List<T> discardList =  Lists.newArrayList();
        for(var particle : particles){
            particle.tick();
            if(particle.removeFlag){
                discardList.add(particle);
            }
        }
        for(var discard : discardList){
            particles.remove(discard);
        }
    }

    public void addParticle(T particle) {
        this.particles.add(particle);
    }

    public void removeParticle(int index) {
        this.particles.remove(index);
    }

    public void clear() {
        this.particles.clear();
    }

    public List<T> getAllParticles() {
        return this.particles;
    }

    public int particleCount(){
        return this.particles.size();
    }

    public static class Particle {
        public double x, y, z;
        public double xOld, yOld, zOld;
        public double vx, vy, vz;
        public float alpha = 1.0f;
        public int tickCount = 0;
        public int lifeTime;
        protected boolean removeFlag = false;
        private final @Nullable ParticleTickFactory factory;

        public Particle(Vec3 pos, int lifeTime, @Nullable ParticleTickFactory factory) {
            this.initPosition(pos);
            this.factory = factory;
            this.lifeTime = lifeTime;
        }

        public Particle(Vec3 pos, int lifeTime) {
            this(pos, lifeTime, null);
        }

        public void initPosition(Vec3 pos) {
            this.setPosition(pos);
            this.setOldPosition(pos);
        }

        public void setPosition(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public void setPosition(Vec3 pos) {
            this.setPosition(pos.x, pos.y, pos.z);
        }

        public void setOldPosition(double x, double y, double z) {
            this.xOld = x;
            this.yOld = y;
            this.zOld = z;
        }

        public void setOldPosition(Vec3 pos) {
            this.setOldPosition(pos.x, pos.y, pos.z);
        }

        public void updateOldPosition() {
            this.xOld = this.x;
            this.yOld = this.y;
            this.zOld = this.z;
        }

        public Vec3 getPosition(float partialTick) {
            return new Vec3(xOld, yOld, zOld).lerp(new Vec3(x, y, z), partialTick);
        }

        public void setVelocity(double x, double y, double z) {
            this.vx = x;
            this.vy = y;
            this.vz = z;
        }

        public void setVelocity(Vec3 velocity) {
            this.setVelocity(velocity.x, velocity.y, velocity.z);
        }

        public void tick(){
            this.updateOldPosition();
            if (this.factory != null) {
                this.factory.tick(this);
            }
            if(this.tickCount > this.lifeTime) {
                this.remove();
            }
            this.x += this.vx;
            this.y += this.vy;
            this.z += this.vz;
            this.tickCount++;
        }

        public void remove(){
            this.removeFlag = true;
        }

        public interface ParticleTickFactory {
            void tick(Particle particle);
        }
    }
}
