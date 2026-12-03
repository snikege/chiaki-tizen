package com.chiaki.logreceiver;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.ContentValues;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

public class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ServerSocket server;
    private Thread serverThread;
    private String secret = UUID.randomUUID().toString().replace("-", "");
    private TextView status, address;
    private Button toggle;
    private volatile boolean running = false;
    private static final int PORT = 8765;
    private static final int MAX_BYTES = 512 * 1024;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 36, 28, 28);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = new TextView(this);
        title.setText("Chiaki Log Receiver");
        title.setTextSize(25);
        root.addView(title);
        TextView help = new TextView(this);
        help.setText("Collega TV e telefono alla stessa rete Wi-Fi. Premi Avvia ricezione e inserisci l'indirizzo qui sotto nelle impostazioni PSN di Chiaki sulla TV.");
        help.setTextSize(16);
        help.setPadding(0, 24, 0, 24);
        root.addView(help);
        address = new TextView(this);
        address.setTextSize(17);
        address.setTextIsSelectable(true);
        root.addView(address);
        status = new TextView(this);
        status.setText("Ricezione spenta");
        status.setTextSize(16);
        status.setPadding(0, 24, 0, 24);
        root.addView(status);
        toggle = new Button(this);
        toggle.setText("Avvia ricezione");
        root.addView(toggle);
        TextView note = new TextView(this);
        note.setText("Il server resta attivo solo mentre questa schermata è aperta. I file ricevuti vengono salvati in Download/ChiakiLogs.");
        note.setTextSize(14);
        note.setPadding(0, 24, 0, 0);
        root.addView(note);
        setContentView(root);
        toggle.setOnClickListener(v -> { if (running) stopServer(); else startServer(); });
        updateAddress();
    }

    private void updateAddress() {
        String ip = localIp();
        address.setText("Indirizzo TV:\nhttp://" + ip + ":" + PORT + "/upload?key=" + secret);
    }

    private String localIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (java.net.InetAddress a : Collections.list(ni.getInetAddresses()))
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
            }
        } catch (Exception ignored) {}
        return "IP non disponibile";
    }

    private void startServer() {
        try {
            server = new ServerSocket(PORT, 8, java.net.InetAddress.getByName("0.0.0.0"));
            running = true;
            toggle.setText("Ferma ricezione");
            status.setText("In ascolto sulla rete Wi-Fi…");
            updateAddress();
            serverThread = new Thread(() -> {
                while (running) {
                    try {
                        Socket client = server.accept();
                        client.setSoTimeout(10000);
                        handle(client);
                    } catch (Exception e) {
                        if (running) ui.post(() -> status.setText("Errore ricezione: " + e.getMessage()));
                    }
                }
            }, "chiaki-log-http");
            serverThread.start();
        } catch (Exception e) {
            status.setText("Impossibile avviare: " + e.getMessage());
        }
    }

    private void handle(Socket socket) {
        try (Socket s = socket; BufferedInputStream in = new BufferedInputStream(s.getInputStream())) {
            ByteArrayOutputStream header = new ByteArrayOutputStream();
            int state = 0, b;
            while ((b = in.read()) != -1) {
                header.write(b);
                if (header.size() > 8192) throw new Exception("Header troppo grande");
                if (state == 0 && b == 13) state = 1;
                else if (state == 1 && b == 10) state = 2;
                else if (state == 2 && b == 13) state = 3;
                else if (state == 3 && b == 10) break;
                else state = (b == 13 ? 1 : 0);
            }
            String h = header.toString("UTF-8");
            String first = h.split("\\r\\n", 2)[0];
            if (first.startsWith("OPTIONS ")) { respond(s.getOutputStream(), 204, ""); return; }
            if (!first.startsWith("POST /upload?key=" + secret + " ")) { respond(s.getOutputStream(), 403, "forbidden"); return; }
            int len = 0;
            for (String line : h.split("\\r\\n")) if (line.toLowerCase(Locale.US).startsWith("content-length:")) len = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
            if (len <= 0 || len > MAX_BYTES) { respond(s.getOutputStream(), 413, "invalid size"); return; }
            byte[] body = new byte[len];
            int off = 0;
            while (off < len) {
                int n = in.read(body, off, len - off);
                if (n < 0) throw new Exception("Upload incompleto");
                off += n;
            }
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, "Chiaki-TV-" + stamp + ".txt");
            values.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            values.put(MediaStore.Downloads.RELATIVE_PATH, "Download/ChiakiLogs");
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new Exception("Impossibile creare il file");
            try (OutputStream out = getContentResolver().openOutputStream(uri)) { out.write(body); }
            respond(s.getOutputStream(), 200, "saved");
            ui.post(() -> status.setText("Log ricevuto: Download/ChiakiLogs/Chiaki-TV-" + stamp + ".txt"));
        } catch (Exception e) {
            ui.post(() -> status.setText("Errore: " + e.getMessage()));
        }
    }

    private void respond(OutputStream out, int code, String body) throws Exception {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String reason = code == 200 ? "OK" : code == 204 ? "No Content" : code == 403 ? "Forbidden" : "Error";
        String head = "HTTP/1.1 " + code + " " + reason + "\r\nContent-Length: " + bytes.length +
            "\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: POST, OPTIONS\r\nAccess-Control-Allow-Headers: Content-Type\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII)); out.write(bytes); out.flush();
    }

    private void stopServer() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
        server = null;
        toggle.setText("Avvia ricezione");
        status.setText("Ricezione spenta");
    }

    @Override protected void onDestroy() { stopServer(); super.onDestroy(); }
}
