package lk.imesh.maxremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Makes a TV-sized, upright JPEG copy of a photo. */
final class PhotoPrep {
    private static final int MAX_EDGE = 1920;

    private PhotoPrep() { }

    static File prepare(Context context, Uri uri, int number) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        decode(context, uri, options);
        int longest = Math.max(options.outWidth, options.outHeight);
        if (longest <= 0) throw new IOException("Not a readable picture");
        int sample = 1;
        while (longest / (sample * 2) >= MAX_EDGE) sample *= 2;
        options.inJustDecodeBounds = false;
        options.inSampleSize = sample;
        Bitmap bitmap = decode(context, uri, options);
        if (bitmap == null) throw new IOException("Could not decode the picture");

        float scale = Math.min(1f, MAX_EDGE / (float) Math.max(bitmap.getWidth(), bitmap.getHeight()));
        Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);
        orient(context, uri, matrix);
        Bitmap result = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);

        File file = new File(context.getCacheDir(), "cast" + number + ".jpg");
        try (OutputStream out = new FileOutputStream(file)) {
            if (!result.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                throw new IOException("Could not save the picture");
            }
        } finally {
            if (result != bitmap) result.recycle();
            bitmap.recycle();
        }
        return file;
    }

    private static Bitmap decode(Context context, Uri uri, BitmapFactory.Options options) throws IOException {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(in, null, options);
        }
    }

    private static void orient(Context context, Uri uri, Matrix matrix) {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            int value = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            switch (value) {
                case 2: matrix.postScale(-1, 1); break;
                case 3: matrix.postRotate(180); break;
                case 4: matrix.postScale(1, -1); break;
                case 5: matrix.postRotate(90); matrix.postScale(-1, 1); break;
                case 6: matrix.postRotate(90); break;
                case 7: matrix.postRotate(-90); matrix.postScale(-1, 1); break;
                case 8: matrix.postRotate(-90); break;
                default: break;
            }
        } catch (Exception ignored) {
            // Pictures without camera information are shown as they are.
        }
    }
}
