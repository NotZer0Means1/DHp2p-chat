package com.example.myapplication;

import android.util.Log;

import java.io.*;
import java.net.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class ServerThread extends Thread {
    private static final String TAG = "ServerThread";

    private final UiBridge ui;
    private volatile boolean running = true;
    private ServerSocket server;

    // Все активные клиенты
    private final CopyOnWriteArrayList<Handler> clients = new CopyOnWriteArrayList<>();

    public ServerThread(UiBridge ui) { this.ui = ui; }

    @Override public void run() {
        try {
            server = new ServerSocket(6000, 50, InetAddress.getByName("0.0.0.0"));
            log("Listening to 0.0.0.0:6000");
            while (running) {
                Socket s = server.accept();
                s.setTcpNoDelay(true);
                Handler h = new Handler(this, s);
                clients.add(h);
                log("Client connected: " + s.getInetAddress() + " (amount: " + clients.size() + ")");
                h.start();
            }
        } catch (IOException e) {
            Log.e(TAG, "server error", e);
            log("[error] " + e.getMessage());
        } finally {
            closeQuiet(server);
            log("Server stopped");
        }
    }

    public void shutdown() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) {}
        for (Handler h : clients) h.closeQuietly();
        clients.clear();
    }

    /** Рассылаем всем, кроме отправителя. */
    void broadcast(byte[] plain, Handler from) {
        for (Handler h : clients) {
            if (h == from) continue;
            h.sendPlain(plain);
        }
    }

    void removeClient(Handler h) {
        clients.remove(h);
        log("Client disconnected (amount: " + clients.size() + ")");
    }

    private void log(String s) { if (ui != null) ui.postServerLog(s); }
    private static void closeQuiet(Closeable c) { try { if (c != null) c.close(); } catch (IOException ignored) {} }

    /** Обработчик одного клиента. */
    static class Handler extends Thread {
        private final ServerThread serverRef;
        private final Socket s;
        private BufferedReader in;
        private BufferedWriter out;
        private Crypto.Handshake hs;

        Handler(ServerThread ref, Socket s) { this.serverRef = ref; this.s = s; }

        @Override public void run() {
            try {
                in  = new BufferedReader(new InputStreamReader(s.getInputStream()));
                out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream()));

                hs = Crypto.serverHandshake(in, out);

                String line;
                while ((line = in.readLine()) != null) {
                    try {
                        byte[] plain = Crypto.decryptLine(line, hs);
                        // Отправляем всем остальным
                        serverRef.broadcast(plain, this);
                    } catch (Exception ex) {
                        break; // ошибка расшифровки — закрываем
                    }
                }
            } catch (Exception ignored) {
            } finally {
                serverRef.removeClient(this);
                closeQuietly();
            }
        }

        /** Отправка в этого клиента (шифруем его ключом). */
        void sendPlain(byte[] plainUtf8) {
            try {
                if (out == null || hs == null) return;
                String resp = Crypto.encryptLine(plainUtf8, hs);
                synchronized (this) {
                    out.write(resp); out.write("\n"); out.flush();
                }
            } catch (Exception ignored) {}
        }

        void closeQuietly() {
            try { s.close(); } catch (IOException ignored) {}
        }
    }
}
