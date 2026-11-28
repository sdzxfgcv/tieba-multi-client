package com.tieba.multi.client;

import android.app.Application;

public class TiebaApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        ImageLoader.init(this);
        TiebaApi.initDataCache(this);
        HistoryManager.init(this);
    }
}
