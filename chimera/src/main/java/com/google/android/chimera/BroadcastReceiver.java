package com.google.android.chimera;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Bundle;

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

    public abstract void onReceive(Context context, Intent intent);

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
