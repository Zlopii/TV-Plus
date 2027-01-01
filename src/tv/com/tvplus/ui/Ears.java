// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import androidx.media3.common.*;

/** Player events, with the size of the picture in plain numbers. */
abstract class Ears implements Player.Listener {
    void size(int w, int h, float x) { }
    @Override public void onVideoSizeChanged(VideoSize v) { size(v.width, v.height, v.pixelWidthHeightRatio); }
}
