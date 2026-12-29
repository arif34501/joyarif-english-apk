package com.ariful.joyarif_english;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.intent.Intents.intending;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasAction;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.SystemClock;
import android.view.MotionEvent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.intent.Intents;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** write() and verify() run in separate processes (see scripts/test.sh). */
@RunWith(AndroidJUnit4.class)
public class AppTest {
    private final Instrumentation ins = InstrumentationRegistry.getInstrumentation();
    private ActivityScenario<MainActivity> app;

    @Before
    public void start() {
        app = ActivityScenario.launch(MainActivity.class);
        waitFor("document.getElementById('b-quiz')!=null");
    }

    @After
    public void stop() {
        app.close();
    }

    private String js(String code) {
        AtomicReference<String> out = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        app.onActivity(a -> a.web.evaluateJavascript(code, v -> { out.set(v); done.countDown(); }));
        try {
            assertTrue("JS timeout: " + code, done.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
        return out.get();
    }

    private void waitFor(String condition) {
        long end = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < end) {
            if ("true".equals(js("!!(document.readyState==='complete'&&(" + condition + "))"))) return;
            SystemClock.sleep(200);
        }
        throw new AssertionError("Timed out: " + condition + " at " + js("location.href"));
    }

    /** A real finger tap (the file picker only opens after a real user touch). */
    private void tap(String selector) {
        String el = "document.querySelector(\"" + selector + "\")";
        waitFor(el + "!=null&&" + el + ".getBoundingClientRect().height>0");
        js(el + ".scrollIntoView({block:'center'})");
        SystemClock.sleep(600);
        String[] p = js("(function(){var r=" + el + ".getBoundingClientRect();return [r.left+r.width/2,"
                + "r.top+r.height/2,innerWidth]})()").replaceAll("[\\[\\]]", "").split(",");
        float[] xy = new float[2];
        app.onActivity(a -> {
            int[] at = new int[2];
            a.web.getLocationOnScreen(at);
            float scale = a.web.getWidth() / Float.parseFloat(p[2]);
            xy[0] = at[0] + Float.parseFloat(p[0]) * scale;
            xy[1] = at[1] + Float.parseFloat(p[1]) * scale;
        });
        long t = SystemClock.uptimeMillis();
        ins.sendPointerSync(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, xy[0], xy[1], 0));
        ins.sendPointerSync(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, xy[0], xy[1], 0));
        SystemClock.sleep(500);
    }

    private void shot(String name) throws Exception {
        SystemClock.sleep(1000);
        Bitmap b = ins.getUiAutomation().takeScreenshot();
        File dir = new File(ins.getTargetContext().getExternalFilesDir(null), "shots");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private int answers() {
        return Integer.parseInt(js("JSON.parse(localStorage.getItem('jq-history-v1')||'{\"log\":[]}').log.length"));
    }

    @Test
    public void write() throws Exception {
        assertEquals("\"শব্দ ভান্ডার|JoyAriF-এর বাক্যজগৎ\"",
                js("Array.from(document.querySelectorAll('a')).map(a=>a.textContent).join('|')"));
        waitFor("Array.from(document.fonts).some(f=>f.family.indexOf('Noto')>=0&&f.status==='loaded')");
        shot("1-home");

        tap("#b-quiz");
        waitFor("document.querySelectorAll('.card').length===3");
        shot("2-shobdo-vandar");
        js("localStorage.clear()");
        tap("a[href='quiz-1-my-quiz.html']");
        tap("#mq-start");
        tap("#mq-options .mq-option");
        shot("3-quiz");
        assertEquals(1, answers());
        js("history.back()");
        waitFor("document.querySelectorAll('.card').length===3");
        js("history.back()");
        waitFor("document.getElementById('b-bakko')!=null");

        tap("#b-bakko");
        waitFor("document.querySelector('.row button:last-child')!=null");
        tap(".row button:last-child");
        assertEquals("\"1\"", js("localStorage.getItem('bakko-0')"));
        shot("4-bakko");
        SystemClock.sleep(6000); // let WebView write storage to disk before the process ends
    }

    @Test
    public void verify() throws Exception {
        // Data written by the previous process is still there.
        assertEquals("\"1\"", js("localStorage.getItem('bakko-0')"));
        assertEquals(1, answers());

        File dir = ins.getTargetContext().getExternalCacheDir();
        File file = new File(dir, "download.json");
        tap("#b-quiz");
        tap("#s-open");
        Intents.init();
        try {
            intending(hasAction(Intent.ACTION_CREATE_DOCUMENT)).respondWith(new Instrumentation.ActivityResult(
                    Activity.RESULT_OK, new Intent().setData(Uri.fromFile(file))));
            tap("#s-down");
            long end = SystemClock.uptimeMillis() + 10000;
            while (file.length() == 0 && SystemClock.uptimeMillis() < end) SystemClock.sleep(200);
            JSONObject data = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            assertEquals("JoyAriF", data.getString("app"));
            assertEquals(1, data.getJSONObject("history").getJSONArray("log").length());
            shot("5-download");

            js("localStorage.clear()");
            assertEquals(0, answers());
            intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(new Instrumentation.ActivityResult(
                    Activity.RESULT_OK, new Intent().setData(Uri.fromFile(file))));
            tap("#s-up");
            SystemClock.sleep(1500);
            shot("6-upload-confirm");
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click()); // confirm
            SystemClock.sleep(1000);
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click()); // done alert
            assertEquals(1, answers());
        } finally {
            Intents.release();
        }
    }
}
