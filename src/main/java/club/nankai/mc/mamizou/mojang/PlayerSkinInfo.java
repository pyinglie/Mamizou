package club.nankai.mc.mamizou.mojang;

/**
 * Simple DTO for Mojang skin information.
 * The 'slim' field is currently a placeholder (always false); it may be updated later
 * after parsing metadata or performing image detection.
 */
public final class PlayerSkinInfo {
    private final String skinUrl;
    private final String capeUrl;
    private final boolean slim;

    public PlayerSkinInfo(String skinUrl, String capeUrl, boolean slim) {
        this.skinUrl = skinUrl;
        this.capeUrl = capeUrl;
        this.slim = slim;
    }

    public String getSkinUrl() {
        return skinUrl;
    }

    public String getCapeUrl() {
        return capeUrl;
    }

    public boolean isSlim() {
        return slim;
    }

    @Override
    public String toString() {
        return "PlayerSkinInfo{" +
                "skinUrl='" + skinUrl + '\'' +
                ", capeUrl='" + capeUrl + '\'' +
                ", slim=" + slim +
                '}';
    }
}