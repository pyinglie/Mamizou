package club.nankai.mc.mamizou.storage;

import club.nankai.mc.mamizou.api.model.ChatMessage;
import club.nankai.mc.mamizou.util.ConfigPaths;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ConversationStorage {
    private ConversationStorage() {
    }

    public static List<ChatMessage> load(String npcId, UUID player) {
        Path path = ConfigPaths.conversations(npcId, player);
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                ChatMessage[] arr = JsonUtils.GSON.fromJson(r, ChatMessage[].class);
                List<ChatMessage> list = new ArrayList<>();
                if (arr != null) {
                    for (ChatMessage m : arr) list.add(m);
                }
                return list;
            } catch (Exception ignored) {
            }
        }
        return new ArrayList<>();
    }

    public static void save(String npcId, UUID player, List<ChatMessage> history) {
        Path path = ConfigPaths.conversations(npcId, player);
        try (Writer w = Files.newBufferedWriter(path)) {
            JsonUtils.GSON.toJson(history, w);
        } catch (Exception ignored) {
        }
    }

    public static void delete(String npcId, UUID player) {
        Path path = ConfigPaths.conversations(npcId, player);
        try {
            Files.deleteIfExists(path);
        } catch (Exception ignored) {
        }
    }
}