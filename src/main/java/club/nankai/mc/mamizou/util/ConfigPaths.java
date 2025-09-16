package club.nankai.mc.mamizou.util;

import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public final class ConfigPaths {
    private static final String ROOT = "mamizou";

    private ConfigPaths() {
    }

    public static Path root() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve(ROOT);
        ensure(dir);
        return dir;
    }

    public static Path conversations(String npcId, UUID player) {
        Path dir = root().resolve("conversations").resolve(npcId);
        ensure(dir);
        return dir.resolve(player.toString() + ".json");
    }

    public static Path apiConfig() {
        Path dir = root();
        ensure(dir);
        return dir.resolve("api_config.json");
    }

    public static Path tasks() {
        Path dir = root();
        ensure(dir);
        return dir.resolve("tasks.json");
    }

    public static Path playerProgress(UUID player) {
        Path dir = root().resolve("player_progress");
        ensure(dir);
        return dir.resolve(player.toString() + ".json");
    }

    public static Path skins() {
        Path dir = root().resolve("skins");
        ensure(dir);
        return dir;
    }

    public static Path skinCache() {
        Path dir = root();
        ensure(dir);
        return dir.resolve("skin_cache.json");
    }

    public static Path npcs() {
        Path dir = root();
        ensure(dir);
        return dir.resolve("npcs.json");
    }

    private static void ensure(Path dir) {
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                Log.debug("Created config directory: {}", dir);
            }
        } catch (Exception e) {
            Log.error("Failed to create config directory {}: {}", dir, e.toString());
        }
    }
}

