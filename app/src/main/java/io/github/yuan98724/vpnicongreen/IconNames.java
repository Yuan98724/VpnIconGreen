package io.github.yuan98724.vpnicongreen;

import android.content.Context;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/** Keep machine identifiers as preference keys and in reports, never as display labels. */
final class IconNames {
    private final Map<String,String> labels = new LinkedHashMap<>();
    final Map<String,String> rows = new LinkedHashMap<>();
    final String observed;

    IconNames(Context context, BarOptions options) {
        read(context, R.array.slot_names);
        Map<String,String> defaults = new LinkedHashMap<>(labels);
        read(context, R.array.vendor_slots);
        TreeSet<String> discovered = new TreeSet<>();
        for (String key : SettingsProvider.discovered(context).split(",")) {
            if (BarOptions.validSlot(key)) discovered.add(key);
        }
        TreeSet<String> all = new TreeSet<>(discovered);
        all.addAll(options.sides.keySet());
        all.addAll(options.styles.keySet());
        int index = 0;
        for (String key : all) {
            if (!labels.containsKey(key)) {
                String name = key.matches("notification_[0-9]{1,3}")
                        ? labels.get("notifications") + " " + key.substring(13)
                        : context.getString(R.string.unknown_icon, ++index);
                labels.put(key, name);
            }
        }
        // Keep the common controls first. Only expose vendor extras seen on this device.
        for (String key : defaults.keySet()) if (discovered.contains(key)) rows.put(key, labels.get(key));
        for (String key : discovered) rows.put(key, labels.get(key));
        observed = String.join("、", rows.values());
        rows.putAll(defaults);
        for (String key : all) rows.put(key, labels.get(key));
    }

    private void read(Context c, int array) {
        for (String entry : c.getResources().getStringArray(array)) {
            int split = entry.indexOf('|');
            labels.put(entry.substring(0, split), entry.substring(split + 1));
        }
    }
}
