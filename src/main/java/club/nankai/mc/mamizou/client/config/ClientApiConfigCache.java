package club.nankai.mc.mamizou.client.config;

import club.nankai.mc.mamizou.storage.ApiConfigStorage;

/**
 * Simple client-side cache: only the Provider is needed to determine whether streaming voice is enabled
 */
public final class ClientApiConfigCache {
    private static ApiConfigStorage.Provider provider = ApiConfigStorage.Provider.OPENAI;

    private ClientApiConfigCache() {
    }

    public static void updateProvider(String name) {
        try {
            provider = ApiConfigStorage.Provider.valueOf(name);
        } catch (Exception ignored) {
            provider = ApiConfigStorage.Provider.OPENAI;
        }
    }

    public static ApiConfigStorage.Provider getProvider() {
        return provider;
    }
}