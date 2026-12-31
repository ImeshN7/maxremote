package lk.imesh.maxremote;

import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.cvte.maxhub.crcp.Crcp;
import com.cvte.maxhub.crcp.media.sender.MediaPlaySender;
import com.cvte.maxhub.crcp.media.sender.MediaPlaySenderListener;
import com.cvte.maxhub.crcp.photo.sender.PhotoBrowseSender;
import com.cvte.maxhub.crcp.photo.sender.PhotoBrowserSenderListener;

import java.io.File;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Locale;
import java.util.UUID;

/** Shows photos, video and music from the phone on the TV. */
final class CastController {
    enum Kind { PHOTO, VIDEO, AUDIO }

    /** What the screen should show. kind is null when nothing is playing. */
    static final class Snapshot {
        final Kind kind;
        final String title;
        final String status;
        final boolean playing;
        final int positionMs;
        final int durationMs;
        /** A small enough copy of the photo being shown, or null. */
        final File preview;

        Snapshot(Kind kind, String title, String status, boolean playing, int positionMs, int durationMs,
                 File preview) {
            this.preview = preview;
            this.kind = kind;
            this.title = title;
            this.status = status;
            this.playing = playing;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
        }
    }

    interface Listener { void onCast(Snapshot snapshot); }

    private final TvClient client;
    private final Context context;
    private final FileServer server;
    private PhotoBrowseSender photo;
    private MediaPlaySender media;
    private PhotoBrowserSenderListener photoListener;
    private MediaPlaySenderListener mediaListener;
    private volatile Listener listener;

    // Worker thread only.
    private Kind kind;
    private String title = "";
    private String status = "";
    private boolean playing;
    private boolean answered;
    private int position;
    private int duration;
    private int request;
    private TvClient.Job waitingForApproval;
    private File lastPhoto;
    private volatile Snapshot last = new Snapshot(null, "", "", false, 0, 0, null);

    CastController(TvClient client, Context context) {
        this.client = client;
        this.context = context;
        this.server = new FileServer(context, client::log);
    }

    void register(Crcp crcp) {
        photo = new PhotoBrowseSender();
        crcp.addService(photo);
        media = new MediaPlaySender();
        crcp.addService(media);

        photoListener = new PhotoBrowserSenderListener() {
            @Override public void onPhotoSuccess() {
                client.run(() -> {
                    if (kind != Kind.PHOTO) return;
                    answered = true;
                    status = "Showing on the TV";
                    publish();
                });
            }
            @Override public void onPhotoFail() {
                client.run(() -> {
                    if (kind == Kind.PHOTO) end("The TV could not show this photo");
                });
            }
            @Override public void onExitPhotoByServer() {
                client.run(() -> {
                    if (kind == Kind.PHOTO) end("Closed on the TV");
                });
            }
            @Override public void onLoadProgress(int percent) { }
            @Override public void onOutOfRange(int value) { }
            @Override public void onScale(double x, double y, double scale) { }
        };
        photo.setListener(photoListener);

        mediaListener = new MediaPlaySenderListener() {
            @Override public void onMediaSuccess() {
                client.run(() -> {
                    if (!isMedia()) return;
                    answered = true;
                    media.sendMediaStartCommand();
                    playing = true;
                    status = "Playing on the TV";
                    publish();
                });
            }
            @Override public void onMediaPlay() { playState(true); }
            @Override public void onMediaPause() { playState(false); }
            @Override public void onMediaPlayTime(int millis) {
                client.run(() -> {
                    if (!isMedia()) return;
                    answered = true;
                    position = millis;
                    publish();
                });
            }
            @Override public void onMediaFail() {
                client.run(() -> {
                    if (isMedia()) end("The TV could not play this file");
                });
            }
            @Override public void onExitMediaByServer() {
                client.run(() -> {
                    if (isMedia()) end("Closed on the TV");
                });
            }
            @Override public void onOutOfRange(int value) { }
        };
        media.setListener(mediaListener);
    }

    void setListener(Listener l) {
        listener = l;
        if (l != null) l.onCast(last);
    }

    void show(Uri uri, Kind wanted) {
        client.run(() -> {
            String session = client.session();
            String host = client.host();
            if (session == null || host == null) {
                message("Connect to the TV first");
                return;
            }
            String needed = wanted == Kind.PHOTO ? "photo_transfer.s" : "media_transfer.s";
            if (!client.tvHas(needed)) {
                message("This TV does not offer " + (wanted == Kind.PHOTO ? "photo" : "media") + " sharing");
                return;
            }
            // A new photo can replace a photo. Anything else needs the old share closed first.
            boolean replacingPhoto = kind == Kind.PHOTO && wanted == Kind.PHOTO && waitingForApproval == null;
            client.share.stopNow();
            if (kind != null && !replacingPhoto) exitOnTv();

            final int mine = ++request;
            kind = wanted;
            title = displayName(uri);
            status = "Preparing…";
            playing = false;
            answered = false;
            position = 0;
            duration = 0;
            publish();
            try {
                server.start();
                String token = UUID.randomUUID().toString().replace("-", "");
                String fileName;
                if (wanted == Kind.PHOTO) {
                    File file = PhotoPrep.prepare(context, uri, mine);
                    if (lastPhoto != null && !lastPhoto.equals(file)) lastPhoto.delete();
                    lastPhoto = file;
                    fileName = "photo" + mine + ".jpg";
                    server.publish(token, Uri.fromFile(file), "application/octet-stream", file.length());
                } else {
                    long size = fileSize(uri);
                    if (size <= 0) {
                        end("Could not read the size of this file. Save it on the phone first.");
                        return;
                    }
                    fileName = safeName(title, context.getContentResolver().getType(uri), wanted);
                    String extension = fileName.substring(fileName.lastIndexOf('.') + 1);
                    String mime = (wanted == Kind.VIDEO ? "video/" : "audio/") + extension;
                    server.publish(token, uri, mime, size);
                    duration = readDuration(uri);
                }
                String path = token + "/file_name=" + fileName;
                String phone = localAddress(host);
                int port = server.port();
                TvClient.Job send = () -> {
                    if (mine != request) return;
                    status = "Sending to the TV…";
                    publish();
                    if (wanted == Kind.PHOTO) {
                        photo.sendPhotoShowCommand(phone, port, path, 3.0);
                    } else {
                        media.sendMediaShowCommand(phone, port, path, title, wanted == Kind.VIDEO ? 1 : 2);
                    }
                    client.runLater(12000, () -> {
                        if (mine == request && kind != null && !answered) {
                            status = "No answer from the TV yet. Check that both are on the same Wi-Fi.";
                            publish();
                        }
                    });
                };
                if (!replacingPhoto && client.approval.needed(session)) {
                    waitingForApproval = send;
                    status = "Waiting for approval on the TV…";
                    publish();
                    client.approval.ask(session, () -> {
                        TvClient.Job job = waitingForApproval;
                        waitingForApproval = null;
                        if (job == null) return;
                        try {
                            job.run();
                        } catch (Exception e) {
                            client.log("Share failed: " + e);
                            end("Could not share this file");
                        }
                    }, () -> {
                        if (mine == request) end("The TV declined the request");
                    });
                } else {
                    send.run();
                }
            } catch (Throwable e) {
                client.log("Share failed: " + e);
                end("Could not share this file");
            }
        });
    }

