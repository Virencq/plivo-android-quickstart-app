package com.plivo.plivosimplequickstart;

import android.app.Application;
import android.content.Context;

public class App extends Application {

    private static Context context;
    private PlivoBackEnd backend;

    @Override
    public void onCreate() {
        super.onCreate();
        context = getApplicationContext();
        Utils.options.put("context", getApplicationContext());
        Utils.options.put("sharedContext", getApplicationContext());
        backend = PlivoBackEnd.newInstance();
        backend.init(BuildConfig.DEBUG);
    }

    public static Context getContext() {
        return context;
    }

    public PlivoBackEnd backend() {
        return backend;
    }
}
