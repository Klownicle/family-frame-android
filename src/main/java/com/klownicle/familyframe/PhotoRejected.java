package com.klownicle.familyframe;

import java.io.IOException;

/** A response arrived, but its photo bytes cannot be safely used by this frame. */
final class PhotoRejected extends IOException {
    PhotoRejected(String message){super(message);}
}
