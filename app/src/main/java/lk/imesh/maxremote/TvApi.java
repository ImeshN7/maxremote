package lk.imesh.maxremote;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The TV's web interface: status on port 7434, apps and text on port 7433. */
final class TvApi {
    static final class App {
        final String title;
        final String packageName;
        final String iconUrl;
        final boolean system;

        App(String title, String packageName, String iconUrl, boolean system) {
            this.title = title;
            this.packageName = packageName;
            this.iconUrl = iconUrl;
            this.system = system;
        }
    }

    private static final String FORM = "application/x-www-form-urlencoded";

    private TvApi() { }

    static JSONObject query(String host) throws IOException, JSONException {
        return new JSONObject(request("http://" + host + ":7434/api/query", null, null))
                .getJSONObject("data");
    }

    static List<App> apps(String host) throws IOException, JSONException {
        JSONObject reply = new JSONObject(request("http://" + host + ":7433/app/list", FORM, bytes("type=0")));
        Object data = reply.opt("data");
        if (data instanceof JSONObject) data = ((JSONObject) data).opt("des");
        JSONArray list;
        if (data instanceof JSONArray) list = (JSONArray) data;
        else if (data instanceof String) list = new JSONArray((String) data);
        else throw new IOException("The TV sent no app list: " + reply.optString("message"));

        List<App> apps = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.getJSONObject(i);
            String pkg = o.optString("packName");
            if (pkg.isEmpty()) continue;
            apps.add(new App(o.optString("title", pkg), pkg, iconUrl(host, o.optString("icon")),
                    o.optBoolean("isSystem")));
        }
        return apps;
    }

    /** Returns null on success, otherwise what the TV answered. */
    static String openApp(String host, String packageName) throws IOException {
        return problem(request("http://" + host + ":7433/app/open", FORM,
                bytes("packname=" + URLEncoder.encode(packageName, "UTF-8"))));
    }

    /** Returns null on success, otherwise what the TV answered. */
    static String uninstallApp(String host, String packageName) throws IOException {
        return problem(request("http://" + host + ":7433/app/uninstall", FORM,
                bytes("packname=" + URLEncoder.encode(packageName, "UTF-8"))));
    }

    /** Returns null on success, otherwise what the TV answered. */
    static String sendText(String host, String text) throws IOException, JSONException {
        String body = new JSONObject().put("text", text).toString();
        return problem(request("http://" + host + ":7433/text/upload",
                "application/json; charset=utf-8", bytes(body)));
    }

    private static String problem(String reply) {
        try {
            JSONObject o = new JSONObject(reply);
            int code = o.optInt("code", 200);
            if (code == 200 || code == 0) return null;
            return "TV replied " + code + " " + o.optString("message");
        } catch (JSONException e) {
            return null; // A successful reply without JSON.
        }
    }

    private static String iconUrl(String host, String icon) {
        if (icon.isEmpty()) return "";
        if (icon.startsWith("http")) return icon;
        return "http://" + host + ":7433/" + (icon.startsWith("/") ? icon.substring(1) : icon);
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static String request(String address, String type, byte[] body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(20000);
        try {
            if (body != null) {
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", type);
                c.setFixedLengthStreamingMode(body.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body);
                }
            }
            int status = c.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("TV answered HTTP " + status);
            try (InputStream in = c.getInputStream()) {
                return new String(readAll(in), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toByteArray();
    }
}
