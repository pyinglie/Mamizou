package club.nankai.mc.mamizou.core.events;

import java.util.function.Consumer;

public interface EventBus {
    <T extends MamizouEvent> void register(Class<T> type, Consumer<T> listener);

    void post(MamizouEvent event);
}