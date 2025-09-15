package com.example.myapplication;

import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.*;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private LinearLayout panelClient, panelServer;
    private TextView tvClientStatus, tvChat, tvServerLog, tvServerIp;
    private EditText etIp, etMsg;
    private Button btnConnect, btnSend, btnTabClient, btnTabServer, btnStartServer;

    private ServerThread serverThread;
    private ClientThread clientThread;
    private UiBridge ui;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        ui = new UiBridge(this, tvChat, tvClientStatus, tvServerLog, btnSend);

        btnTabClient.setOnClickListener(v -> {
            panelClient.setVisibility(View.VISIBLE);
            panelServer.setVisibility(View.GONE);
        });
        btnTabServer.setOnClickListener(v -> {
            panelServer.setVisibility(View.VISIBLE);
            panelClient.setVisibility(View.GONE);
        });

        btnStartServer.setOnClickListener(v -> startServerSafe());
        btnConnect.setOnClickListener(v -> new Thread(this::connectClientSafe).start());

        btnSend.setOnClickListener(v -> {
            if (clientThread == null) return;
            String msg = etMsg.getText().toString();
            if (TextUtils.isEmpty(msg)) return;
            new Thread(() -> clientThread.sendMessage(msg)).start();
            etMsg.setText("");
        });

        if (TextUtils.isEmpty(etIp.getText())) {
            etIp.setText(NetUtils.host() + ":" + NetUtils.port());
        }
    }

    private void bindViews() {
        panelClient   = findViewById(R.id.panelClient);
        panelServer   = findViewById(R.id.panelServer);
        tvClientStatus = findViewById(R.id.tvClientStatus);
        tvChat         = findViewById(R.id.tvChat);
        tvServerLog    = findViewById(R.id.tvServerLog);
        tvServerIp     = findViewById(R.id.tvServerIp);
        etIp           = findViewById(R.id.etIp);
        etMsg          = findViewById(R.id.etMsg);
        btnConnect     = findViewById(R.id.btnConnect);
        btnSend        = findViewById(R.id.btnSend);
        btnTabClient   = findViewById(R.id.btnTabClient);
        btnTabServer   = findViewById(R.id.btnTabServer);
        btnStartServer = findViewById(R.id.btnStartServer);
    }

    private void startServerSafe() {
        if (serverThread == null) {
            serverThread = new ServerThread(ui);
            serverThread.start();
            runOnUiThread(() -> {
                tvServerIp.setText("IP: 10.0.2.15  Port: 6000");
                ui.postServerLog("Server is listening to 0.0.0.0:6000");
            });
        } else {
            ui.postServerLog("Server already started");
        }
    }

    private void connectClientSafe() {
        String raw = etIp.getText().toString().trim();
        String host = NetUtils.host();
        int port = NetUtils.port();

        if (!TextUtils.isEmpty(raw)) {
            int idx = raw.indexOf(':');
            if (idx > 0 && idx < raw.length() - 1) {
                host = raw.substring(0, idx).trim();
                try {
                    port = Integer.parseInt(raw.substring(idx + 1).trim());
                } catch (NumberFormatException ignored) {}
            } else {
                host = raw;
            }
        }

        // Ник по умолчанию: модель устройства
        String nick = "user-" + (Build.MODEL != null ? Build.MODEL.replaceAll("\\s+","_") : "android");

        if (clientThread != null) {
            clientThread.closeConn();
            clientThread = null;
        }
        clientThread = new ClientThread(host, port, ui, nick);
        clientThread.start();
        ui.postClientStatus("Connecting to " + host + ":" + port + " as " + nick + " …");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (clientThread != null) { clientThread.closeConn(); clientThread = null; }
        if (serverThread != null) { serverThread.shutdown(); serverThread = null; }
    }
}
