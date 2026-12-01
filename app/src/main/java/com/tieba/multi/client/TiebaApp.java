package com.tieba.multi.client;

import android.app.Application;

public class TiebaApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        ImageLoader.init(this);
        TiebaApi.initDataCache(this);
        TiebaApi.initCuid(this);   // 固定设备标识，用于免登录首页推荐
        HistoryManager.init(this);
    }
}
