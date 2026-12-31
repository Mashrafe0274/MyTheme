package com.mashrafe.mytheme;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

import java.util.Random;

/** Procedural wallpaper art, shared by the UI and background receivers. */
final class Art {
    private Art() {}

    static Bitmap render(String seed, int c1, int c2, int c3, int pat, int width, int height) {
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp); Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setShader(new LinearGradient(0, 0, width, height, new int[]{c1, c2, c1}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, pt); pt.setShader(null);
        Random rnd = new Random(seed.hashCode());
        pt.setColor(c3);
        switch (pat) {
            case 1:
                for (int i = 0; i < 26; i++) { pt.setAlpha(40 + rnd.nextInt(120));
                    c.drawCircle(rnd.nextInt(width), rnd.nextInt(height), 8 + rnd.nextInt(Math.max(9, width/5)), pt); }
                break;
            case 2:
                for (int k = 0; k < 5; k++) { pt.setAlpha(60 + k * 30); Path path = new Path();
                    float y0 = height * (0.45f + k * 0.12f); path.moveTo(0, y0);
                    for (int x = 0; x <= width; x += width/8) path.quadTo(x + width/16f, y0 - height/14f, x + width/8f, y0);
                    path.lineTo(width, height); path.lineTo(0, height); path.close(); c.drawPath(path, pt); }
                break;
            case 3:
                for (int k = 0; k < 3; k++) { pt.setAlpha(90 + k * 60); Path path = new Path();
                    float base = height * (0.62f + k * 0.13f); path.moveTo(0, base);
                    for (int i = 0; i <= 4; i++) { path.lineTo(width * i / 4f + width/8f, base - height * (0.22f - k*0.04f) * (0.6f + rnd.nextFloat()*0.7f));
                        path.lineTo(width * (i+1) / 4f, base); }
                    path.lineTo(width, height); path.lineTo(0, height); path.close(); c.drawPath(path, pt); }
                pt.setAlpha(230); c.drawCircle(width*0.78f, height*0.18f, width*0.09f, pt);
                break;
            case 4:
                for (int i = 0; i < 140; i++) { pt.setAlpha(90 + rnd.nextInt(165));
                    c.drawCircle(rnd.nextInt(width), rnd.nextInt(height), 1 + rnd.nextInt(3), pt); }
                pt.setAlpha(240); c.drawCircle(width*0.76f, height*0.2f, width*0.1f, pt);
                pt.setColor(c1); c.drawCircle(width*0.72f, height*0.17f, width*0.09f, pt);
                break;
            case 5:
                pt.setAlpha(70);
                for (int i = -4; i < 12; i++) { Path path = new Path();
                    path.moveTo(i * width/6f, height); path.lineTo(i * width/6f + width/3f, 0);
                    path.lineTo(i * width/6f + width/3f + width/12f, 0); path.lineTo(i * width/6f + width/12f, height);
                    path.close(); c.drawPath(path, pt); }
                break;
            case 6:
                pt.setAlpha(235); c.drawCircle(width/2f, height*0.42f, width*0.2f, pt);
                pt.setAlpha(90); c.drawCircle(width/2f, height*0.42f, width*0.3f, pt);
                pt.setColor(c1); pt.setAlpha(200);
                Path hill = new Path(); hill.moveTo(0, height*0.72f);
                hill.quadTo(width*0.3f, height*0.58f, width*0.55f, height*0.72f);
                hill.quadTo(width*0.8f, height*0.84f, width, height*0.7f);
                hill.lineTo(width, height); hill.lineTo(0, height); hill.close(); c.drawPath(hill, pt);
                break;
            default:
                pt.setAlpha(110); pt.setStrokeWidth(Math.max(2, width/180f)); pt.setStyle(Paint.Style.STROKE);
                for (int i = 1; i < 8; i++) { c.drawLine(width*i/8f, 0, width*i/8f, height, pt);
                    c.drawLine(0, height*i/8f, width, height*i/8f, pt); }
                pt.setStyle(Paint.Style.FILL); pt.setAlpha(220);
                for (int i = 0; i < 18; i++) c.drawCircle(rnd.nextInt(width), rnd.nextInt(height), width/60f, pt);
        }
        pt.setAlpha(255);
        overlay(c, seed, c1, c3, width, height);
        return bmp;
    }

