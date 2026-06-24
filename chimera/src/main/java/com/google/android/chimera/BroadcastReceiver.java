package com.google.android.chimera;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Bundle;

/**
 * Chimera BroadcastReceiver — module-side base class.
 *
 * GMS equivalent: com.google.android.chimera.BroadcastReceiver
 * Hierarchy in GMS:
 *   ContextWrapper
 *     └── chimera.BroadcastReceiver (this)
 *           └── module's actual receiver impl
 *
 * The proxy (ChimeraBroadcastReceiverProxy) loads this class from the
 * module APK and delegates onReceive() to it. ProxyCallbacks allows
 * the module impl to call back into the real Android BroadcastReceiver
 * (e.g. goAsync(), abortBroadcast(), getResultCode()).
 */
public abstract class BroadcastReceiver extends ContextWrapper implements InstanceProvider {

    private android.content.BroadcastReceiver containerReceiver;
    private ProxyCallbacks callbacks;

    public interface ProxyCallbacks {
        android.content.BroadcastReceiver.PendingResult superGoAsync();
        void superAbortBroadcast();
        int superGetResultCode();
        String superGetResultData();
        Bundle superGetResultExtras(boolean makeMap);
        boolean superGetAbortBroadcast();
        void superSetResultCode(int code);
        void superSetResultData(String data);
        void superSetResultExtras(Bundle extras);
        void superSetResult(int code, String data, Bundle extras);
    }

    public BroadcastReceiver() {
        super(null);
    }

    @Override
    public Object getChimeraImpl() {
        return this;
    }

    public android.content.BroadcastReceiver getContainerReceiver() {
        return containerReceiver;
    }

    public void setProxy(android.content.BroadcastReceiver receiver, Context context) {
        this.containerReceiver = receiver;
        this.callbacks = (ProxyCallbacks) receiver;
        attachBaseContext(context);
    }

    // The module must implement this
    public abstract void onReceive(Context context, Intent intent);

    // Delegation to container receiver
    public android.content.BroadcastReceiver.PendingResult goAsync() {
        return callbacks != null ? callbacks.superGoAsync() : null;
    }

    public void abortBroadcast() {
        if (callbacks != null) callbacks.superAbortBroadcast();
    }

    public int getResultCode() {
        return callbacks != null ? callbacks.superGetResultCode() : 0;
    }

    public String getResultData() {
        return callbacks != null ? callbacks.superGetResultData() : null;
    }

    public Bundle getResultExtras(boolean makeMap) {
        return callbacks != null ? callbacks.superGetResultExtras(makeMap) : null;
    }

    public boolean getAbortBroadcast() {
        return callbacks != null && callbacks.superGetAbortBroadcast();
    }

    public void setResultCode(int code) {
        if (callbacks != null) callbacks.superSetResultCode(code);
    }

    public void setResultData(String data) {
        if (callbacks != null) callbacks.superSetResultData(data);
    }

    public void setResultExtras(Bundle extras) {
        if (callbacks != null) callbacks.superSetResultExtras(extras);
    }

    public void setResult(int code, String data, Bundle extras) {
        if (callbacks != null) callbacks.superSetResult(code, data, extras);
    }
}
