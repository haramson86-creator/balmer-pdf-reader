package com.lectorpdf.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Páginas en vertical con desplazamiento, zoom con dos dedos y doble toque. */
class PdfView extends View {
    interface PageListener { void onPage(int page, int total); }

    private static final float MAX_ZOOM = 5f;
    private static final int MAX_BITMAP_WIDTH = 2400;

    private PdfDoc doc;
    private PageListener listener;
    private float zoom = 1f, scrollX, scrollY;
    /** Posición superior de cada página con zoom 1. */
    private float[] tops;
    private float totalHeight;
    private final float gap;
    private final Map<Integer, Bitmap> pages = new HashMap<>();
    private final Set<Integer> pending = new HashSet<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF dst = new RectF();
    private final OverScroller scroller;
    private final GestureDetector gestures;
    private final ScaleGestureDetector scaler;
    private int lastPage = -1;

    PdfView(Context context) {
        super(context);
        gap = 8 * getResources().getDisplayMetrics().density;
        scroller = new OverScroller(context);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {
                scroller.forceFinished(true);
                return true;
            }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                scrollX += dx;
                scrollY += dy;
                clamp();
                invalidate();
                return true;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                scroller.fling((int) scrollX, (int) scrollY, (int) -vx, (int) -vy,
                        0, (int) maxX(), 0, (int) maxY());
                postInvalidateOnAnimation();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                zoomTo(zoom > 1.05f ? 1f : 2.5f, e.getX(), e.getY());
                renderSharp();
                return true;
            }
        });
        scaler = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                zoomTo(zoom * d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) {
                renderSharp();
            }
        });
    }

    void setPageListener(PageListener l) { listener = l; }

    void setDocument(PdfDoc d) {
        close();
        doc = d;
        zoom = 1f;
        scrollX = scrollY = 0;
        layoutPages();
        invalidate();
    }

    void close() {
        if (doc != null) doc.close();
        doc = null;
        tops = null;
        pages.clear();
        pending.clear();
        lastPage = -1;
        scroller.forceFinished(true);
        invalidate();
    }

    private void layoutPages() {
        if (doc == null || getWidth() == 0) return;
        tops = new float[doc.ratios.length];
        float y = 0;
        for (int i = 0; i < tops.length; i++) {
            tops[i] = y;
            y += getWidth() * doc.ratios[i] + gap;
        }
        totalHeight = Math.max(0, y - gap);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float position = totalHeight > 0 && tops != null ? scrollY / (totalHeight * zoom) : 0;
        pages.clear();
        pending.clear();
        layoutPages();
        scrollY = position * totalHeight * zoom;
        clamp();
    }

    private float maxX() { return Math.max(0, getWidth() * zoom - getWidth()); }
    private float maxY() { return Math.max(0, totalHeight * zoom - getHeight()); }

    private void clamp() {
        scrollX = Math.max(0, Math.min(scrollX, maxX()));
        scrollY = Math.max(0, Math.min(scrollY, maxY()));
    }

    private void zoomTo(float target, float fx, float fy) {
        float z = Math.max(1f, Math.min(target, MAX_ZOOM));
        float k = z / zoom;
        scrollX = (scrollX + fx) * k - fx;
        scrollY = (scrollY + fy) * k - fy;
        zoom = z;
        clamp();
        invalidate();
    }

    private int targetWidth() {
        return Math.min(MAX_BITMAP_WIDTH, Math.round(getWidth() * zoom));
    }

    /** Vuelve a dibujar las páginas visibles con la resolución del zoom actual. */
    private void renderSharp() {
        if (tops == null) return;
        for (int i : pages.keySet()) request(i);
        invalidate();
    }

    private void request(int index) {
        final PdfDoc d = doc;
        final int width = targetWidth();
        Bitmap have = pages.get(index);
        if (d == null || width <= 0 || (have != null && have.getWidth() == width) || !pending.add(index)) return;
        d.render(index, width, bmp -> post(() -> {
            if (d != doc) return;
            pending.remove(index);
            if (bmp != null) {
                pages.put(index, bmp);
                invalidate();
            }
        }));
    }

    @Override protected void onDraw(Canvas canvas) {
        if (doc == null) return;
        if (tops == null) layoutPages();
        if (tops == null) return;
        int first = -1, last = -1, current = 0;
        for (int i = 0; i < tops.length; i++) {
            float top = tops[i] * zoom - scrollY;
            float bottom = top + getWidth() * doc.ratios[i] * zoom;
            if (bottom < 0) continue;
            if (top > getHeight()) break;
            if (first < 0) first = i;
            last = i;
            if (top <= getHeight() / 2f) current = i;
            dst.set(-scrollX, top, getWidth() * zoom - scrollX, bottom);
            Bitmap bmp = pages.get(i);
            if (bmp != null) {
                canvas.drawBitmap(bmp, null, dst, paint);
            } else {
                paint.setColor(Color.WHITE);
                canvas.drawRect(dst, paint);
                request(i);
            }
        }
        if (first < 0) return;
        // Libera las páginas lejanas y adelanta las vecinas.
        final int lo = first - 1, hi = last + 1;
        pages.keySet().removeIf(i -> i < lo || i > hi);
        if (lo >= 0 && !pages.containsKey(lo)) request(lo);
        if (hi < tops.length && !pages.containsKey(hi)) request(hi);
        current = Math.max(current, first);
        if (current != lastPage && listener != null) {
            lastPage = current;
            final int page = current + 1, total = tops.length;
            post(() -> listener.onPage(page, total));
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        scaler.onTouchEvent(e);
        if (!scaler.isInProgress()) gestures.onTouchEvent(e);
        int action = e.getActionMasked();
        // Tras desplazarse con zoom, las páginas nuevas pueden necesitar más resolución.
        if (action == MotionEvent.ACTION_UP) renderSharp();
        return true;
    }

    @Override public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollX = scroller.getCurrX();
            scrollY = scroller.getCurrY();
            clamp();
            postInvalidateOnAnimation();
        }
    }
}
