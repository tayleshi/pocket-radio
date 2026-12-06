package cn.pocketradio.live;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class RadioService extends MediaSessionService {
    static final String LOCAL_BIND = "cn.pocketradio.live.LOCAL_BIND";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LocalBinder binder = new LocalBinder();
    private final Runnable sleepTask = this::stopAtDeadline;
    private ExoPlayer player;
    private MediaSession session;
    private JSONObject station;
    private List<String> urls = Collections.emptyList();
    private int source;
    private long deadline;
    private boolean failed;
    Runnable observer;

    final class LocalBinder extends Binder {
        RadioService service() { return RadioService.this; }
    }

    @Override public void onCreate() {
        super.onCreate();
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setUserAgent("PocketRadio/0.1 (Android internet radio)")
            .setConnectTimeoutMs(8000).setReadTimeoutMs(8000);
        player = new ExoPlayer.Builder(this)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultDataSource.Factory(this, http)))
            .setWakeMode(C.WAKE_MODE_LOCAL).build();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true);
        player.setHandleAudioBecomingNoisy(true);
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build());
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, RadioActivity.class),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        session = new MediaSession.Builder(this, player).setSessionActivity(open).build();
        addSession(session);
        player.addListener(new Player.Listener() {
            @Override public void onEvents(Player player, Player.Events events) { changed(); }
            @Override public void onPlayerError(PlaybackException error) {
                if (player.getPlayWhenReady() && source + 1 < urls.size()) {
                    source++;
                    startSource();
                } else {
                    failed = true;
                    player.pause();
                    changed();
                }
            }
        });
    }

    @Override public IBinder onBind(Intent intent) {
        return LOCAL_BIND.equals(intent.getAction()) ? binder : super.onBind(intent);
    }

    @Override public MediaSession onGetSession(MediaSession.ControllerInfo controller) { return session; }

    static boolean isStream(String value) {
        Uri uri = Uri.parse(value);
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
            && uri.getUserInfo() == null && value.length() <= 1000;
    }

    void play(JSONObject next) {
        JSONArray sources = next.optJSONArray("urls");
        String id = next.optString("id"), name = next.optString("name");
        if (sources == null || id.trim().isEmpty() || id.length() > 130 || name.trim().isEmpty() || name.length() > 150) return;
        List<String> checked = new ArrayList<>();
        for (int i = 0; i < Math.min(3, sources.length()); i++) {
            String url = sources.optString(i);
            if (isStream(url) && !checked.contains(url)) checked.add(url);
        }
        if (checked.isEmpty()) return;
        if (station != null && id.equals(station.optString("id")) && !failed && player.getMediaItemCount() > 0) {
            if (player.isCurrentMediaItemLive()) player.seekToDefaultPosition();
            player.play();
            changed();
            return;
        }
        station = next;
        urls = checked;
        source = 0;
        failed = false;
        startSource();
    }

    private void startSource() {
        String stream = urls.get(source);
        MediaItem.Builder item = new MediaItem.Builder().setMediaId(station.optString("id")).setUri(stream)
            .setMediaMetadata(new MediaMetadata.Builder().setTitle(station.optString("name"))
                .setArtist(station.optString("region", "电台直播")).build());
        if (Uri.parse(stream).getPath() != null && Uri.parse(stream).getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8")) {
            item.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        player.setMediaItem(item.build());
        player.prepare();
        player.play();
        changed();
    }

    void pause() { player.pause(); changed(); }

    void setTimer(int minutes) {
        handler.removeCallbacks(sleepTask);
        deadline = minutes > 0 ? SystemClock.elapsedRealtime() + minutes * 60_000L : 0;
        if (deadline > 0) handler.postDelayed(sleepTask, minutes * 60_000L);
        changed();
    }

    private void stopAtDeadline() {
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining > 0) {
            handler.postDelayed(sleepTask, remaining);
        } else if (deadline > 0) {
            deadline = 0;
            pause();
        }
    }

    JSONObject status() {
        JSONObject data = new JSONObject();
        String status = failed ? "error" : player.isPlaying() ? "playing"
            : player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED ? "buffering"
            : station != null ? "paused" : "idle";
        try {
            data.put("status", status).put("station", station == null ? JSONObject.NULL : station)
                .put("remaining", Math.max(0, deadline - SystemClock.elapsedRealtime()));
        } catch (JSONException ignored) { }
        return data;
    }

    private void changed() { if (observer != null) observer.run(); }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        observer = null;
        session.release();
        player.release();
        super.onDestroy();
    }
}
