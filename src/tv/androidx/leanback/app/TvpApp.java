package androidx.leanback.app;

import androidx.leanback.widget.*;

/** Reaches package level fields of the leanback fragments. */
public final class TvpApp {
    public static OnItemViewClickedListener searchClick(SearchSupportFragment f) {
        try {
            java.lang.reflect.Field x = SearchSupportFragment.class.getDeclaredField("mOnItemViewClickedListener");
            x.setAccessible(true);
            return (OnItemViewClickedListener) x.get(f);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    public static ObjectAdapter searchResults(SearchSupportFragment f) {
        return f.mProvider == null ? null : f.mProvider.getResultsAdapter();
    }
    public static SearchSupportFragment.SearchResultProvider provider(SearchSupportFragment f) { return f.mProvider; }
    public static OnItemViewClickedListener detailsClick(DetailsSupportFragment f) { return (OnItemViewClickedListener) f.mOnItemViewClickedListener; }
    public static Object selected(BrowseSupportFragment f) { return f.mExternalOnItemViewSelectedListener; }
    /** The original screen starts listening by itself as soon as it opens. */
    public static void quiet(SearchSupportFragment f) { f.mAutoStartRecognition = false; f.mHandler.removeCallbacks(f.mStartRecognitionRunnable); }
}
