package com.gathin.tvhome;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.TextClock;

public final class PersianTextClock extends TextClock {
    public PersianTextClock(Context context, AttributeSet attributes) {
        super(context, attributes);
        setTimeZone("GMT+03:30");
    }

    @Override public void setText(CharSequence text, BufferType type) {
        super.setText(text == null ? null : IranCalendar.digits(text.toString()), type);
    }
}
