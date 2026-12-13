package com.lectorpdf.app;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** PdfRenderer no es seguro entre hilos: tras el constructor, todo pasa por un único hilo. */
class PdfDoc {
    private final PdfRenderer renderer;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** Proporción alto/ancho de cada página. */
    final float[] ratios;
    private volatile boolean closed;

    PdfDoc(ParcelFileDescriptor fd) throws IOException {
        renderer = new PdfRenderer(fd);
        ratios = new float[renderer.getPageCount()];
        for (int i = 0; i < ratios.length; i++) {
            try (PdfRenderer.Page p = renderer.openPage(i)) {
                ratios[i] = (float) p.getHeight() / p.getWidth();
            }
        }
    }

    void render(int index, int width, Consumer<Bitmap> done) {
        if (closed) return;
        worker.execute(() -> {
            if (closed) return;
            Bitmap bmp = null;
            try (PdfRenderer.Page p = renderer.openPage(index)) {
                int height = Math.max(1, Math.round(width * ratios[index]));
                bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bmp.eraseColor(Color.WHITE);
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } catch (Exception | OutOfMemoryError e) {
                bmp = null;
            }
            done.accept(bmp);
        });
    }

    void close() {
        if (closed) return;
        closed = true;
        worker.execute(renderer::close);
        worker.shutdown();
    }
}
