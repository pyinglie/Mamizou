package club.nankai.mc.mamizou.client.gui;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 管理当前打开的对话界面。
 * <p>
 * 新增：
 * - NEVER_REOPEN 集：防止在玩家主动关闭(ESC)且 AI 回复尚未完成时，AIResponsePacket 再次自动打开窗口。
 * 做法：DialogScreen 在 onClose() 若仍有 pending 请求则调用 suppressAutoOpen(npcId)。
 * ClientNetworkHandler 在收到响应且找不到已打开窗口时，若被标记抑制则直接忽略。
 */
public final class DialogScreens {
    private static final Map<String, DialogScreen> OPEN = new HashMap<>();
    private static final Set<String> NEVER_REOPEN = new HashSet<>();

    private DialogScreens() {
    }

    public static void register(DialogScreen screen) {
        OPEN.put(screen.getNpcId(), screen);
    }

    public static void unregister(DialogScreen screen) {
        if (screen != null) OPEN.remove(screen.getNpcId());
    }

    public static DialogScreen get(String npcId) {
        return OPEN.get(npcId);
    }

    public static void suppressAutoOpen(String npcId) {
        if (npcId != null && !npcId.isBlank()) NEVER_REOPEN.add(npcId);
    }

    public static boolean consumeSuppression(String npcId) {
        return NEVER_REOPEN.remove(npcId);
    }
}