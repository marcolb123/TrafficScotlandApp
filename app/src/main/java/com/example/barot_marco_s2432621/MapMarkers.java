package com.example.barot_marco_s2432621;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;

import java.util.HashMap;
import java.util.Map;

/** Round map pins: a category-coloured circle with the situation's icon in white. */
public final class MapMarkers {

    private MapMarkers() {}

    private static final Map<String, BitmapDescriptor> CACHE = new HashMap<>();

    public static BitmapDescriptor pin(Context c, TrafficSituations s) {
        int color = SituationStyle.accent(c, s);
        int icon = SituationStyle.icon(s);
        String key = color + ":" + icon;
        BitmapDescriptor cached = CACHE.get(key);
        if (cached != null) return cached;

        int size = (int) SituationStyle.dp(c, 30);
        int ring = (int) SituationStyle.dp(c, 2);
        int iconPad = (int) SituationStyle.dp(c, 7);

        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        paint.setColor(Color.WHITE);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        paint.setColor(color);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - ring, paint);

        Drawable glyph = ContextCompat.getDrawable(c, icon);
        if (glyph != null) {
            glyph = glyph.mutate();
            glyph.setTint(isLight(color) ? Color.BLACK : Color.WHITE);
            glyph.setBounds(iconPad, iconPad, size - iconPad, size - iconPad);
            glyph.draw(canvas);
        }

        BitmapDescriptor descriptor = BitmapDescriptorFactory.fromBitmap(bitmap);
        CACHE.put(key, descriptor);
        return descriptor;
    }

    private static boolean isLight(int color) {
        double luminance = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255;
        return luminance > 0.6;
    }
}
