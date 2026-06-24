package com.google.android.chimera;

import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;

/**
 * Chimera ContentProvider — module-side base class.
 *
 * GMS equivalent: com.google.android.chimera.ContentProvider
 * Hierarchy in GMS:
 *   ContextWrapper
 *     └── chimera.ContentProvider (this)
 *           └── module's actual provider impl
 *
 * The proxy (ChimeraContentProviderProxy) holds an instance of this class
 * and delegates all provider methods to it. ProxyCallbacks allows
 * the module impl to call back into the real Android ContentProvider
 * (e.g. getCallingPackage()).
 */
public abstract class ContentProvider extends ContextWrapper implements InstanceProvider {

    private android.content.ContentProvider containerProvider;
    private ProxyCallbacks callbacks;

    public interface ProxyCallbacks {
        String superGetCallingPackage();
        Context superGetContext();
        void superOnConfigurationChanged(android.content.res.Configuration config);
    }

    public ContentProvider() {
        super(null);
    }

    @Override
    public Object getChimeraImpl() {
        return this;
    }

    public android.content.ContentProvider getContainerProvider() {
        return containerProvider;
    }

    public void setProxy(android.content.ContentProvider provider, Context context) {
        this.containerProvider = provider;
        this.callbacks = (ProxyCallbacks) provider;
        attachBaseContext(context);
    }

    // Abstract methods the module must implement
    public abstract boolean onCreate();
    public abstract Cursor query(Uri uri, String[] projection, String selection,
                                 String[] selectionArgs, String sortOrder);
    public abstract String getType(Uri uri);
    public abstract Uri insert(Uri uri, ContentValues values);
    public abstract int delete(Uri uri, String selection, String[] selectionArgs);
    public abstract int update(Uri uri, ContentValues values,
                               String selection, String[] selectionArgs);

    // Optional overrides with defaults
    public Bundle call(String method, String arg, Bundle extras) {
        return null;
    }

    public void shutdown() {
    }

    public void onConfigurationChanged(android.content.res.Configuration config) {
    }

    public void onLowMemory() {
    }

    public void onTrimMemory(int level) {
    }

    public String getCallingPackage() {
        return callbacks != null ? callbacks.superGetCallingPackage() : null;
    }
}
