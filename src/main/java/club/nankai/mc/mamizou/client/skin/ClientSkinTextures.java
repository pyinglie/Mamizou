package club.nankai.mc.mamizou.client.skin;

import club.nankai.mc.mamizou.MamizouMod;
import club.nankai.mc.mamizou.entity.NPCEntity;
import club.nankai.mc.mamizou.skin.SkinData;
import club.nankai.mc.mamizou.skin.SkinManager;
import club.nankai.mc.mamizou.storage.NPCStorage;
import club.nankai.mc.mamizou.util.Log;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side skin loading and caching.
 * Extensions:
 * - EDIT_MODEL_OVERRIDE: render model changes (STEVE/ALEX) instantly in the editor without waiting for a save/broadcast.
 * - getEffectiveModelType priority: editor override > auto slim detection (OVERRIDES) > stored definition > default STEVE.
 * - Text clarity enhancements are not handled here; see DialogScreen.
 */
public final class ClientSkinTextures {
    private static final ResourceLocation FALLBACK_STEVE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/player/wide/steve.png");
    private static final ResourceLocation FALLBACK_ALEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/player/slim/alex.png");

    private static final Map<String, ResourceLocation> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, SkinData.ModelType> OVERRIDES = new ConcurrentHashMap<>();          // auto slim detection
    private static final Map<String, SkinData.ModelType> EDIT_MODEL_OVERRIDE = new ConcurrentHashMap<>(); // live editor switching
    private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();
    private static final boolean DEBUG_LEGACY_LOG = false;
    private static volatile boolean loggedNullOnce = false;

    private ClientSkinTextures() {
    }

    private static boolean invalid(String id) {
        if (id == null || id.isBlank()) {
            if (!loggedNullOnce) {
                Log.debug("ClientSkinTextures: encountered null/blank npcId (fallback).");
                loggedNullOnce = true;
            }
            return true;
        }
        return false;
    }

    // For editor usage: apply a live local override
    public static void setEditorModelOverride(String npcId, SkinData.ModelType model) {
        if (invalid(npcId)) return;
        if (model == null) EDIT_MODEL_OVERRIDE.remove(npcId);
        else EDIT_MODEL_OVERRIDE.put(npcId, model);
    }

    public static void clearEditorModelOverride(String npcId) {
        if (invalid(npcId)) return;
        EDIT_MODEL_OVERRIDE.remove(npcId);
    }

    public static void invalidate(String npcId) {
        if (invalid(npcId)) return;
        CACHE.remove(npcId);
        OVERRIDES.remove(npcId);
        // Do not clear editor overrides; keep the user's selection in the editor
        LOADING.remove(npcId);
    }

    public static SkinData.ModelType getEffectiveModelType(String npcId) {
        if (invalid(npcId)) return SkinData.ModelType.STEVE;
        var edit = EDIT_MODEL_OVERRIDE.get(npcId);
        if (edit != null) return edit;
        var auto = OVERRIDES.get(npcId);
        if (auto != null) return auto;
        var def = NPCStorage.get(npcId);
        if (def != null && def.skin != null) return def.skin.getModelType();
        return SkinData.ModelType.STEVE;
    }

    public static ResourceLocation getTextureFor(NPCEntity entity) {
        if (entity == null) return FALLBACK_STEVE;
        String id = entity.getNpcId();
        if (invalid(id)) return FALLBACK_STEVE;
        var loc = CACHE.get(id);
        if (loc != null) return loc;
        triggerLoad(id);
        return getEffectiveModelType(id) == SkinData.ModelType.ALEX ? FALLBACK_ALEX : FALLBACK_STEVE;
    }

    public static ResourceLocation fetchOrLoad(NPCEntity entity) {
        return getTextureFor(entity);
    }

