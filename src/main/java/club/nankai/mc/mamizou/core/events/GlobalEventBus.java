package club.nankai.mc.mamizou.core.events;

import java.util.function.Consumer;

public final class GlobalEventBus {
    private static final EventBus BUS = new SimpleEventBus();

    private GlobalEventBus() {
    }

    public static EventBus get() {
        return BUS;
    }

    public static <T extends MamizouEvent> void register(Class<T> t, Consumer<T> l) {
        BUS.register(t, l);
    }

    public static void post(MamizouEvent e) {
        BUS.post(e);
    }
}