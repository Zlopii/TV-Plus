// TV-Plus · Built by Zlopii
package com.example.idan.box.tv.widget;

import android.content.Context;

/** Builds the row holder that the original click code reads its row from. */
public final class TvpRow {
    public static RowPresenter.ViewHolder holder(Context c, Row row) { return new RowPresenter.ViewHolder((Object) row); }
}
