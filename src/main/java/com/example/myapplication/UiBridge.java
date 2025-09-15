package com.example.myapplication;

import android.app.Activity;
import android.widget.Button;
import android.widget.TextView;

public class UiBridge {
    private final Activity act;
    private final TextView tvChat;
    private final TextView tvClientStatus;
    private final TextView tvServerLog;
    private final Button btnSend;

    public UiBridge(Activity act, TextView tvChat, TextView tvClientStatus, TextView tvServerLog, Button btnSend) {
        this.act = act;
        this.tvChat = tvChat;
        this.tvClientStatus = tvClientStatus;
        this.tvServerLog = tvServerLog;
        this.btnSend = btnSend;
    }

    public void postChatLine(String s) {
        act.runOnUiThread(() -> {
            tvChat.append(s + "\n");
        });
    }

    public void postClientStatus(String s) {
        act.runOnUiThread(() -> {
            tvClientStatus.setText(s);
        });
    }

    public void postServerLog(String s) {
        act.runOnUiThread(() -> {
            tvServerLog.append(s + "\n");
        });
    }

    public void enableSend(boolean enable) {
        act.runOnUiThread(() -> btnSend.setEnabled(enable));
    }
}
