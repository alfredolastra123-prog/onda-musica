package cl.onda.musica;

import android.Manifest;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

/** Lists the music and video files on the phone (MediaStore), so new downloads show up by themselves. */
@CapacitorPlugin(
    name = "MediaScan",
    permissions = {
        @Permission(alias = "audio", strings = { Manifest.permission.READ_MEDIA_AUDIO }),
        @Permission(alias = "video", strings = { Manifest.permission.READ_MEDIA_VIDEO }),
        @Permission(alias = "storage", strings = { Manifest.permission.READ_EXTERNAL_STORAGE })
    }
)
public class MediaScanPlugin extends Plugin {

    private String[] aliases() {
        return Build.VERSION.SDK_INT >= 33 ? new String[] { "audio", "video" } : new String[] { "storage" };
    }

    private boolean granted() {
        for (String a : aliases()) if (getPermissionState(a) != PermissionState.GRANTED) return false;
        return true;
    }

    @PluginMethod
    public void scan(PluginCall call) {
        if (!granted()) {
            requestPermissionForAliases(aliases(), call, "permCallback");
            return;
        }
        doScan(call);
    }

    @PermissionCallback
    private void permCallback(PluginCall call) {
        if (!granted()) {
            call.reject("permiso");
            return;
        }
        doScan(call);
    }

    private void doScan(PluginCall call) {
        JSArray items = new JSArray();
        try {
            query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, false, items);
            query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, items);
        } catch (Exception e) {
            call.reject("scan: " + e.getMessage());
            return;
        }
        JSObject r = new JSObject();
        r.put("items", items);
        call.resolve(r);
    }

    @SuppressWarnings("deprecation")
    private void query(Uri uri, boolean video, JSArray out) {
        String[] proj = video
            ? new String[] { "_id", "_data", "title", "_display_name", "duration", "date_added", "_size", "bucket_display_name" }
            : new String[] { "_id", "_data", "title", "_display_name", "duration", "date_added", "_size", "artist", "album" };
        String sel = video ? null : "is_music != 0";
        try (Cursor c = getContext().getContentResolver().query(uri, proj, sel, null, "date_added DESC")) {
            if (c == null) return;
            while (c.moveToNext()) {
                String path = c.getString(1);
                if (path == null) continue;
                JSObject o = new JSObject();
                o.put("id", (video ? "v" : "a") + c.getLong(0));
                o.put("path", path);
                o.put("title", c.getString(2));
                o.put("name", c.getString(3));
                o.put("dur", c.getLong(4) / 1000.0);
                o.put("added", c.getLong(5) * 1000L);
                o.put("size", c.getLong(6));
                o.put("video", video);
                if (video) {
                    o.put("folder", c.getString(7));
                } else {
                    o.put("artist", c.getString(7));
                    o.put("album", c.getString(8));
                }
                out.put(o);
            }
        }
    }
}
