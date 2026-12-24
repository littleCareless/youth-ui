/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.settings;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import cn.youth996.ui.R;

/** 关于页：凯酷版暂不提供在线更新，更新与反馈走 GitHub 仓库。 */
public class SettingsAboutFragment extends Fragment {

    private static final String PROJECT_PAGE = "https://github.com/littleCareless/youth-ui";

    private TextView textVersion;
    private TextView textUpdateStatus;
    private Button btnCheckUpdate;
    private Button btnFeedback;
    private Button btnRate;
    private Button btnPrivacy;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings_about, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        textVersion = view.findViewById(R.id.text_version);
        textUpdateStatus = view.findViewById(R.id.text_update_status);
        btnCheckUpdate = view.findViewById(R.id.btn_check_update);
        btnFeedback = view.findViewById(R.id.btn_feedback);
        btnRate = view.findViewById(R.id.btn_rate);
        btnPrivacy = view.findViewById(R.id.btn_privacy);
        setupVersion();
        setupListeners();
    }

    private void setupVersion() {
        String versionName = "1.1.0-k5";
        try {
            if (getContext() != null) {
                versionName = requireContext().getPackageManager()
                        .getPackageInfo(requireContext().getPackageName(), 0).versionName;
            }
        } catch (Exception ignored) {
            // 读取失败时显示内置版本号
        }
        if (textVersion != null) {
            textVersion.setText("版本 " + versionName);
        }
    }

    private void setupListeners() {
        if (btnCheckUpdate != null) {
            btnCheckUpdate.setText("查看 GitHub 仓库");
            btnCheckUpdate.setOnClickListener(v -> openProjectPage());
        }
        if (btnFeedback != null) {
            btnFeedback.setOnClickListener(v -> openProjectPage());
        }
        if (btnRate != null) {
            btnRate.setVisibility(View.GONE);
        }
        if (btnPrivacy != null) {
            btnPrivacy.setText("开源协议 Apache-2.0");
            btnPrivacy.setOnClickListener(v -> setUpdateStatus(
                    "本应用基于 YouTH996/youth-ui 修改，遵循 Apache-2.0；车辆信号尚未接入。"));
        }
    }

    private void openProjectPage() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(PROJECT_PAGE)));
        } catch (Exception e) {
            Toast.makeText(requireContext(), "无法打开浏览器，请手动访问 GitHub 仓库",
                    Toast.LENGTH_SHORT).show();
            setUpdateStatus(PROJECT_PAGE);
        }
    }

    private void setUpdateStatus(String status) {
        if (textUpdateStatus != null) {
            textUpdateStatus.setText(status);
            textUpdateStatus.setVisibility(View.VISIBLE);
        }
    }
}
