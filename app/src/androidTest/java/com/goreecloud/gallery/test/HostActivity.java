// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery.test;

import android.app.Activity;
import android.app.ActivityOptions;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.SizeF;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/**
 * A small home screen for tests. It runs in the test app's own process, so Gallery's widgets are drawn by another app,
 * like on a real phone. It is written in Java because the test app does not carry the Kotlin library.
 */
public class HostActivity extends Activity {
    /** One for the whole test app. An old page that closes late would otherwise stop the news for the new page. */
    private static AppWidgetHost host;
    private LinearLayout page;
    private int waiting;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (host == null) { host = new AppWidgetHost(getApplicationContext(), 7); host.startListening(); }
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        setContentView(page);
        show(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); show(intent); }

    /** Android 14 lets an app open a page of another app only while it is in front. A real home screen always is. */
    @Override public void onWindowFocusChanged(boolean front) {
        super.onWindowFocusChanged(front);
        if (!front || waiting == 0) return;
        int id = waiting; waiting = 0;
        Bundle may = null;
        if (android.os.Build.VERSION.SDK_INT >= 34)
            may = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
        host.startAppWidgetConfigureActivityForResult(this, id, 0, 1, may);
    }

    /** "widgets" holds texts such as "DayWidget 265 151". "ask" opens the page that Gallery shows when a widget is added. */
    private void show(Intent intent) {
        boolean dark = intent.getBooleanExtra("dark", false);
        int[] colors = dark ? new int[] {0xFF10131F, 0xFF1D2030, 0xFF2B2230} : new int[] {0xFFC9D3E8, 0xFFDCDDEB, 0xFFEADDDC};
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors));
        float dp = getResources().getDisplayMetrics().density;
        page.setPadding((int) (24 * dp), (int) (56 * dp), 0, 0);
        page.removeAllViews();
        for (int old : host.getAppWidgetIds()) host.deleteAppWidgetId(old);
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        for (String line : intent.getStringArrayExtra("widgets")) {
            String[] part = line.split(" ");
            ComponentName name = new ComponentName("com.goreecloud.gallery", "com.goreecloud.gallery." + part[0]);
            int w = Integer.parseInt(part[1]), h = Integer.parseInt(part[2]);
            int id = host.allocateAppWidgetId();
            Bundle size = new Bundle();
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w);
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h);
            if (!manager.bindAppWidgetIdIfAllowed(id, name, size)) { say("The test phone does not allow widgets"); return; }
            AppWidgetHostView view = host.createView(getApplicationContext(), id, manager.getAppWidgetInfo(id));
            view.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams((int) (w * dp), (int) (h * dp));
            place.bottomMargin = (int) (20 * dp);
            page.addView(view, place);
            if (android.os.Build.VERSION.SDK_INT >= 31) view.updateAppWidgetSize(new Bundle(), List.of(new SizeF(w, h)));
            else view.updateAppWidgetSize(null, w, h, w, h);
            if (intent.getBooleanExtra("ask", false)) waiting = id;
        }
        say("Ready");
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        say(result == RESULT_OK ? "Added" : "Not added");
    }

    private void say(String words) {
        TextView text = new TextView(this);
        text.setText(words); text.setTextColor(0xFF808080); text.setGravity(Gravity.START);
        page.addView(text, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
