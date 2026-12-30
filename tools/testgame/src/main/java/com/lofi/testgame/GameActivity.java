package com.lofi.testgame;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

/** ترسم بلا توقف مثل اللعبة، وتكتب حجم شاشتها في السجل */
public class GameActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new Moving(this));
    }

    private static final class Moving extends View {
        private final Paint paint = new Paint();
        private int x;

        Moving(Context context) {
            super(context);
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            Log.i("LofiTestGame", "size " + width + "x" + height);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.DKGRAY);
            paint.setColor(Color.GREEN);
            x = (x + 7) % Math.max(1, getWidth());
            canvas.drawRect(x, 100, x + 120, 220, paint);
            postInvalidateOnAnimation();
        }
    }
}
