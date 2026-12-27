package io.github.p6g9yhk6.ttrss;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The preferences PipePipe gives the plugin, with listeners that keep working. Android forgets a
 * listener nobody holds on to, and PipePipe 5.7.1 loses its own shortly after the start: without
 * this, changed settings would only count after a restart.
 */
final class AndroidPreferences implements PluginPreferences {
    /** Held here for as long as PipePipe runs. */
    private static final Map<SharedPreferences.OnSharedPreferenceChangeListener, SharedPreferences> LISTENERS =
            new HashMap<>();

    private final PluginPreferences preferences;
    private final SharedPreferences file;

    AndroidPreferences(final Application app, final String pluginId, final PluginPreferences preferences) {
        this.preferences = preferences;
        this.file = app.getSharedPreferences("plugin_" + pluginId, Context.MODE_PRIVATE);
    }

    @Override
    public void addChangeListener(final ChangeListener listener) {
        final SharedPreferences.OnSharedPreferenceChangeListener own = (changed, key) -> {
            if (key != null) {
                listener.onChanged(key);
            }
        };
        synchronized (LISTENERS) {
            LISTENERS.put(own, file);
        }
        file.registerOnSharedPreferenceChangeListener(own);
    }

    /** Stops every listener added so far. */
    static void forgetListeners() {
        synchronized (LISTENERS) {
            LISTENERS.forEach((listener, file) -> file.unregisterOnSharedPreferenceChangeListener(listener));
            LISTENERS.clear();
        }
    }

    @Override public String getString(final String key) { return preferences.getString(key); }
    @Override public boolean getBoolean(final String key) { return preferences.getBoolean(key); }
    @Override public Set<String> getStringSet(final String key) { return preferences.getStringSet(key); }
    @Override public void putString(final String key, final String value) { preferences.putString(key, value); }
    @Override public void putBoolean(final String key, final boolean value) { preferences.putBoolean(key, value); }
    @Override public void putStringSet(final String key, final Set<String> value) { preferences.putStringSet(key, value); }
}
