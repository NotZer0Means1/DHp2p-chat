package com.example.myapplication;

import android.os.Build;
import android.util.Log;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class ClientThread extends Thread {
    private static final String TAG = "ClientThread";

    private final String host;
    private final int port;
    private final UiBridge ui;
    private final String nickname;

    private volatile Socket socket;
    private volatile BufferedReader in;
    private volatile BufferedWriter out;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private Crypto.Handshake hs;

    private final ExecutorService sendExecutor = Executors.newSingleThreadExecutor();

    public ClientThread(String host, int port, UiBridge ui) {
        this(host, port, ui, defaultNick());
    }

    public ClientThread(String host, int port, UiBridge ui, String nickname) {
        this.host = sanitizeHost((host == null || host.trim().isEmpty()) ? NetUtils.host() : host.trim());
        this.port = (port <= 0) ? NetUtils.port() : port;
        this.ui   = ui;
        this.nickname = (nickname == null || nickname.trim().isEmpty()) ? defaultNick() : nickname.trim();
    }

    private static String defaultNick() {
        return "user-" + (Build.MODEL != null ? Build.MODEL.replaceAll("\\s+","_") : "android");
    }

    private static String sanitizeHost(String h) {
        if (h.startsWith("http://")) h = h.substring(7);
        if (h.startsWith("https://")) h = h.substring(8);
        int slash = h.indexOf('/');
        if (slash > 0) h = h.substring(0, slash);
        return h.trim();
    }

    @Override public void run() {
        try {
            ui.postClientStatus("Connecting to " + host + ":" + port + " …");
            socket = new Socket(host, port);
            socket.setTcpNoDelay(true);
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));

            // DH рукопожатие
            hs = Crypto.clientHandshake(in, out);
            connected.set(true);
            ui.enableSend(true);
            ui.postClientStatus("Connected, key is set");

            String line;
            while (running.get() && (line = in.readLine()) != null) {
                try {
                    byte[] plain = Crypto.decryptLine(line, hs);
                    String json = new String(plain, "UTF-8");
                    String[] pair = parseFromBody(json);
                    if (pair != null) {
                        ui.postChatLine(pair[0] + ": " + pair[1]);
                    } else {
                        ui.postChatLine(json); // если пришёл не наш формат, показываем сыро
                    }
                } catch (Exception ex) {
                    Log.e(TAG, "decrypt", ex);
                    ui.postChatLine("[error] decrypt: " + ex.getClass().getSimpleName());
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "client", e);
            ui.postClientStatus("[error] connect: " + e.getClass().getSimpleName() + " — " + safeMsg(e));
        } finally {
            connected.set(false);
            ui.enableSend(false);
            closeQuiet(in); closeQuiet(out); closeQuiet(socket);
            sendExecutor.shutdownNow();
            ui.postClientStatus("Connection is closed");
        }
    }

    public void sendMessage(String msgUtf8) {
        if (msgUtf8 == null || msgUtf8.isEmpty()) return;
        sendExecutor.execute(() -> doSend(msgUtf8));
    }

    private void doSend(String msgUtf8) {
        if (!connected.get()) { ui.postChatLine("[error] send: not connected"); return; }
        if (out == null)       { ui.postChatLine("[error] send: writer is null"); return; }
        if (hs == null)        { ui.postChatLine("[error] send: handshake not ready"); return; }

        try {
            String json = toChatJson(nickname, msgUtf8);
            String frame = Crypto.encryptLine(json.getBytes("UTF-8"), hs);
            synchronized (this) {
                out.write(frame); out.write("\n"); out.flush();
            }
            ui.postChatLine("Me (" + nickname + "): " + msgUtf8);
        } catch (Exception e) {
            Log.e(TAG, "send", e);
            ui.postChatLine("[error] send: " + e.getClass().getSimpleName() + " — " + safeMsg(e));
        }
    }

    // ====== простейший JSON без внешних библиотек ======
    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
    private static String toChatJson(String from, String body) {
        return "{\"type\":\"chat\",\"from\":\"" + esc(from) + "\",\"body\":\"" + esc(body) + "\"}";
    }
    /** Возвращает [from, body] или null, если не распознали. */
    private static String[] parseFromBody(String json) {
        try {
            int i1 = json.indexOf("\"from\":\""); if (i1 < 0) return null; i1 += 8;
            int i2 = json.indexOf("\"", i1); if (i2 < 0) return null; String from = json.substring(i1, i2);
            int j1 = json.indexOf("\"body\":\"", i2); if (j1 < 0) return null; j1 += 8;
            int j2 = json.indexOf("\"", j1); if (j2 < 0) return null; String body = json.substring(j1, j2);
            return new String[]{unesc(from), unesc(body)};
        } catch (Exception e) { return null; }
    }
    private static String unesc(String s) {
        return s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    public void closeConn() {
        running.set(false);
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        sendExecutor.shutdownNow();
    }

    private static String safeMsg(Throwable t) { String m = t.getMessage(); return (m == null) ? "" : m; }
    private static void closeQuiet(Closeable c) { try { if (c != null) c.close(); } catch (IOException ignored) {} }
}
