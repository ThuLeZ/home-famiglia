package com.cosyhome.tv;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The first channels of the TV's own list. Philips keeps it in the provider behind its TV guide,
 * which any app can read; Android's own channel table comes back empty on these sets.
 */
final class Channels {

    static final class Channel {
        final long id;
        final String number, name;

        Channel(long id, String number, String name) {
            this.id = id;
            this.number = number;
            this.name = name;
        }
    }

    private static final String[] SOURCES = {"antenna", "cable", "satellite"};

    private Channels() {
    }

    /** Off the main thread: the provider can take a moment to start. Empty on any other TV. */
    static List<Channel> first(Context ctx, int count) {
        for (String source : SOURCES) {
            List<long[]> rows = new ArrayList<>(); // {presetnumber, presetid, index into names}
            List<String> names = new ArrayList<>();
            Uri uri = Uri.parse("content://org.droidtv.epgdvb/" + source + "/indextable");
            try (Cursor c = ctx.getContentResolver().query(uri, null,
                    "presetnumber>0 AND browsable=1", null, "presetnumber")) {
                if (c == null) continue;
                int id = c.getColumnIndex("presetid"), num = c.getColumnIndex("presetnumber"),
                        name = c.getColumnIndex("channelname"), browsable = c.getColumnIndex("browsable");
                if (id < 0 || num < 0 || name < 0) continue;
                while (c.moveToNext()) {
                    // Some Philips sets ignore the filter and the order and return the channels in the
                    // order they were found by the scan, so both are applied again here.
                    long preset = c.getLong(num);
                    if (preset <= 0 || (browsable >= 0 && c.getInt(browsable) != 1)) continue;
                    rows.add(new long[]{preset, c.getLong(id), names.size()});
                    names.add(c.getString(name));
                }
            } catch (RuntimeException ignored) {
                // No such provider or table on this TV.
            }
            if (rows.isEmpty()) continue;
            Collections.sort(rows, (a, b) -> Long.compare(a[0], b[0]));
            List<Channel> out = new ArrayList<>();
            for (long[] r : rows) {
                if (out.size() >= count) break;
                long preset = r[0];
                // The list numbers channels 100, 200, 300 for 1, 2, 3.
                String shown = String.valueOf(preset % 100 == 0 ? preset / 100 : preset);
                out.add(new Channel(r[1], shown, names.get((int) r[2])));
            }
            return out;
        }
        return new ArrayList<>();
    }
}