    void togglePlay() {
        client.run(() -> {
            if (!isMedia() || !answered) return;
            if (playing) media.sendMediaPauseCommand();
            else media.sendMediaStartCommand();
            playing = !playing;
            status = playing ? "Playing on the TV" : "Paused";
            publish();
        });
    }

    void seek(double fraction) {
        client.run(() -> {
            if (!isMedia() || !answered) return;
            double value = Math.max(0, Math.min(1, fraction));
            media.sendMediaProgressCommand(value);
            position = (int) (value * duration);
            publish();
        });
    }

    void stop() {
        client.run(this::stopNow);
    }

    /** Worker thread only. */
    void stopNow() {
        if (kind == null) return;
        exitOnTv();
        end("Stopped");
    }

    /** Forgets the current share without talking to the TV. Worker thread only. */
    void reset(String reason) {
        end(kind == null ? "" : reason);
    }

    private void playState(boolean nowPlaying) {
        client.run(() -> {
            if (!isMedia()) return;
            answered = true;
            playing = nowPlaying;
            status = nowPlaying ? "Playing on the TV" : "Paused";
            publish();
        });
    }

    private boolean isMedia() { return kind == Kind.VIDEO || kind == Kind.AUDIO; }

    private void exitOnTv() {
        if (waitingForApproval != null) client.approval.cancel();
        waitingForApproval = null;
        if (!client.connected()) return;
        if (kind == Kind.PHOTO) photo.sendExitPhotoCommand();
        else if (isMedia()) media.sendExitMediaCommand();
    }

    private void end(String reason) {
        request++;
        waitingForApproval = null;
        kind = null;
        playing = false;
        position = 0;
        duration = 0;
        title = "";
        status = reason;
        server.stop();
        publish();
    }

    private void message(String text) {
        status = text;
        publish();
    }

    private void publish() {
        last = new Snapshot(kind, title, status, playing, position, duration,
                kind == Kind.PHOTO ? lastPhoto : null);
        Listener l = listener;
        if (l != null) l.onCast(last);
    }

    /** The phone's own address on the network that reaches the TV. */
    private static String localAddress(String tv) throws IOException {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByName(tv), 7433); // Picks a route; sends nothing.
            return socket.getLocalAddress().getHostAddress();
        }
    }

    private String displayName(Uri uri) {
        try (Cursor c = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String name = c.getString(0);
                if (name != null && !name.isEmpty()) return name;
            }
        } catch (Exception e) {
            client.log("Could not read the file name: " + e);
        }
        String fallback = uri.getLastPathSegment();
        return fallback == null ? "file" : fallback;
    }

    private long fileSize(Uri uri) {
        try (android.os.ParcelFileDescriptor fd = context.getContentResolver().openFileDescriptor(uri, "r")) {
            if (fd != null && fd.getStatSize() > 0) return fd.getStatSize();
        } catch (Exception e) {
            client.log("Could not open the file: " + e);
        }
        try (Cursor c = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getLong(0);
        } catch (Exception e) {
            client.log("Could not read the file size: " + e);
        }
        return -1;
    }

    private int readDuration(Uri uri) {
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(context, uri);
            String value = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return value == null ? 0 : (int) Long.parseLong(value);
        } catch (Exception e) {
            client.log("Could not read the length: " + e);
            return 0;
        } finally {
            try {
                reader.release();
            } catch (Exception ignored) {
                // Nothing to clean up.
            }
        }
    }

    /** A plain ASCII name with an extension, safe to put in a web address. */
    static String safeName(String name, String mime, Kind kind) {
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_");
        int dot = clean.lastIndexOf('.');
        String base = dot > 0 ? clean.substring(0, dot) : clean;
        String extension = dot > 0 ? clean.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if (extension.isEmpty() && mime != null) {
            extension = mime.substring(mime.indexOf('/') + 1).replaceAll("[^A-Za-z0-9]", "");
        }
        if (extension.isEmpty()) extension = kind == Kind.AUDIO ? "mp3" : "mp4";
        if (base.length() > 60) base = base.substring(0, 60);
        if (base.isEmpty()) base = "file";
        return base + "." + extension;
    }
}
