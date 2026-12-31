package lk.imesh.maxremote;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A very small web server that hands the one file being shared to the TV.
 * It only answers requests that contain the random token of that file.
 */
final class FileServer {
    interface Log { void log(String message); }

    private static final class Item {
        final String token;
        final Uri uri;
        final String mime;
        final long size;

        Item(String token, Uri uri, String mime, long size) {
            this.token = token;
            this.uri = uri;
            this.mime = mime;
            this.size = size;
        }
    }

    private final Context context;
    private final Log log;
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private ServerSocket server;
    private volatile Item item;

    FileServer(Context context, Log log) {
        this.context = context;
        this.log = log;
    }

    synchronized void start() throws IOException {
        if (server != null && !server.isClosed()) return;
        ServerSocket socket = new ServerSocket(0);
        server = socket;
        Thread accept = new Thread(() -> {
            while (!socket.isClosed()) {
                try {
                    Socket client = socket.accept();
                    clients.add(client);
                    new Thread(() -> serve(client), "file-client").start();
                } catch (IOException e) {
                    if (!socket.isClosed()) log.log("File server: " + e);
                }
            }
        }, "file-server");
        accept.start();
    }

    synchronized int port() { return server == null ? 0 : server.getLocalPort(); }

    void publish(String token, Uri uri, String mime, long size) {
        item = new Item(token, uri, mime, size);
    }

    synchronized void stop() {
        item = null;
        if (server != null) {
            try {
                server.close();
            } catch (IOException ignored) {
                // Already closed.
            }
            server = null;
        }
        for (Socket s : clients) {
            try {
                s.close();
            } catch (IOException ignored) {
                // Already closed.
            }
        }
        clients.clear();
    }

    private void serve(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(30000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            String request = readLine(in);
            if (request == null) return;
            String range = null;
            for (int i = 0; i < 100; i++) {
                String header = readLine(in);
                if (header == null || header.isEmpty()) break;
                if (header.toLowerCase(Locale.ROOT).startsWith("range:")) range = header.substring(6).trim();
            }
            String[] parts = request.split(" ");
            Item current = item;
            if (parts.length < 2 || current == null || !Uri.decode(parts[1]).contains(current.token)) {
                head(out, "404 Not Found", "text/plain", 0, null);
                return;
            }
            boolean headOnly = parts[0].equals("HEAD");
            if (!headOnly && !parts[0].equals("GET")) {
                head(out, "405 Method Not Allowed", "text/plain", 0, null);
                return;
            }
            long[] span = parseRange(range, current.size);
            if (span == null) {
                head(out, "416 Range Not Satisfiable", current.mime, 0, "bytes */" + current.size);
                return;
            }
            long length = span[1] - span[0] + 1;
            if (range == null) {
                head(out, "200 OK", current.mime, length, null);
            } else {
                head(out, "206 Partial Content", current.mime, length,
                        "bytes " + span[0] + "-" + span[1] + "/" + current.size);
            }
            if (!headOnly) send(current.uri, span[0], length, out);
            out.flush();
        } catch (IOException e) {
            // The TV often closes a connection early while seeking.
        } catch (Exception e) {
            log.log("File server: " + e);
        } finally {
            clients.remove(socket);
        }
    }

    /** Returns {first, last} byte positions, or null if the range cannot be met. */
    static long[] parseRange(String range, long size) {
        long[] all = {0, size - 1};
        if (range == null || !range.startsWith("bytes=")) return all;
        String value = range.substring(6).split(",")[0].trim();
        int dash = value.indexOf('-');
        if (dash < 0) return all;
        try {
            String from = value.substring(0, dash).trim();
            String to = value.substring(dash + 1).trim();
            long first;
            long last = size - 1;
            if (from.isEmpty()) {
                first = Math.max(0, size - Long.parseLong(to));
            } else {
                first = Long.parseLong(from);
                if (!to.isEmpty()) last = Math.min(last, Long.parseLong(to));
            }
            if (first < 0 || first > last) return null;
            return new long[]{first, last};
        } catch (NumberFormatException e) {
            return all;
        }
    }

    private void send(Uri uri, long offset, long length, OutputStream out) throws IOException {
        try (ParcelFileDescriptor fd = "file".equals(uri.getScheme())
                ? ParcelFileDescriptor.open(new java.io.File(uri.getPath()), ParcelFileDescriptor.MODE_READ_ONLY)
                : context.getContentResolver().openFileDescriptor(uri, "r")) {
            if (fd == null) throw new IOException("Could not open the file");
            try (FileInputStream in = new FileInputStream(fd.getFileDescriptor())) {
                if (offset > 0) in.getChannel().position(offset);
                byte[] buffer = new byte[64 * 1024];
                long left = length;
                while (left > 0) {
                    int n = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                    if (n < 0) break;
                    out.write(buffer, 0, n);
                    left -= n;
                }
            }
        }
    }

    private static void head(OutputStream out, String status, String mime, long length, String contentRange)
            throws IOException {
        StringBuilder b = new StringBuilder("HTTP/1.1 ").append(status).append("\r\n")
                .append("Content-Type: ").append(mime).append("\r\n")
                .append("Content-Length: ").append(length).append("\r\n")
                .append("Accept-Ranges: bytes\r\n");
        if (contentRange != null) b.append("Content-Range: ").append(contentRange).append("\r\n");
        b.append("Connection: close\r\n\r\n");
        out.write(b.toString().getBytes(StandardCharsets.US_ASCII));
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder line = new StringBuilder();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') return line.toString();
            if (c != '\r') line.append((char) c);
            if (line.length() > 16384) throw new IOException("Request line too long");
        }
        return line.length() == 0 ? null : line.toString();
    }
}
