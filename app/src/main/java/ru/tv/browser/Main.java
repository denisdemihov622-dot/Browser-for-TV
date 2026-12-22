package ru.tv.browser;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class Main extends Activity {
    private FrameLayout root;
    private WebView web;
    private View full, cursor;
    private WebChromeClient.CustomViewCallback fullDone;
    private SharedPreferences prefs;
    private float x = 300, y = 200;
    private boolean longBack, onHome;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hide = () -> cursor.setVisibility(View.INVISIBLE);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("tv", MODE_PRIVATE);
        root = new FrameLayout(this);
        web = new WebView(this);
        root.addView(web);

        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cursor = new View(this) {
            @Override protected void onDraw(Canvas c) {
                paint.setColor(0xE6A8C7FA);
                c.drawCircle(x, y, 14, paint);
                paint.setColor(Color.BLACK);
                c.drawCircle(x, y, 4, paint);
            }
        };
        root.addView(cursor);
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);
        s.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36");

        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String scheme = String.valueOf(u.getScheme());
                if (scheme.equals("app")) {
                    if (onHome) command(u);
                    return true;
                }
                if (scheme.startsWith("http")) { onHome = false; return false; }
                return true;
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                if (url.startsWith("http")) onHome = url.startsWith("https://home.invalid");
            }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                recreate();
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            // Всплывающие окна блокируются; обычные ссылки открываются здесь же
            @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, Message msg) {
                WebView.HitTestResult h = v.getHitTestResult();
                if (gesture && h.getType() == WebView.HitTestResult.SRC_ANCHOR_TYPE && h.getExtra() != null)
                    v.loadUrl(h.getExtra());
                return false;
            }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) {
                full = v;
                fullDone = cb;
                root.addView(v, 1);
            }
            @Override public void onHideCustomView() { exitFull(); }
        });
        home();
    }

    private void exitFull() {
        if (full == null) return;
        root.removeView(full);
        full = null;
        fullDone.onCustomViewHidden();
    }

    private void home() {
        onHome = true;
        StringBuilder h = new StringBuilder("<meta charset=utf-8><style>body{background:#111418;color:#e2e2e9;font:28px sans-serif;margin:8%}"
            + "a{display:inline-block;background:#1d2633;color:#a8c7fa;border-radius:28px;padding:24px 36px;margin:8px;text-decoration:none}"
            + ".x{padding:24px;color:#8e9099}p{color:#8e9099;font-size:20px}</style><h2>ТВ Браузер</h2><a href='app://menu'>Поиск или адрес</a><br><br>");
        String[] rows = prefs.getString("fav", "").split("\n");
        for (int i = 0; i < rows.length; i++) {
            String[] p = rows[i].split("\t", 2);
            if (p.length < 2) continue;
            h.append("<a href=\"").append(TextUtils.htmlEncode(p[0])).append("\">").append(TextUtils.htmlEncode(p[1]))
             .append("</a><a class=x href='app://del/").append(i).append("'>✕</a><br>");
        }
        h.append("<p>Удерживайте «Назад» (или кнопку «Меню»), чтобы открыть меню</p>");
        web.loadDataWithBaseURL("https://home.invalid/", h.toString(), "text/html", "utf-8", "https://home.invalid/");
    }

    private void command(Uri u) {
        if ("menu".equals(u.getHost())) { menu(); return; }
        String[] rows = prefs.getString("fav", "").split("\n");
        int n = Integer.parseInt(u.getLastPathSegment());
        StringBuilder keep = new StringBuilder();
        for (int i = 0; i < rows.length; i++)
            if (i != n && !rows[i].isEmpty()) keep.append(rows[i]).append('\n');
        prefs.edit().putString("fav", keep.toString()).apply();
        home();
    }

    private void menu() {
        EditText in = new EditText(this);
        in.setSingleLine();
        in.setHint("Адрес или запрос");
        AlertDialog d = new AlertDialog.Builder(this).setView(in)
            .setPositiveButton("Открыть", (a, b) -> open(in.getText().toString()))
            .setNeutralButton("В избранное", (a, b) -> save())
            .setNegativeButton("Домой", (a, b) -> { exitFull(); home(); })
            .create();
        in.setOnEditorActionListener((v, id, e) -> { d.dismiss(); open(in.getText().toString()); return true; });
        d.show();
    }

    private void open(String text) {
        String t = text.trim();
        if (t.isEmpty()) return;
        exitFull();
        onHome = false;
        if (t.startsWith("http")) web.loadUrl(t);
        else if (t.contains(".") && !t.contains(" ")) web.loadUrl("https://" + t);
        else web.loadUrl("https://duckduckgo.com/?q=" + Uri.encode(t));
    }

    private void save() {
        String url = web.getUrl();
        if (onHome || url == null || !url.startsWith("http")) return;
        String title = String.valueOf(web.getTitle()).replaceAll("[\t\n]", " ");
        prefs.edit().putString("fav", prefs.getString("fav", "") + url + "\t" + title + "\n").apply();
        Toast.makeText(this, "Добавлено в избранное", Toast.LENGTH_SHORT).show();
    }

    private void showCursor() {
        cursor.setVisibility(View.VISIBLE);
        cursor.invalidate();
        handler.removeCallbacks(hide);
        handler.postDelayed(hide, 4000);
    }

    private void click() {
        View target = full != null ? full : web;
        long now = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent e = MotionEvent.obtain(now, action == MotionEvent.ACTION_UP ? now + 60 : now, action, x, y, 0);
            e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            target.dispatchTouchEvent(e);
            e.recycle();
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        float step = Math.min(18 + e.getRepeatCount() * 4, 70);
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) x = Math.max(0, x - step);
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) x = Math.min(root.getWidth() - 1, x + step);
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) { if (y - step < 0 && full == null) web.scrollBy(0, -120); y = Math.max(0, y - step); }
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) { if (y + step >= root.getHeight() && full == null) web.scrollBy(0, 120); y = Math.min(root.getHeight() - 1, y + step); }
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (down && e.getRepeatCount() == 0) click();
                break;
            case KeyEvent.KEYCODE_MENU:
                if (down && e.getRepeatCount() == 0) menu();
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (down) {
                    if (e.getRepeatCount() == 0) longBack = false;
                    else if (!longBack) { longBack = true; menu(); }
                } else if (!longBack && !e.isCanceled()) {
                    if (full != null) exitFull();
                    else if (web.canGoBack()) web.goBack();
                    else if (!onHome) home();
                    else finish();
                }
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
        showCursor();
        return true;
    }

    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
}
