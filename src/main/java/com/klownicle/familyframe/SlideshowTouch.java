package com.klownicle.familyframe;

/** Keeps a visible control from disappearing between its DOWN and UP events. */
final class SlideshowTouch {
    private boolean held;
    void begin(boolean interactive){held=interactive;}
    void end(){held=false;}
    boolean held(){return held;}
    boolean mayHide(long now,long deadline){return !held&&now>deadline;}
}
