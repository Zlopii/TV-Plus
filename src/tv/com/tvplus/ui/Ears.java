package com.tvplus.ui;

import com.google.android.exoplayer2.*;
import com.google.android.exoplayer2.source.TrackGroupArray;
import com.google.android.exoplayer2.trackselection.TrackSelectionArray;
import com.google.android.exoplayer2.video.VideoListener;

/** Player events nobody asked for. */
abstract class Ears implements Player.EventListener, VideoListener {
    @Override public void onRenderedFirstFrame() { }
    @Override public void onVideoSizeChanged(int w, int h, int r, float x) { }
    @Override public void onSurfaceSizeChanged(int w, int h) { }
    @Override public void onIsPlayingChanged(boolean b) { }
    @Override public void onLoadingChanged(boolean b) { }
    @Override public void onPlaybackParametersChanged(PlaybackParameters p) { }
    @Override public void onPlaybackSuppressionReasonChanged(int i) { }
    @Override public void onPlayerStateChanged(boolean b, int i) { }
    @Override public void onPositionDiscontinuity(int i) { }
    @Override public void onRepeatModeChanged(int i) { }
    @Override public void onSeekProcessed() { }
    @Override public void onShuffleModeEnabledChanged(boolean b) { }
    @Override public void onTimelineChanged(Timeline t, int i) { }
    @Override public void onTimelineChanged(Timeline t, Object o, int i) { }
    @Override public void onTracksChanged(TrackGroupArray g, TrackSelectionArray s) { }
    @Override public void onPlayerError(ExoPlaybackException e) { }
}
