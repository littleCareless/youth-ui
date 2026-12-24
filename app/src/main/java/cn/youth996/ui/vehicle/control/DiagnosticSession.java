package cn.youth996.ui.vehicle.control;

import android.content.Context;
import java.util.LinkedHashMap;
import java.util.Map;
import cn.youth996.ui.vehicle.api.KeySignal;
import cn.youth996.ui.vehicle.protocol.VehicleProtocol;
import cn.youth996.ui.vehicle.protocol.hk.Dl3cMonitor;

public final class DiagnosticSession implements AutoCloseable {
    private final VehicleProtocol protocol;
    private final Dl3cMonitor monitor;

    DiagnosticSession(Context context, VehicleProtocol protocol) {
        this.protocol = protocol;
        KeyMonitor.ensureLoaded(context);
        protocol.ensureStarted(context);
        monitor = "kia-k5-dl3-2021-cn".equals(protocol.profile().id) ? new Dl3cMonitor(context) : null;
    }

    public Map<String,String> sample() {
        Map<String,String> out = new LinkedHashMap<>();
        if (monitor != null) monitor.sample(out);
        else out.put("车辆服务", "车型不支持");
        protocol.appendDiagnostics(out);
        for (KeySignal key : KeySignal.values()) {
            KeyMonitor.KeyStats s = KeyMonitor.stats(key);
            out.put("按键 · " + key.label, "按下 " + s.downCount + "   抬起 " + s.upCount + "   长按 " + s.longCount);
        }
        out.put("未知键码", KeyMonitor.unknownCount() + " 次");
        return out;
    }

    @Override public void close() {
        if (monitor != null) monitor.close();
    }
}