    /** Simple silhouette so the picture matches its name (cat, owl, sea,
     *  skyline, mountains, trees...). Honest pattern art, not a photo. */
    static void overlay(Canvas c, String seed, int c1, int c3, int w, int h) {
        String s = seed == null ? "" : seed.toLowerCase(java.util.Locale.ROOT);
        // Catalog ids all start with "cat-" (catalog, not cat): strip that
        // prefix so every catalog wallpaper does not get a cat silhouette.
        if (s.startsWith("cat-")) s = s.substring(4);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        int ink = android.graphics.Color.argb(215, 4, 10, 8);
        pt.setColor(ink);
        float cx = w * 0.5f, gy = h * 0.78f;
        // ground hill for most subjects
        Path hill = new Path(); hill.moveTo(0, gy);
        hill.quadTo(w*0.3f, gy-h*0.06f, w*0.55f, gy);
        hill.quadTo(w*0.8f, gy+h*0.05f, w, gy-h*0.02f);
        hill.lineTo(w, h); hill.lineTo(0, h); hill.close(); c.drawPath(hill, pt);
        if (s.contains("cat")) {
            c.drawOval(cx-w*0.16f, gy-h*0.16f, cx+w*0.16f, gy, pt); // body
            c.drawCircle(cx, gy-h*0.20f, w*0.11f, pt); // head
            Path ear = new Path();
            ear.moveTo(cx-w*0.10f, gy-h*0.27f); ear.lineTo(cx-w*0.09f, gy-h*0.34f); ear.lineTo(cx-w*0.02f, gy-h*0.29f); ear.close();
            ear.moveTo(cx+w*0.10f, gy-h*0.27f); ear.lineTo(cx+w*0.09f, gy-h*0.34f); ear.lineTo(cx+w*0.02f, gy-h*0.29f); ear.close();
            c.drawPath(ear, pt);
            pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(w*0.03f); pt.setStrokeCap(Paint.Cap.ROUND);
            Path tail = new Path(); tail.moveTo(cx+w*0.14f, gy-h*0.03f);
            tail.quadTo(cx+w*0.30f, gy-h*0.05f, cx+w*0.28f, gy-h*0.20f); c.drawPath(tail, pt);
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(c3); pt.setAlpha(235);
            c.drawCircle(cx-w*0.04f, gy-h*0.21f, w*0.012f, pt);
            c.drawCircle(cx+w*0.04f, gy-h*0.21f, w*0.012f, pt);
        } else if (s.contains("owl") || s.contains("penguin") || s.contains("panda")) {
            c.drawOval(cx-w*0.13f, gy-h*0.30f, cx+w*0.13f, gy, pt);
            pt.setColor(c3); pt.setAlpha(240);
            c.drawCircle(cx-w*0.05f, gy-h*0.24f, w*0.028f, pt);
            c.drawCircle(cx+w*0.05f, gy-h*0.24f, w*0.028f, pt);
            pt.setColor(ink);
            Path beak = new Path(); beak.moveTo(cx-w*0.03f, gy-h*0.20f);
            beak.lineTo(cx+w*0.03f, gy-h*0.20f); beak.lineTo(cx, gy-h*0.16f); beak.close(); c.drawPath(beak, pt);
        } else if (s.contains("bird") || s.contains("eagle") || s.contains("butterfly")) {
            for (int i = 0; i < 5; i++) {
                float bx = w*(0.25f+i*0.13f), by = h*(0.30f+(i%2)*0.07f), r = w*0.045f;
                pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(w*0.012f); pt.setStrokeCap(Paint.Cap.ROUND);
                Path wing = new Path(); wing.moveTo(bx-r, by);
                wing.quadTo(bx-r*0.4f, by-r*0.8f, bx, by);
                wing.quadTo(bx+r*0.4f, by-r*0.8f, bx+r, by); c.drawPath(wing, pt);
            }
            pt.setStyle(Paint.Style.FILL);
        } else if (s.contains("whale") || s.contains("fish")) {
            Path body = new Path(); body.moveTo(cx-w*0.28f, gy-h*0.12f);
            body.quadTo(cx, gy-h*0.30f, cx+w*0.24f, gy-h*0.12f);
            body.quadTo(cx, gy-h*0.02f, cx-w*0.28f, gy-h*0.12f); c.drawPath(body, pt);
            Path tail = new Path(); tail.moveTo(cx+w*0.22f, gy-h*0.12f);
            tail.lineTo(cx+w*0.34f, gy-h*0.24f); tail.lineTo(cx+w*0.32f, gy-h*0.04f); tail.close(); c.drawPath(tail, pt);
            pt.setColor(c3); c.drawCircle(cx-w*0.16f, gy-h*0.14f, w*0.014f, pt);
        } else if (s.contains("deer") || s.contains("horse") || s.contains("lion") || s.contains("tiger")
                || s.contains("elephant") || s.contains("wolf") || s.contains("fox") || s.contains("dragon")) {
            c.drawOval(cx-w*0.20f, gy-h*0.22f, cx+w*0.16f, gy-h*0.08f, pt); // body
            c.drawCircle(cx+w*0.20f, gy-h*0.26f, w*0.075f, pt); // head
            Path ear = new Path();
            ear.moveTo(cx+w*0.15f, gy-h*0.32f); ear.lineTo(cx+w*0.16f, gy-h*0.40f); ear.lineTo(cx+w*0.21f, gy-h*0.33f); ear.close();
            ear.moveTo(cx+w*0.23f, gy-h*0.32f); ear.lineTo(cx+w*0.27f, gy-h*0.40f); ear.lineTo(cx+w*0.28f, gy-h*0.31f); ear.close();
            c.drawPath(ear, pt);
            for (float lx : new float[]{-0.15f,-0.06f,0.07f,0.13f})
                c.drawRect(cx+w*lx, gy-h*0.10f, cx+w*lx+w*0.035f, gy, pt);
            pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(w*0.025f); pt.setStrokeCap(Paint.Cap.ROUND);
            Path tail = new Path(); tail.moveTo(cx-w*0.19f, gy-h*0.18f);
            tail.quadTo(cx-w*0.30f, gy-h*0.14f, cx-w*0.28f, gy-h*0.28f); c.drawPath(tail, pt);
            pt.setStyle(Paint.Style.FILL);
        } else if (s.contains("rabbit") || s.contains("astronaut") || s.contains("robot") || s.contains("mecha")) {
            c.drawCircle(cx, gy-h*0.20f, w*0.13f, pt);
            c.drawOval(cx-w*0.11f, gy-h*0.14f, cx+w*0.11f, gy, pt);
            if (s.contains("rabbit")) {
                c.drawOval(cx-w*0.10f, gy-h*0.46f, cx-w*0.02f, gy-h*0.30f, pt);
                c.drawOval(cx+w*0.02f, gy-h*0.46f, cx+w*0.10f, gy-h*0.30f, pt);
            }
            pt.setColor(c3); pt.setAlpha(235);
            c.drawCircle(cx-w*0.045f, gy-h*0.21f, w*0.016f, pt);
            c.drawCircle(cx+w*0.045f, gy-h*0.21f, w*0.016f, pt);
        } else if (s.contains("sea") || s.contains("ocean") || s.contains("beach") || s.contains("lake")
                || s.contains("river") || s.contains("lagoon") || s.contains("delta") || s.contains("pier")
                || s.contains("cliff") || s.contains("bazar") || s.contains("martin")) {
            pt.setColor(c3);
            for (int k = 0; k < 4; k++) {
                pt.setAlpha(120 + k*30);
                Path wave = new Path(); float y0 = gy - h*0.10f + k*h*0.045f;
                wave.moveTo(0, y0);
                for (int x = 0; x <= w; x += w/6) wave.quadTo(x+w/12f, y0-h*0.025f, x+w/6f, y0);
                wave.lineTo(w, h); wave.lineTo(0, h); wave.close(); c.drawPath(wave, pt);
            }
            pt.setAlpha(255); pt.setColor(ink);
            Path boat = new Path(); boat.moveTo(cx-w*0.16f, gy-h*0.12f);
            boat.lineTo(cx+w*0.16f, gy-h*0.12f); boat.lineTo(cx+w*0.09f, gy-h*0.05f);
            boat.lineTo(cx-w*0.09f, gy-h*0.05f); boat.close(); c.drawPath(boat, pt);
            Path sail = new Path(); sail.moveTo(cx, gy-h*0.12f); sail.lineTo(cx, gy-h*0.34f);
            sail.lineTo(cx+w*0.13f, gy-h*0.12f); sail.close(); c.drawPath(sail, pt);
        } else if (s.contains("city") || s.contains("skyline") || s.contains("tokyo") || s.contains("paris")
                || s.contains("dubai") || s.contains("office") || s.contains("boardroom") || s.contains("street")
                || s.contains("town") || s.contains("istanbul") || s.contains("bridge")) {
            java.util.Random r = new java.util.Random(seed.hashCode());
            float x = w*0.04f;
            while (x < w*0.92f) {
                float bw = w*(0.07f+r.nextFloat()*0.07f), bh = h*(0.16f+r.nextFloat()*0.26f);
                c.drawRect(x, gy-bh, x+bw, gy, pt);
                pt.setColor(c3);
                for (int wy = 0; wy < 6; wy++) for (int wx = 0; wx < 3; wx++)
                    if (r.nextBoolean()) c.drawRect(x+bw*0.15f+wx*bw*0.28f, gy-bh+h*0.02f+wy*bh*0.14f,
                        x+bw*0.15f+wx*bw*0.28f+bw*0.14f, gy-bh+h*0.035f+wy*bh*0.14f, pt);
                pt.setColor(ink); x += bw + w*0.015f;
            }
        } else if (s.contains("castle") || s.contains("temple") || s.contains("pagoda") || s.contains("shrine")
                || s.contains("cabin") || s.contains("domes")) {
            c.drawRect(cx-w*0.18f, gy-h*0.22f, cx+w*0.18f, gy, pt);
            c.drawRect(cx-w*0.24f, gy-h*0.30f, cx-w*0.12f, gy, pt);
            c.drawRect(cx+w*0.12f, gy-h*0.30f, cx+w*0.24f, gy, pt);
            Path roof = new Path();
            roof.moveTo(cx-w*0.26f, gy-h*0.30f); roof.lineTo(cx-w*0.18f, gy-h*0.42f); roof.lineTo(cx-w*0.10f, gy-h*0.30f); roof.close();
            roof.moveTo(cx+w*0.10f, gy-h*0.30f); roof.lineTo(cx+w*0.18f, gy-h*0.42f); roof.lineTo(cx+w*0.26f, gy-h*0.30f); roof.close();
            roof.moveTo(cx-w*0.20f, gy-h*0.22f); roof.lineTo(cx, gy-h*0.36f); roof.lineTo(cx+w*0.20f, gy-h*0.22f); roof.close();
            c.drawPath(roof, pt);
            pt.setColor(c3); c.drawRect(cx-w*0.035f, gy-h*0.13f, cx+w*0.035f, gy, pt);
        } else if (s.contains("forest") || s.contains("pine") || s.contains("tree") || s.contains("bamboo")
                || s.contains("leaf") || s.contains("leaves") || s.contains("fern") || s.contains("garden")
                || s.contains("blossom") || s.contains("sakura") || s.contains("cherry") || s.contains("lotus")
                || s.contains("mushroom") || s.contains("sundarbans") || s.contains("ivy") || s.contains("moss")) {
            java.util.Random r = new java.util.Random(seed.hashCode());
            for (int i = 0; i < 7; i++) {
                float tx = w*(0.10f+i*0.13f), th = h*(0.20f+r.nextFloat()*0.16f);
                c.drawRect(tx-w*0.012f, gy-th*0.35f, tx+w*0.012f, gy, pt);
                Path pine = new Path();
                pine.moveTo(tx-w*0.07f, gy-th*0.30f); pine.lineTo(tx, gy-th); pine.lineTo(tx+w*0.07f, gy-th*0.30f); pine.close();
                c.drawPath(pine, pt);
            }
            pt.setColor(c3); pt.setAlpha(220);
            for (int i = 0; i < 14; i++) c.drawCircle(r.nextInt(w), (int)(gy-h*0.30f+r.nextFloat()*h*0.25f), w*0.012f, pt);
        } else if (s.contains("mountain") || s.contains("peak") || s.contains("alps") || s.contains("valley")
                || s.contains("canyon") || s.contains("glacier") || s.contains("sajek") || s.contains("ridge")
                || s.contains("highlands") || s.contains("dune") || s.contains("volcano")) {
            Path m = new Path();
            m.moveTo(0, gy); m.lineTo(w*0.28f, gy-h*0.34f); m.lineTo(w*0.48f, gy-h*0.14f);
            m.lineTo(w*0.68f, gy-h*0.40f); m.lineTo(w, gy); m.close(); c.drawPath(m, pt);
            pt.setColor(android.graphics.Color.WHITE); pt.setAlpha(230);
            Path snow = new Path();
            snow.moveTo(w*0.62f, gy-h*0.33f); snow.lineTo(w*0.68f, gy-h*0.40f); snow.lineTo(w*0.74f, gy-h*0.33f);
            snow.lineTo(w*0.70f, gy-h*0.30f); snow.lineTo(w*0.66f, gy-h*0.32f); snow.close(); c.drawPath(snow, pt);
        } else if (s.contains("circuit") || s.contains("grid") || s.contains("terminal") || s.contains("ai-core")
                || s.contains("quantum") || s.contains("graph") || s.contains("digital") || s.contains("hologram")) {
            pt.setColor(c3); pt.setAlpha(220);
            pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(w*0.008f);
            java.util.Random r = new java.util.Random(seed.hashCode());
            for (int i = 0; i < 9; i++) {
                float x = w*(0.12f+r.nextFloat()*0.7f), y = h*(0.18f+r.nextFloat()*0.45f);
                c.drawLine(x, y, x+w*0.16f, y, pt); c.drawLine(x+w*0.16f, y, x+w*0.16f, y+h*0.08f, pt);
                pt.setStyle(Paint.Style.FILL); c.drawCircle(x, y, w*0.014f, pt);
                c.drawCircle(x+w*0.16f, y+h*0.08f, w*0.014f, pt);
                pt.setStyle(Paint.Style.STROKE);
            }
            pt.setStyle(Paint.Style.FILL);
        }
    }
}
