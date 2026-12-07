package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.content.SharedPreferences;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class LocalPlaylists {
    public static final String ID_PREFIX = "LOCAL:";
    private static final String PREFS = "meetube_local_playlists";
    private static final String KEY = "data";
    private static LocalPlaylists sInstance;

    public static final class Info {
        public final String id;
        public final String title;
        public final int count;

        Info(String id, String title, int count) {
            this.id = id;
            this.title = title;
            this.count = count;
        }
    }

    private final SharedPreferences mPrefs;
    private JSONArray mData;

    private LocalPlaylists(Context context) {
        mPrefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        mData = load();
    }

    public static synchronized LocalPlaylists instance(Context context) {
        if (sInstance == null) {
            sInstance = new LocalPlaylists(context);
        }
        return sInstance;
    }

    public static boolean isLocalId(String id) {
        return id != null && id.startsWith(ID_PREFIX);
    }

    private JSONArray load() {
        try {
            return new JSONArray(mPrefs.getString(KEY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void save() {
        mPrefs.edit().putString(KEY, mData.toString()).apply();
    }

    private JSONObject find(String id) {
        for (int i = 0; i < mData.length(); i++) {
            JSONObject item = mData.optJSONObject(i);
            if (item != null && id != null && id.equals(item.optString("id"))) {
                return item;
            }
        }
        return null;
    }

    public synchronized List<Info> all() {
        List<Info> result = new ArrayList<>();
        for (int i = 0; i < mData.length(); i++) {
            JSONObject item = mData.optJSONObject(i);
            if (item != null) {
                JSONArray videos = item.optJSONArray("videos");
                result.add(new Info(item.optString("id"), item.optString("title"), videos != null ? videos.length() : 0));
            }
        }
        return result;
    }

    public synchronized String create(String title) {
        String id = ID_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        try {
            JSONObject item = new JSONObject();
            item.put("id", id);
            item.put("title", title == null || title.trim().isEmpty() ? "Playlist" : title.trim());
            item.put("videos", new JSONArray());
            mData.put(item);
            save();
        } catch (Exception ignored) {
        }
        return id;
    }

    public synchronized void rename(String id, String title) {
        JSONObject item = find(id);
        if (item == null || title == null || title.trim().isEmpty()) {
            return;
        }
        try {
            item.put("title", title.trim());
            save();
        } catch (Exception ignored) {
        }
    }

    public synchronized void delete(String id) {
        JSONArray next = new JSONArray();
        for (int i = 0; i < mData.length(); i++) {
            JSONObject item = mData.optJSONObject(i);
            if (item != null && !item.optString("id").equals(id)) {
                next.put(item);
            }
        }
        mData = next;
        save();
    }

    public synchronized String title(String id) {
        JSONObject item = find(id);
        return item != null ? item.optString("title") : null;
    }

    public synchronized boolean contains(String id, String videoId) {
        JSONObject item = find(id);
        JSONArray videos = item != null ? item.optJSONArray("videos") : null;
        if (videos == null || videoId == null) {
            return false;
        }
        for (int i = 0; i < videos.length(); i++) {
            JSONObject v = videos.optJSONObject(i);
            if (v != null && videoId.equals(v.optString("videoId"))) {
                return true;
            }
        }
        return false;
    }

    public synchronized void add(String id, Video video) {
        JSONObject item = find(id);
        if (item == null || video == null || video.videoId == null || contains(id, video.videoId)) {
            return;
        }
        try {
            JSONObject v = new JSONObject();
            v.put("videoId", video.videoId);
            v.put("title", video.getTitle());
            v.put("author", video.getAuthor());
            v.put("secondTitle", video.secondTitle != null ? video.secondTitle.toString() : null);
            v.put("channelId", video.channelId);
            v.put("image", video.getCardImageUrl());
            v.put("badge", video.badge);
            v.put("live", video.isLive);
            JSONArray videos = item.optJSONArray("videos");
            if (videos == null) {
                videos = new JSONArray();
                item.put("videos", videos);
            }
            videos.put(v);
            save();
        } catch (Exception ignored) {
        }
    }

    public synchronized void remove(String id, String videoId) {
        JSONObject item = find(id);
        JSONArray videos = item != null ? item.optJSONArray("videos") : null;
        if (videos == null) {
            return;
        }
        JSONArray next = new JSONArray();
        for (int i = 0; i < videos.length(); i++) {
            JSONObject v = videos.optJSONObject(i);
            if (v != null && !v.optString("videoId").equals(videoId)) {
                next.put(v);
            }
        }
        try {
            item.put("videos", next);
            save();
        } catch (Exception ignored) {
        }
    }

    public synchronized List<Video> videos(String id) {
        List<Video> result = new ArrayList<>();
        JSONObject item = find(id);
        JSONArray videos = item != null ? item.optJSONArray("videos") : null;
        if (videos == null) {
            return result;
        }
        for (int i = 0; i < videos.length(); i++) {
            JSONObject v = videos.optJSONObject(i);
            if (v == null) {
                continue;
            }
            Video video = new Video();
            video.videoId = v.optString("videoId", null);
            video.title = v.optString("title", null);
            video.author = v.optString("author", null);
            video.secondTitle = v.optString("secondTitle", null);
            video.channelId = v.optString("channelId", null);
            video.cardImageUrl = v.optString("image", null);
            video.badge = v.optString("badge", null);
            video.isLive = v.optBoolean("live");
            result.add(video);
        }
        return result;
    }
}
