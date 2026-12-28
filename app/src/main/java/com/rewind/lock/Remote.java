package com.rewind.lock;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A tiny web server for the remote cue. Another device on the same Wi-Fi opens a black
 * page, and a tap on it is passed back to this phone.
 */
final class Remote {
    static final int PORT = 8080;

    private static final String PAGE = "<!doctype html><html><head><meta charset=utf-8>"
            + "<meta name=viewport content='width=device-width,initial-scale=1,"
            + "maximum-scale=1,user-scalable=no,viewport-fit=cover'>"
            + "<meta name=theme-color content='#000000'>"
            + "<meta name=mobile-web-app-capable content=yes>"
            + "<meta name=apple-mobile-web-app-capable content=yes>"
            + "<meta name=apple-mobile-web-app-status-bar-style content=black-translucent>"
            + "<title>.</title><style>html,body{margin:0;height:100%;background:#000;"
            + "overflow:hidden;touch-action:none;user-select:none;"
            + "-webkit-user-select:none;-webkit-tap-highlight-color:transparent}</style>"
            + "</head><body><script>"
            + "var last=0;"
            + "addEventListener('pointerdown',function(){"
            + "var t=Date.now();if(t-last<700)return;last=t;"
            + "fetch('/tap',{method:'POST',cache:'no-store'}).catch(function(){last=0});});"
            // full screen has to be asked for from the end of a tap
            + "addEventListener('click',function(){var d=document.documentElement;"
            + "if(!document.fullscreenElement&&d.requestFullscreen)"
            + "d.requestFullscreen().catch(function(){});});"
            + "</script></body></html>";

    private final Runnable tapped;
    private ServerSocket server;

    Remote(Runnable tapped) {
        this.tapped = tapped;
    }

    void start() {
        if (server != null) return;
        try {
            final ServerSocket s = new ServerSocket();
            s.setReuseAddress(true);
            s.bind(new InetSocketAddress(PORT));
            server = s;
            new Thread(() -> accept(s), "remote").start();
        } catch (IOException e) {
            server = null;   // port busy; tried again next time the app is opened
        }
    }

    void stop() {
        if (server == null) return;
        try {
            server.close();
        } catch (IOException ignored) {
        }
        server = null;
    }

    private void accept(ServerSocket s) {
        while (!s.isClosed()) {
            try {
                Socket client = s.accept();
                // one thread each, so an idle connection never delays a tap
                new Thread(() -> serve(client), "remote-client").start();
            } catch (IOException e) {
                return;
            }
        }
    }

    private void serve(Socket client) {
        try (Socket c = client) {
            c.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), StandardCharsets.US_ASCII));
            String request = in.readLine();
            if (request == null) return;
            String line;
            while ((line = in.readLine()) != null && !line.isEmpty()) {
                // headers are not needed
            }
            String status = "200 OK", body = "";
            if (request.startsWith("POST /tap ")) {
                tapped.run();
            } else if (request.startsWith("GET / ")) {
                body = PAGE;
            } else {
                status = "404 Not Found";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            OutputStream out = c.getOutputStream();
            out.write(("HTTP/1.1 " + status + "\r\nContent-Type: text/html; charset=utf-8\r\n"
                    + "Cache-Control: no-store\r\nConnection: close\r\nContent-Length: "
                    + bytes.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(bytes);
            out.flush();
        } catch (IOException ignored) {
        }
    }

    /** The addresses other devices can use, hotspot and Wi-Fi first. */
    static List<String> addresses() {
        List<String> first = new ArrayList<>(), rest = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String name = n.getName();
                // mobile data and VPNs can't be reached by a nearby device
                if (!n.isUp() || n.isLoopback() || name.startsWith("rmnet")
                        || name.startsWith("tun") || name.startsWith("dummy")) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                    String url = "http://" + a.getHostAddress() + ":" + PORT;
                    // the hotspot's own address goes first: it's the one the QR code shows
                    if (name.startsWith("swlan") || name.startsWith("ap")) first.add(0, url);
                    else if (name.startsWith("wlan")) first.add(url);
                    else rest.add(url);
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        first.addAll(rest);
        return first;
    }
}
