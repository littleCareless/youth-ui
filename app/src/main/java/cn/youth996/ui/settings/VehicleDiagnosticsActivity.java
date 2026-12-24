package cn.youth996.ui.settings;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import cn.youth996.ui.vehicle.control.DiagnosticSession;
import cn.youth996.ui.vehicle.control.VehicleController;

/** A foreground-only, read-only monitor. No raw Android logs or device identifiers. */
public final class VehicleDiagnosticsActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final ArrayDeque<String> history = new ArrayDeque<>();
    private DiagnosticSession session;
    private Map<String,String> previous;
    private volatile int epoch;
    private TextView heading, body;
    private ScrollView scroll;
    private Button toggle;
    private boolean changes;
    private String snapshot = "", pending;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setFitsSystemWindows(true);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff101821);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(bar);
        button(bar, "返回").setOnClickListener(v -> finish());
        heading = new TextView(this);
        heading.setTextSize(18);
        heading.setTextColor(0xff84decf);
        heading.setText("车辆诊断 · 正在读取");
        bar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        toggle = button(bar, "变化记录");
        toggle.setOnClickListener(v -> {
            changes = !changes;
            toggle.setText(changes ? "实时信号" : "变化记录");
            scroll.scrollTo(0, 0);
            render();
        });
        button(bar, "车速与能源授权").setOnClickListener(v -> requestPermissions(new String[]{
                "android.car.permission.CAR_SPEED", "android.car.permission.CAR_ENERGY"}, 10));
        button(bar, "导出").setOnClickListener(v -> export());
        scroll = new ScrollView(this);
        body = new TextView(this);
        body.setTextSize(18);
        body.setTextColor(Color.WHITE);
        body.setLineSpacing(pad, 1);
        body.setPadding(pad, pad, pad, pad);
        body.setBackgroundColor(0xff192735);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private Button button(ViewGroup parent, String title) {
        Button b = new Button(this);
        b.setText(title);
        parent.addView(b);
        return b;
    }

    @Override protected void onStart() {
        super.onStart();
        int token = ++epoch;
        previous = null;
        snapshot = "";
        heading.setText("车辆诊断 · 正在读取");
        render();
        main.postDelayed(stale, 5000);
        worker.execute(() -> {
            if (token != epoch) return;
            session = VehicleController.get(this).openDiagnostics(this);
            sample(token);
        });
    }

    private void sample(int token) {
        if (token != epoch) return;
        Map<String,String> values = session.sample();
        main.post(() -> {
            if (token != epoch) return;
            main.removeCallbacks(stale);
            main.postDelayed(stale, 5000);
            String time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
            heading.setText("车辆诊断  ·  " + time);
            StringBuilder text = new StringBuilder("仅停车核对  ·  固件映射待实车验证  ·  按键为累计次数\n");
            for (Map.Entry<String,String> entry : values.entrySet()) {
                String name = entry.getKey(), value = entry.getValue();
                String line = name + "　　 " + value;
                text.append(line).append('\n');
                if (previous != null && !value.equals(previous.get(name))) {
                    history.addFirst(time + "  " + line);
                    if (history.size() > 200) history.removeLast();
                }
            }
            previous = values;
            snapshot = text.toString();
            render();
            worker.schedule(() -> sample(token), 1, TimeUnit.SECONDS);
        });
    }

    private final Runnable stale = () -> {
        heading.setText("车辆诊断 · 采样超时");
        snapshot = "";
        render();
    };

    private void render() {
        String text = changes ? (history.isEmpty() ? "等待信号变化…" : android.text.TextUtils.join("\n", history)) : snapshot;
        if (!text.contentEquals(body.getText())) body.setText(text);
    }

    private void export() {
        if (snapshot.isEmpty()) {
            toast("等待有效快照后再导出");
            return;
        }
        pending = "凯酷桌面 1.2.0-k5  " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT)
                .format(new Date()) + "\n" + snapshot + "\n最近变化（新到旧）\n" + android.text.TextUtils.join("\n", history);
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "K5-" + System.currentTimeMillis() + ".txt");
        try {
            startActivityForResult(save, 11);
        } catch (android.content.ActivityNotFoundException e) {
            save(null);
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == 11 && result == RESULT_OK && data != null && data.getData() != null) save(data.getData());
        else if (code == 11) pending = null;
    }

    private void save(android.net.Uri uri) {
        String report = pending;
        pending = null;
        if (report == null) {
            toast("记录已过期，请重新导出");
            return;
        }
        worker.execute(() -> {
            File dir = getExternalFilesDir(null);
            File file = new File(dir, "K5-" + System.currentTimeMillis() + ".txt");
            try (OutputStream stream = uri != null ? getContentResolver().openOutputStream(uri, "wt")
                    : dir != null ? new FileOutputStream(file) : null) {
                if (stream == null) throw new java.io.IOException();
                stream.write(report.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                toast("保存失败，请检查存储空间和目录权限");
                return;
            }
            toast(uri == null ? "已保存到 " + file : "诊断记录已保存");
        });
    }

    private void toast(String message) {
        main.post(() -> Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show());
    }

    @Override protected void onStop() {
        ++epoch;
        main.removeCallbacks(stale);
        worker.execute(() -> {
            if (session != null) session.close();
            session = null;
        });
        super.onStop();
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
