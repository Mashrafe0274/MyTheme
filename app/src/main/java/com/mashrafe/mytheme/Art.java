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
        return bmp;
    }
}
