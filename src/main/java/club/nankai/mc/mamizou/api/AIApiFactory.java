package club.nankai.mc.mamizou.api;

import club.nankai.mc.mamizou.storage.ApiConfigStorage.ApiConfig;
import club.nankai.mc.mamizou.storage.ApiConfigStorage.Provider;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * 工厂：根据配置创建具体 AI 客户端。
 * （保持不变，只调整注释）
 */
public final class AIApiFactory {
    private static final HttpClient SHARED = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private AIApiFactory() {
    }

    public static AIApiClient create(ApiConfig config) {
        if (config == null) return new OpenAIApiClient(SHARED);
        if (config.provider == Provider.COZE) return new CozeApiClient(SHARED);
        return new OpenAIApiClient(SHARED);
    }
}