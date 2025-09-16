package club.nankai.mc.mamizou.core.events;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class SimpleEventBus implements EventBus {
    private final Map<Class<?>, List<Consumer<?>>> map = new ConcurrentHashMap<>();

    @Override
    public <T extends MamizouEvent> void register(Class<T> type, Consumer<T> listener) {
        map.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>()).add(listener);
    }

    @SuppressWarnings("unchecked")
    @Override
    public void post(MamizouEvent event) {
        if (event == null) return;
        List<Consumer<?>> handlers = map.get(event.getClass());
        if (handlers == null) return;
        for (Consumer<?> c : handlers) {
            try {
                ((Consumer<MamizouEvent>) c).accept(event);
            } catch (Exception ignored) {
            }
        }
    }
}