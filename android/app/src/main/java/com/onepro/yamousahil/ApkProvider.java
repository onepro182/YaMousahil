package com.onepro.yamousahil;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Fournit l'APK telecharge au programme d'installation Android via un content://
 * (obligatoire depuis Android 7 : un file:// serait refuse).
 */
public class ApkProvider extends ContentProvider {

    public static final String AUTHORITY = "com.onepro.yamousahil.apk";

    public static Uri uriFor(File apk) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(apk.getName()).build();
    }

    private File resolve(Uri uri) {
        try {
            String name = uri.getLastPathSegment();
            if (name == null || name.isEmpty() || name.contains("/") || name.contains("..")) return null;
            File dir = new File(getContext().getCacheDir(), "apk");
            File f = new File(dir, name);
            return f.isFile() ? f : null;
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolve(uri);
        if (f == null) throw new FileNotFoundException(String.valueOf(uri));
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
