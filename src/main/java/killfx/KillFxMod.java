package killfx;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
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
    public static boolean enabled = true, players = true, mobs = true;
    public static int effect = 0;   // 0 = случайный
    public static int quality = 1;  // 0 низкое, 1 среднее, 2 высокое

    private final Set<Integer> dead = new HashSet<>();
    private Object lastWorld;

    @Override
    public void onInitializeClient() {
        load();
        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Kill Effects: меню", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F4, KeyBinding.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) client.setScreen(new MenuScreen());
            tick(client);
        });
    }

    private void tick(MinecraftClient client) {
        if (client.world != lastWorld) {
            lastWorld = client.world;
            dead.clear();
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
            Effects.start(effect, l.getX(), l.getY(), l.getZ(), l.bodyYaw, l.getHeight());
            // убираем обычную модель, чтобы вместо неё играл эффект
            client.world.removeEntity(l.getId(), Entity.RemovalReason.DISCARDED);
        }
        Effects.tick(client);
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("killfx.properties");
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("enabled", "" + enabled);
        p.setProperty("players", "" + players);
        p.setProperty("mobs", "" + mobs);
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
            effect = Math.floorMod(Integer.parseInt(p.getProperty("effect", "0")), 7);
            quality = Math.floorMod(Integer.parseInt(p.getProperty("quality", "1")), 3);
        } catch (IOException | NumberFormatException ignored) { }
    }
}
