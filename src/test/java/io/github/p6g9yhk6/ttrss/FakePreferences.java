package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class FakePreferences implements PluginPreferences {
    private final Map<String, String> values = new HashMap<>();
    private final List<ChangeListener> listeners = new ArrayList<>();

    FakePreferences with(final String key, final String value) {
        putString(key, value);
        return this;
    }

    @Override public String getString(final String key) { return values.get(key); }
    @Override public boolean getBoolean(final String key) { return Boolean.parseBoolean(values.get(key)); }
    @Override public Set<String> getStringSet(final String key) { return Collections.emptySet(); }
    @Override public void putBoolean(final String key, final boolean value) { putString(key, "" + value); }
    @Override public void putStringSet(final String key, final Set<String> value) { }
    @Override public void addChangeListener(final ChangeListener listener) { listeners.add(listener); }

    @Override public void putString(final String key, final String value) {
        values.put(key, value);
        listeners.forEach(l -> l.onChanged(key));
    }
}
