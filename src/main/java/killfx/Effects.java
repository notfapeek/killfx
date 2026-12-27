package killfx;

import net.minecraft.block.Blocks;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.particle.*;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Все эффекты сделаны из частиц: это дёшево для FPS. */
public final class Effects {
    private static final List<Fx> ACTIVE = new ArrayList<>();
    private static final Random R = new Random();
    private static int budget;
    private static int nextId = -1000000;

    private static final ParticleEffect ICE = dust(0x9FE8FF, 1f);
    private static final ParticleEffect ICE_CHUNK = new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.ICE.getDefaultState());
    private static final ParticleEffect BURNT = dust(0x1A1512, 1f);
    private static final ParticleEffect CHERRY = dust(0x5A0614, 1.2f);
    private static final ParticleEffect DARK = dust(0x240207, 1.4f);
    private static final ParticleEffect MEAT = new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.getDefaultState());
    private static final ParticleEffect VOID = dust(0x05000A, 2.2f);
    private static final ParticleEffect RING = dust(0x8A2BE2, 1f);
    private static final ParticleEffect STEEL = dust(0xE8F0FF, 0.7f);
    private static final ParticleEffect HILT = dust(0x8B0000, 0.8f);
    private static final ParticleEffect BODY = dust(0x555560, 1f);
    private static final ParticleEffect IRIS = dust(0xB00020, 1.3f);

    private static ParticleEffect dust(int rgb, float size) {
        return new DustParticleEffect(rgb, size);
    }

    private static final class Fx {
        int type, age;
        LivingEntity dummy, src;
        final List<LivingEntity> pieces = new ArrayList<>();
        final List<LivingEntity> chunks = new ArrayList<>();
        LivingEntity prop;
        double x, y, z, h, sin, cos;
        final List<double[]> body = new ArrayList<>(); // {вбок, вверх, вперёд}
    }

    public static void clear() { ACTIVE.clear(); }

    /** Манекен: копия жертвы, которую видишь только ты. */
    private static LivingEntity makeDummy(LivingEntity src, double x, double y, double z, float yaw) {
        MinecraftClient c = MinecraftClient.getInstance();
        LivingEntity d;
        if (src instanceof AbstractClientPlayerEntity p) {
            SkinTextures skin = p.getSkin();
            GameProfile profile = new GameProfile(UUID.randomUUID(), "", p.getGameProfile().properties());
            d = new OtherClientPlayerEntity(c.world, profile) {
                @Override
                public SkinTextures getSkin() { return skin; }
            };
        } else {
            EntityType<?> type = src == null ? EntityType.ZOMBIE : src.getType();
            if (!(type.create(c.world, SpawnReason.COMMAND) instanceof LivingEntity l)) return null;
            d = l;
        }
        if (src != null) {
            for (EquipmentSlot slot : EquipmentSlot.values()) d.equipStack(slot, src.getEquippedStack(slot).copy());
        }
        d.setId(nextId--);
        d.refreshPositionAndAngles(x, y, z, yaw, 0);
        turn(d, yaw);
        d.setNoGravity(true);
        d.setSilent(true);
        c.world.addEntity(d);
        return d;
    }

    private static void turn(LivingEntity d, float yaw) {
        d.setYaw(yaw);
        d.bodyYaw = yaw;
        d.headYaw = yaw;
    }

    private static void removeDummy(Fx f) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (f.dummy != null && c.world != null) c.world.removeEntity(f.dummy.getId(), Entity.RemovalReason.DISCARDED);
        f.dummy = null;
    }

    private static void scale(LivingEntity d, double value) {
        EntityAttributeInstance a = d.getAttributeInstance(EntityAttributes.SCALE);
        if (a != null) a.setBaseValue(Math.max(0.07, value));
    }

    private static void removePieces(Fx f) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world != null) {
            for (LivingEntity d : f.pieces) c.world.removeEntity(d.getId(), Entity.RemovalReason.DISCARDED);
        }
        f.pieces.clear();
    }

    /** Анимации манекена и взрывы частиц. */
    private static void animate(MinecraftClient c, Fx f) {
        LivingEntity d = f.dummy;
        double mid = f.h * 0.5 + 0.7;
        if (d != null) {
            switch (f.type) {
                case 1 -> { // дрожит от холода и заваливается
                    d.setPosition(d.getX() + rnd(0.03), d.getY(), d.getZ() + rnd(0.03));
                    d.deathTime = Math.max(0, f.age - 17);
                }
                case 2 -> { // горит и сжимается в пепел
                    d.setOnFire(true);
                    d.hurtTime = 10;
                    scale(d, 1 - Math.max(0, f.age - 18) / 14.0);
                }
                case 3 -> d.hurtTime = 10; // краснеет
                case 4 -> { // крутится и уменьшается в дыре
                    d.deathTime = Math.min(10, f.age / 3);
                    scale(d, 1 - Math.max(0, f.age - 15) / 27.0);
                }
                case 5 -> { // удар, затем падает
                    if (f.age >= 9 && f.age < 19) d.hurtTime = 10;
                    d.deathTime = Math.max(0, Math.min(14, f.age - 14));
                }
                default -> scale(d, 1 - Math.max(0, f.age - 30) / 20.0);
            }
        }
        // вспышка в момент разрушения
        if (f.type == 1 && f.age == 25 || f.type == 2 && f.age == 30 || f.type == 3 && f.age == 15) {
            add(c, f, ParticleTypes.EXPLOSION, 0, mid, 0, 0, 0, 0);
            ParticleEffect e = f.type == 1 ? ICE_CHUNK : f.type == 2 ? ParticleTypes.LAVA : MEAT;
            for (int i = 0; i < 40; i++) add(c, f, e, rnd(0.6), mid + rnd(0.6), rnd(0.6), rnd(2), rnd(2), rnd(2));
        }
        if (!f.pieces.isEmpty()) {
            double t = f.age - 15;
            if (t > 35) { removePieces(f); return; }
            for (int i = 0; i < f.pieces.size(); i++) {
                LivingEntity piece = f.pieces.get(i);
                double a = i * Math.PI * 2 / f.pieces.size(), r = Math.min(t, 16) * 0.11;
                double up = Math.max(0, mid + t * 0.14 - t * t * 0.012);
                piece.setPosition(f.x + Math.cos(a) * r, f.y + up, f.z + Math.sin(a) * r);
                piece.hurtTime = 10;
                piece.deathTime = (int) Math.min(20, t);
                world(c, CHERRY, piece.getX(), piece.getY() + 0.2, piece.getZ(), 0, 0, 0);
            }
        }
    }

    /** Предмет в воздухе (на невидимой стойке): виден даже без частиц. */
    private static LivingEntity item(MinecraftClient c, Item item, double x, double y, double z, double size) {
        ArmorStandEntity a = new ArmorStandEntity(c.world, x, y - 1.7 * size, z);
        a.setInvisible(true);
        a.setNoGravity(true);
        a.equipStack(EquipmentSlot.HEAD, new ItemStack(item));
        scale(a, size);
        a.setId(nextId--);
        c.world.addEntity(a);
        return a;
    }

    private static void place(LivingEntity a, double x, double y, double z, double size, float yaw) {
        scale(a, size);
        a.setPosition(x, y - 1.7 * size, z);
        turn(a, yaw);
    }

    private static void removeProps(Fx f) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world != null) {
            for (LivingEntity a : f.chunks) c.world.removeEntity(a.getId(), Entity.RemovalReason.DISCARDED);
            if (f.prop != null) c.world.removeEntity(f.prop.getId(), Entity.RemovalReason.DISCARDED);
        }
        f.chunks.clear();
        f.prop = null;
    }

    /** Осколки, пепел, куски, чёрная дыра, меч и глаз. */
    private static void props(MinecraftClient c, Fx f) {
        int burst = switch (f.type) { case 1 -> 25; case 2 -> 30; case 3 -> 15; default -> -1; };
        double mid = f.h * 0.5 + 0.7;
        if (f.age == burst) {
            Item item = f.type == 1 ? Items.ICE : f.type == 2 ? Items.GRAY_CONCRETE_POWDER : Items.NETHER_WART_BLOCK;
            for (int i = 0; i < 12; i++) {
                Item part = item;
                if (f.type == 3) {
                    // голова, мясо, кости и кровавые куски
                    EntityType<?> t = f.src == null ? EntityType.ZOMBIE : f.src.getType();
                    Item head = t == EntityType.ZOMBIE ? Items.ZOMBIE_HEAD
                            : t == EntityType.SKELETON ? Items.SKELETON_SKULL
                            : t == EntityType.CREEPER ? Items.CREEPER_HEAD : Items.PLAYER_HEAD;
                    part = i == 0 ? head : i % 3 == 0 ? Items.BONE : i % 3 == 1 ? Items.BEEF : Items.NETHER_WART_BLOCK;
                }
                f.chunks.add(item(c, part, f.x, f.y + mid, f.z, f.type == 3 && i == 0 ? 0.9 : f.type == 3 ? 0.5 : 0.3));
            }
        }
        if (!f.chunks.isEmpty()) {
            double t = f.age - burst;
            for (int i = 0; i < f.chunks.size(); i++) {
                double a = i * 2.4, r = Math.min(t, 14) * (0.05 + 0.012 * (i % 5));
                double up = Math.max(0.05, mid + (i % 4) * 0.3 - 0.45 + t * 0.08 - t * t * 0.01);
                double size = f.type == 2 ? 0.22 : f.type == 3 ? (i == 0 ? 0.9 : 0.5) : 0.3;
                place(f.chunks.get(i), f.x + Math.cos(a) * r, f.y + up, f.z + Math.sin(a) * r, size, (float) (i * 40 + t * 9));
            }
        }
        if (f.type < 4) return;
        if (f.age == 0) {
            Item item = f.type == 4 ? Items.BLACK_CONCRETE : f.type == 5 ? Items.IRON_SWORD : Items.ENDER_EYE;
            f.prop = item(c, item, f.x, f.y - 3, f.z, 0.1);
        }
        if (f.prop == null) return;
        if (f.age >= 56) { removeProps(f); return; }
        double grow = Math.min(1, f.age / 10.0) * Math.min(1, (56 - f.age) / 10.0);
        if (f.type == 4) {
            place(f.prop, f.x, f.y + f.h + 0.6, f.z, 1.1 * grow, f.age * 18);
        } else if (f.type == 6) {
            float yaw = c.player == null ? 0 : c.player.getYaw() + 180;
            place(f.prop, f.x, f.y + f.h + 1.2, f.z, 1.6 * grow, yaw);
        } else {
            double fwd = Math.min(0.1, -2.5 + f.age * 0.3);
            double down = Math.max(0, f.age - 24) / 30.0 * (f.h + 0.3);
            float yaw = (float) Math.toDegrees(Math.atan2(f.sin, f.cos)) + 90;
            place(f.prop, f.x - f.sin * fwd, f.y + f.h * 0.55 - down, f.z + f.cos * fwd, 1.0, yaw);
        }
    }

    private static void moveDummy(Fx f) {
        if (f.dummy == null) return;
        int end = switch (f.type) { case 1 -> 25; case 2 -> 30; case 3 -> 15; case 4 -> 40; case 5 -> 58; default -> 48; };
        if (f.age >= end) { removeDummy(f); return; }
        double up = 0;
        if (f.type <= 3) {
            // как в видео: жертва всплывает вверх и только потом разрушается
            up = Math.min(1.0, f.age / (double) end) * 0.7;
            if (f.type == 3) turn(f.dummy, f.dummy.getYaw() + 12);
        } else if (f.type == 4) {
            double k = Math.max(0, (f.age - 10) / 30.0);
            up = (f.h + 0.6 - f.h * 0.5) * k;
            turn(f.dummy, f.dummy.getYaw() + (float) (k * 60));
        } else if (f.type == 5) {
            up = -Math.max(0, f.age - 24) / 30.0 * (f.h + 0.3);
        } else if (f.type == 6) {
            double k = Math.max(0, (f.age - 18) / 30.0);
            up = (f.h + 1.2 - f.h * 0.5) * k * k;
        }
        f.dummy.setPosition(f.x, f.y + up, f.z);
    }

    public static void start(int type, double x, double y, double z, float yaw, float height) {
        start(type, x, y, z, yaw, height, null);
    }

    public static void start(int type, double x, double y, double z, float yaw, float height, LivingEntity src) {
        if (ACTIVE.size() >= 6) {
            Fx old = ACTIVE.remove(0);
            removeDummy(old);
            removePieces(old);
            removeProps(old);
        }
        Fx f = new Fx();
        f.type = type == 0 ? 1 + R.nextInt(6) : type;
        f.x = x; f.y = y; f.z = z;
        f.h = Math.max(0.6, Math.min(height, 3.0));
        f.sin = Math.sin(Math.toRadians(yaw));
        f.cos = Math.cos(Math.toRadians(yaw));
        int n = new int[]{50, 90, 140}[KillFxMod.quality];
        for (int i = 0; i < n; i++) {
            double k = R.nextDouble(), s, u;
            if (k < 0.2)      { s = rnd(0.13); u = 0.75 + R.nextDouble() * 0.25; } // голова
            else if (k < 0.55){ s = rnd(0.13); u = 0.38 + R.nextDouble() * 0.37; } // торс
            else if (k < 0.72){ s = (R.nextBoolean() ? 0.2 : -0.2) + rnd(0.04); u = 0.4 + R.nextDouble() * 0.33; } // руки
            else              { s = (R.nextBoolean() ? 0.07 : -0.07) + rnd(0.05); u = R.nextDouble() * 0.38; } // ноги
            f.body.add(new double[]{s * f.h, u * f.h, rnd(0.07) * f.h});
        }
        f.src = src;
        f.dummy = makeDummy(src, x, y, z, yaw);
        ACTIVE.add(f);
    }

    public static void tick(MinecraftClient c) {
        budget = new int[]{200, 400, 700}[KillFxMod.quality]; // лимит частиц за тик
        for (Iterator<Fx> it = ACTIVE.iterator(); it.hasNext(); ) {
            Fx f = it.next();
            moveDummy(f);
            animate(c, f);
            props(c, f);
            switch (f.type) {
                case 1 -> ice(c, f);
                case 2 -> fire(c, f);
                case 3 -> gore(c, f);
                case 4 -> blackHole(c, f);
                case 5 -> katana(c, f);
                default -> eye(c, f);
            }
            if (++f.age > 60) { removeDummy(f); removePieces(f); removeProps(f); it.remove(); }
        }
    }

    // 1. Заморозка и раскол
    private static void ice(MinecraftClient c, Fx f) {
        if (f.age == 0) sound(c, f, SoundEvents.BLOCK_GLASS_PLACE, 0.6f);
        if (f.age < 25) {
            if (f.age % 3 == 0) statue(c, f, ICE, 1);
            add(c, f, ParticleTypes.SNOWFLAKE, rnd(0.5), R.nextDouble() * f.h, rnd(0.5), 0, 0, 0);
        } else if (f.age == 25) {
            sound(c, f, SoundEvents.BLOCK_GLASS_BREAK, 0.8f);
            for (double[] p : f.body) {
                add(c, f, ICE_CHUNK, p[0], p[1], p[2], p[0] * 2, 0.2, p[2] * 2);
                add(c, f, ParticleTypes.ITEM_SNOWBALL, p[0], p[1], p[2], 0, 0, 0);
            }
        }
    }

    // 2. Сгорает до пепла
    private static void fire(MinecraftClient c, Fx f) {
        if (f.age == 0) sound(c, f, SoundEvents.ITEM_FIRECHARGE_USE, 0.8f);
        if (f.age < 30) {
            if (f.age % 3 == 0) statue(c, f, BURNT, 1);
            for (int i = 0; i < f.body.size(); i += 7) {
                double[] p = f.body.get((i + f.age) % f.body.size());
                add(c, f, ParticleTypes.FLAME, p[0], p[1], p[2], 0, 0.03, 0);
            }
            if (f.age % 5 == 0) add(c, f, ParticleTypes.LAVA, 0, f.h * 0.5, 0, 0, 0, 0);
        } else if (f.age == 30) {
            sound(c, f, SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.7f);
            for (double[] p : f.body) {
                add(c, f, ParticleTypes.WHITE_ASH, p[0], p[1], p[2], 0, -0.05, 0);
                add(c, f, ParticleTypes.ELECTRIC_SPARK, p[0], p[1], p[2], rnd(0.5), R.nextDouble() * 0.5, rnd(0.5));
            }
        } else if (f.age < 50) {
            double drop = 1 - (f.age - 30) / 20.0;
            for (int i = 0; i < f.body.size(); i += 4) {
                double[] p = f.body.get(i);
                add(c, f, BURNT, p[0] * 1.5, p[1] * drop, p[2] * 2, 0, 0, 0);
            }
            add(c, f, ParticleTypes.LARGE_SMOKE, rnd(0.3), 0.1, rnd(0.3), 0, 0.02, 0);
        }
    }

    // 3. Распад на кровавые куски, вишнёвая кровь
    private static void gore(MinecraftClient c, Fx f) {
        if (f.age < 15) {
            if (f.age % 3 == 0) statue(c, f, BODY, 1);
            for (int i = 0; i < 6; i++) add(c, f, CHERRY, rnd(0.2), R.nextDouble() * f.h * 0.8, rnd(0.15), 0, 0, 0);
            return;
        }
        if (f.age == 15) sound(c, f, SoundEvents.ENTITY_SLIME_SQUISH, 0.6f);
        double t = f.age - 15;
        // 6 кусков: голова, торс, две руки, две ноги
        double[][] parts = {{0, .88}, {0, .55}, {-.22, .6}, {.22, .6}, {-.08, .2}, {.08, .2}};
        for (int i = 0; i < parts.length; i++) {
            double ang = i * Math.PI / 3, spread = Math.min(t, 14) * 0.07;
            double s = parts[i][0] * f.h + Math.cos(ang) * spread;
            double w = Math.sin(ang) * spread;
            double u = Math.max(0.05, parts[i][1] * f.h + t * 0.12 - t * t * 0.012);
            if (t < 30) {
                for (int j = 0; j < 4; j++) add(c, f, j == 0 ? DARK : CHERRY, s + rnd(0.08), u + rnd(0.08), w + rnd(0.08), 0, 0, 0);
                add(c, f, MEAT, s, u, w, 0, 0, 0);
            }
        }
        for (int i = 0; i < 8; i++) add(c, f, i % 3 == 0 ? DARK : CHERRY, rnd(1.0), 0.03, rnd(1.0), 0, 0, 0);
    }

    // 4. Чёрная дыра
    private static void blackHole(MinecraftClient c, Fx f) {
        if (f.age == 0) sound(c, f, SoundEvents.BLOCK_PORTAL_TRIGGER, 1.4f);
        double cy = f.h + 0.6;
        double size = Math.min(1, f.age / 10.0) * (f.age > 45 ? Math.max(0, (55 - f.age) / 10.0) : 1);
        if (f.age < 55) {
            for (int i = 0; i < 6; i++) add(c, f, VOID, rnd(0.18 * size), cy + rnd(0.18 * size), rnd(0.18 * size), 0, 0, 0);
            for (int i = 0; i < 20; i++) {
                double a = i * Math.PI / 10 + f.age * 0.35;
                add(c, f, RING, Math.cos(a) * 0.8 * size, cy + Math.sin(a) * 0.15 * size, Math.sin(a) * 0.8 * size, 0, 0, 0);
            }
        }
        if (f.age < 40 && f.age % 2 == 0) {
            double k = Math.max(0, (f.age - 10) / 30.0), a = k * k * 8;
            for (double[] p : f.body) {
                double s = p[0] * (1 - k), w = p[2] * (1 - k);
                add(c, f, BODY, s * Math.cos(a) - w * Math.sin(a), p[1] + (cy - p[1]) * k, s * Math.sin(a) + w * Math.cos(a), 0, 0, 0);
            }
        }
        if (f.age == 55) {
            sound(c, f, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 0.5f);
            for (int i = 0; i < 80; i++) add(c, f, ParticleTypes.REVERSE_PORTAL, 0, cy, 0, rnd(0.3), rnd(0.3), rnd(0.3));
        }
    }

    // 5. Катана в спину, на колени и вниз
    private static void katana(MinecraftClient c, Fx f) {
        double sink = Math.max(0, f.age - 32) / 25.0 * f.h;
        double kneel = Math.min(1, Math.max(0, (f.age - 14) / 10.0));
        if (f.age % 2 == 0) {
            for (double[] p : f.body) {
                double u = p[1] / f.h, up = p[1], fwd = p[2];
                if (u < 0.38) { up *= 1 - 0.75 * kneel; if (u < 0.19) fwd -= 0.25 * f.h * kneel; }
                else up -= 0.28 * f.h * kneel;
                if (up - sink > 0) add(c, f, BODY, p[0], up - sink, fwd, 0, 0, 0);
            }
            // клинок летит сзади и проходит насквозь
            double tip = Math.min(0.7, -2.5 + f.age * 0.3);
            double y = f.h * (0.62 - 0.28 * kneel) - sink;
            if (y > 0) {
                for (double d = 0; d < 1.4; d += 0.08) add(c, f, STEEL, 0, y, tip - d, 0, 0, 0);
                for (double d = -0.15; d <= 0.15; d += 0.05) add(c, f, HILT, d, y, tip - 1.4, 0, 0, 0);
                for (double d = 1.45; d < 1.8; d += 0.07) add(c, f, HILT, 0, y, tip - d, 0, 0, 0);
            }
        }
        if (f.age == 9) {
            sound(c, f, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f);
            add(c, f, ParticleTypes.SWEEP_ATTACK, 0, f.h * 0.6, 0, 0, 0, 0);
            for (int i = 0; i < 25; i++) add(c, f, CHERRY, rnd(0.2), f.h * 0.6 + rnd(0.2), 0.3 + rnd(0.3), 0, 0, 0);
        }
        if (f.age > 30) for (int i = 0; i < 8; i++) add(c, f, VOID, rnd(0.5), 0.03, rnd(0.5), 0, 0, 0);
    }

    // 6. Глаз забирает жертву, она тянет руку к тебе
    private static void eye(MinecraftClient c, Fx f) {
        if (f.age == 0) sound(c, f, SoundEvents.ENTITY_ENDERMAN_STARE, 0.6f);
        if (f.age == 20) sound(c, f, SoundEvents.ENTITY_WARDEN_HEARTBEAT, 1f);
        double cy = f.h + 1.2;
        double open = Math.min(1, f.age / 10.0) * (f.age > 48 ? Math.max(0, (58 - f.age) / 10.0) : 1);
        if (f.age % 2 != 0 || f.age > 58) return;
        for (int i = -10; i <= 10; i++) { // веки
            double s = i / 10.0, v = 0.45 * open * (1 - s * s);
            add(c, f, VOID, s, cy + v, 0, 0, 0, 0);
            add(c, f, VOID, s, cy - v, 0, 0, 0, 0);
        }
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI / 7;
            add(c, f, IRIS, Math.cos(a) * 0.25, cy + Math.sin(a) * 0.25 * open, 0, 0, 0, 0);
        }
        add(c, f, VOID, 0, cy, 0, 0, 0, 0);
        if (f.age > 48 || c.player == null) return;

        double k = Math.max(0, (f.age - 18) / 30.0);
        for (double[] p : f.body) {
            add(c, f, BODY, p[0] * (1 - k), p[1] + (cy - p[1]) * k * k, p[2] * (1 - k), 0, 0, 0);
        }
        // рука, протянутая в сторону твоего персонажа
        double sy = f.h * 0.7 + (cy - f.h * 0.7) * k * k;
        Vec3d from = new Vec3d(f.x, f.y + sy, f.z);
        Vec3d dir = c.player.getEyePos().subtract(from).normalize();
        for (double d = 0.1; d < 1.2 * (1 - k * 0.6); d += 0.08) {
            Vec3d p = from.add(dir.multiply(d));
            world(c, BODY, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    private static void statue(MinecraftClient c, Fx f, ParticleEffect e, int step) {
        for (int i = 0; i < f.body.size(); i += f.dummy != null ? 3 : step) {
            double[] p = f.body.get(i);
            add(c, f, e, p[0], p[1], p[2], 0, 0, 0);
        }
    }

    /** side / up / fwd: координаты относительно жертвы с учётом поворота. */
    private static void add(MinecraftClient c, Fx f, ParticleEffect e, double side, double up, double fwd,
                            double vx, double vy, double vz) {
        if (e == BODY && f.dummy != null) return;
        world(c, e, f.x - f.cos * side - f.sin * fwd, f.y + up, f.z - f.sin * side + f.cos * fwd, vx, vy, vz);
    }

    private static void world(MinecraftClient c, ParticleEffect e, double x, double y, double z,
                              double vx, double vy, double vz) {
        if (KillFxMod.particles && budget-- > 0) c.world.addParticleClient(e, true, true, x, y, z, vx, vy, vz);
    }

    private static void sound(MinecraftClient c, Fx f, SoundEvent s, float pitch) {
        c.world.playSoundClient(f.x, f.y, f.z, s, SoundCategory.PLAYERS, 0.8f, pitch, false);
    }

    private static double rnd(double a) { return (R.nextDouble() * 2 - 1) * a; }
}