    private static void triggerLoad(String id) {
        if (invalid(id)) return;
        if (!LOADING.add(id)) return;
        var def = NPCStorage.get(id);
        if (def == null || def.skin == null) {
            LOADING.remove(id);
            return;
        }
        SkinManager.loadSkinAsync(def.skin).thenAccept(path -> {
            if (path == null) {
                LOADING.remove(id);
                return;
            }
            Minecraft.getInstance().execute(() -> {
                try {
                    if (!Files.exists(path)) {
                        LOADING.remove(id);
                        return;
                    }
                    try (InputStream in = Files.newInputStream(path)) {
                        NativeImage raw = NativeImage.read(in);
                        if (raw == null) {
                            LOADING.remove(id);
                            return;
                        }
                        boolean legacy = raw.getWidth() == 64 && raw.getHeight() == 32;
                        NativeImage processed = legacy ? convertLegacyExact(raw) : fixPseudo64(raw);

                        boolean slim = detectSlim(processed);
                        if (def.skin.getSourceType() == SkinData.SourceType.PLAYER_NAME) {
                            SkinData.ModelType detected = slim ? SkinData.ModelType.ALEX : SkinData.ModelType.STEVE;
                            if (detected != def.skin.getModelType()) {
                                OVERRIDES.put(id, detected);
                            }
                        }
                        NativeImage copy = new NativeImage(processed.format(), processed.getWidth(), processed.getHeight(), false);
                        copy.copyFrom(processed);
                        DynamicTexture dyn = new DynamicTexture(copy);
                        ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(
                                MamizouMod.MOD_ID, "npc/" + id.toLowerCase(Locale.ROOT));
                        Minecraft.getInstance().getTextureManager().register(loc, dyn);
                        CACHE.put(id, loc);
                        if (DEBUG_LEGACY_LOG) {
                            Log.debug("Skin loaded npc={} legacy={} w={} h={} slim={}",
                                    id, legacy, copy.getWidth(), copy.getHeight(), slim);
                        }
                    }
                } catch (Exception e) {
                    Log.warn("Skin load fail npc={} ex={}", id, e.toString());
                } finally {
                    LOADING.remove(id);
                }
            });
        });
    }

    // Exact 64x32 -> 64x64 conversion
    private static NativeImage convertLegacyExact(NativeImage legacy) {
        NativeImage out = new NativeImage(legacy.format(), 64, 64, true);
        for (int y = 0; y < 32; y++)
            for (int x = 0; x < 64; x++)
                out.setPixelRGBA(x, y, legacy.getPixelRGBA(x, y));
        for (int y = 32; y < 64; y++)
            for (int x = 0; x < 64; x++) out.setPixelRGBA(x, y, 0);
        copyArea(out, 0, 16, 16, 16, 16, 48);  // Right leg -> Left leg
        copyArea(out, 40, 16, 16, 16, 32, 48); // Right arm -> Left arm
        return out;
    }

    // Pseudo 64x64 patch
    private static NativeImage fixPseudo64(NativeImage img) {
        if (img.getWidth() != 64 || img.getHeight() != 64) return img;
        if (isFullyTransparent(img, 16, 48, 16, 16)) copyArea(img, 0, 16, 16, 16, 16, 48);
        if (isFullyTransparent(img, 32, 48, 16, 16)) copyArea(img, 40, 16, 16, 16, 32, 48);
        return img;
    }

    private static boolean isFullyTransparent(NativeImage img, int sx, int sy, int w, int h) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (((img.getPixelRGBA(sx + x, sy + y) >> 24) & 0xFF) != 0) return false;
        return true;
    }

    private static void copyArea(NativeImage img, int sx, int sy, int w, int h, int dx, int dy) {
        try {
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    img.setPixelRGBA(dx + x, dy + y, img.getPixelRGBA(sx + x, sy + y));
        } catch (Exception ignored) {
        }
    }

    private static boolean detectSlim(NativeImage img) {
        if (img == null || img.getWidth() != 64 || img.getHeight() != 64) return false;
        int alpha = (img.getPixelRGBA(54, 20) >> 24) & 0xFF;
        return alpha == 0;
    }
}