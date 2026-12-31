package lk.imesh.maxremote;

import android.view.View;

/** One of the screens behind the bottom bar. */
abstract class Page {
    final MainActivity app;

    Page(MainActivity app) { this.app = app; }

    abstract View view();

    void onShow() { }

    void onHide() { }

    void onConnection(boolean connected) { }
}
