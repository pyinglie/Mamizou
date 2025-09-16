package club.nankai.mc.mamizou.client.task;

import club.nankai.mc.mamizou.network.packet.RequestTaskLogPacket;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 客户端触发请求任务日志的辅助工具。
 * TODO: 后续可在 KeyMapping 或命令中调用 requestAndOpen()。
 */
public final class TaskLogClient {
    private TaskLogClient() {
    }

    public static void requestAndOpen() {
        if (Minecraft.getInstance().player == null) return;
        PacketDistributor.sendToServer(new RequestTaskLogPacket());
        // 界面将于收到快照包时打开
    }
}