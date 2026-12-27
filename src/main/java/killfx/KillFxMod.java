package killfx;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.util.ActionResult;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.glfw.GLFW;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class KillFxMod implements ClientModInitializer {
    public static boolean enabled = true, players = true, mobs = true, particles = true;
    public static int effect = 0;   // 0 = случайный
    public static int quality = 1;  // 0 низкое, 1 среднее, 2 высокое

    private final Set<Integer> dead = new HashSet<>();
    private Object lastWorld;

    /** Кого ты недавно бил: на серверах игрок часто не "умирает", а сразу исчезает. */
    private static final class Hit {
        LivingEntity target;
        double x, y, z;
        int ticks = 40; // 2 секунды после удара
    }
    private final Map<Integer, Hit> hits = new HashMap<>();

    @Override
    public void onInitializeClient() {
        load();
        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Kill Effects: меню", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F4, KeyBinding.Category.MISC));
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() && entity instanceof LivingEntity l && !(l instanceof ArmorStandEntity) && l.getId() >= 0) {
                Hit h = new Hit();
                h.target = l;
                h.x = l.getX(); h.y = l.getY(); h.z = l.getZ();
                hits.put(l.getId(), h);
            }
            return ActionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) client.setScreen(new MenuScreen());
            tick(client);
        });
    }

    private void tick(MinecraftClient client) {
        if (client.world != lastWorld) {
            lastWorld = client.world;
            dead.clear();
            hits.clear();
            Effects.clear();
        }
        if (client.world == null || client.player == null || client.isPaused()) return;

        List<LivingEntity> victims = new ArrayList<>();
        Set<Integer> now = new HashSet<>();
        for (Entity e : client.world.getEntities()) {
            if (!(e instanceof LivingEntity l) || e == client.player || e instanceof ArmorStandEntity) continue;
            if (!l.isDead()) continue;
            now.add(l.getId());
            boolean wanted = l instanceof PlayerEntity ? players : mobs;
            if (enabled && wanted && !dead.contains(l.getId())
                    && l.squaredDistanceTo(client.player) < 48 * 48) victims.add(l);
        }
        dead.clear();
        dead.addAll(now);

        for (LivingEntity l : victims) {
            hits.remove(l.getId());
            Effects.start(effect, l.getX(), l.getY(), l.getZ(), l.bodyYaw, l.getHeight(), l);
            // убираем обычную модель, чтобы вместо неё играл эффект
            client.world.removeEntity(l.getId(), Entity.RemovalReason.DISCARDED);
        }
        checkHits(client);
        Effects.tick(client);
    }

    private void checkHits(MinecraftClient client) {
        for (Iterator<Map.Entry<Integer, Hit>> it = hits.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Hit> entry = it.next();
            Hit h = entry.getValue();
            LivingEntity l = h.target;
            if (dead.contains(entry.getKey())) { it.remove(); continue; }
            boolean gone = client.world.getEntityById(entry.getKey()) != l
                    || l.squaredDistanceTo(h.x, h.y, h.z) > 64   // телепортировали
                    || l.isSpectator();
            if (gone) {
                boolean wanted = l instanceof PlayerEntity ? players : mobs;
                if (enabled && wanted && client.player.squaredDistanceTo(h.x, h.y, h.z) < 16 * 16) {
                    Effects.start(effect, h.x, h.y, h.z, l.bodyYaw, l.getHeight(), l);
                }
                it.remove();
            } else {
                h.x = l.getX(); h.y = l.getY(); h.z = l.getZ();
                if (--h.ticks <= 0) it.remove();
            }
        }
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("killfx.properties");
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("enabled", "" + enabled);
        p.setProperty("players", "" + players);
        p.setProperty("mobs", "" + mobs);
        p.setProperty("particles", "" + particles);
        p.setProperty("effect", "" + effect);
        p.setProperty("quality", "" + quality);
        try (Writer w = Files.newBufferedWriter(file())) { p.store(w, "Kill Effects"); }
        catch (IOException ignored) { }
    }

    private static void load() {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file())) {
            p.load(r);
            enabled = Boolean.parseBoolean(p.getProperty("enabled", "true"));
            players = Boolean.parseBoolean(p.getProperty("players", "true"));
            mobs = Boolean.parseBoolean(p.getProperty("mobs", "true"));
            particles = Boolean.parseBoolean(p.getProperty("particles", "true"));
            effect = Math.floorMod(Integer.parseInt(p.getProperty("effect", "0")), 7);
            quality = Math.floorMod(Integer.parseInt(p.getProperty("quality", "1")), 3);
        } catch (IOException | NumberFormatException ignored) { }
    }
}
