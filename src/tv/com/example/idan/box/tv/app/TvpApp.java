// TV-Plus · Built by Zlopii
package com.example.idan.box.tv.app;

import com.example.idan.box.tv.widget.*;
import java.lang.reflect.Field;

/** Reaches the closed parts of the original's screens. */
public final class TvpApp {
    private static Object get(Class<?> c, Object f, String n) {
        try { Field x = c.getDeclaredField(n); x.setAccessible(true); return x.get(f); } catch (Exception e) { throw new IllegalStateException(e); }
    }
    public static OnItemViewClickedListener searchClick(SearchSupportFragment f) { return (OnItemViewClickedListener) get(SearchSupportFragment.class, f, "onItemViewClickedListener"); }
    public static SearchSupportFragment.SearchResultProvider provider(SearchSupportFragment f) { return (SearchSupportFragment.SearchResultProvider) ((androidx.compose.runtime.MutableState<?>) get(SearchSupportFragment.class, f, "providerState")).getValue(); }
    public static ObjectAdapter searchResults(SearchSupportFragment f) { SearchSupportFragment.SearchResultProvider p = provider(f); return p == null ? null : p.getResultsAdapter(); }
    public static OnItemViewClickedListener detailsClick(DetailsSupportFragment f) { return (OnItemViewClickedListener) get(DetailsSupportFragment.class, f, "onItemViewClickedListener"); }
    public static OnItemViewSelectedListener selected(BrowseSupportFragment f) { return f.getOnItemViewSelectedListener(); }
}
