package androidx.leanback.widget;

import android.content.Context;
import android.view.View;

/** Builds the row holder that the original click code reads its row from. */
public final class TvpRow {
    public static RowPresenter.ViewHolder holder(Context c, Row row) {
        RowPresenter.ViewHolder v = new RowPresenter.ViewHolder(new View(c));
        v.mRow = row;
        return v;
    }
}
