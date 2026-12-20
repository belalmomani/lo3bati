package com.star4droid.star2d.ui;

// Added for Lo3bati: "simple mode" - a kid-friendly layer drawn on top of the existing editor (EditorShell).
// The full editor stays built underneath (hidden), so nothing was removed. "Pro mode" shows it again.

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.HashMap;
import android.widget.TextView;

import com.star4droid.star2d.evo.R;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.star4droid.star2d.Views.ProjectsHomeView;
import com.star4droid.star2d.remote.CardOps;
import com.star4droid.star2d.ui.panels.ElementsPanel;

final class SimpleMode {
    /** Shown in the top bar so a screenshot tells which build is really running. */
    static final String BUILD_TAG = "نسخة 33";
    private static final String FILE = "lo3bati_ui";
    private static final String KEY = "simple_mode";

    static boolean enabled(Context c) {
        return prefs(c).getBoolean(KEY, true);
    }

    static void set(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY, on).apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Small chip shown in pro mode to go back to the simple mode. */
    static TextView proChip(Context c, Runnable onClick) {
        TextView t = Ui.text(c, "الوضع البسيط", 13, 0xFFFFFFFF);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 14), Ui.dp(c, 8));
        t.setBackground(Ui.rounded(0xE643A047, Ui.dp(c, 16)));
        t.setOnClickListener(v -> onClick.run());
        return t;
    }

    // {name, icon type, index, isLight}
    private static final Object[][] THINGS = {
            {"مربع", "Box", 0, false},
            {"كرة", "Circle", 1, false},
    };
    private static final Object[][] WORDS = {
            {"كلمات", "Text", 2, false},
            {"شريط الطاقة", "Progress", 4, false},
            {"عصا التحكم", "Joystick", 3, false},
            {"صندوق يجمع أشياء", "Group", 9, false},
            {"نار ودخان", "Particle", 6, false},
    };
    private static final Object[][] EFFECTS = {
            {"ضوء نقطي", "Light", 0, true},
            {"ضوء الشمس", "Light", 1, true},
            {"كشاف", "Light", 2, true},
    };
    private static final Object[][] MORE = {
            {"عين اللعبة", "Camera", 7, false},
            {"شكل مخصص", "Custom", 5, false},
            {"مرحلة جاهزة", "Map", 8, false},
            {"واجهة جاهزة", "UIHolder", 10, false},
    };

    private final EditorShell shell;
    private final Activity a;
    private LinearLayout toolsBar;
    private TextView contextLabel;
    private LinearLayout hintBox;
    private TextView hint;
    private LinearLayout sheet;
    private LinearLayout stepsSheet;
    private int pictureCount = 0;
    // first-run lesson
    private int tour = 0; // 0 = off, 1..8 = current step
    private boolean tourAsked = false;
    private boolean wiring = false;
    private TextView nextBtn;
    private View addBtn, makeBtn, playBtn, moveBtn;
    private final HashMap<String, View> cardViews = new HashMap<>();
    private android.animation.ValueAnimator pulseAnim;
    private View pulsing;
    private final boolean[] done = new boolean[8];
    private boolean added = false;
    private boolean hintHidden = false;
    private boolean selected = false;

    SimpleMode(EditorShell shell) {
        this.shell = shell;
        this.a = shell.activity();
    }

    private int dp(float v) {
        return Ui.dp(a, v);
    }

    private boolean built = false;
    private LinearLayout topPart;
    private LinearLayout bottomPart;
    private FrameLayout sheetsLayer;

    /** Top bar + guide message. Added by EditorShell as the first row of the editor column (same mechanism the pro bars use). */
    View topView() {
        buildAll();
        return topPart;
    }

    /** Context tools + main buttons. Added by EditorShell under the canvas area. */
    View bottomView() {
        buildAll();
        return bottomPart;
    }

    /** The two pop-up sheets (add something / steps), drawn over everything. */
    View sheetsView() {
        buildAll();
        return sheetsLayer;
    }

    private void buildAll() {
        if (built) return;
        built = true;
        FrameLayout overlay = new FrameLayout(a);

        // ---- top: bar + guide
        LinearLayout topCol = Ui.column(a);
        topCol.addView(topBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        hintBox = Ui.row(a);
        hintBox.setGravity(Gravity.CENTER_VERTICAL);
        hintBox.setBackground(Ui.rounded(0xE6FFF3C4, dp(14)));
        hintBox.setPadding(dp(12), dp(8), dp(12), dp(8));
        hintBox.setClickable(true);
        hint = Ui.text(a, "", 15, 0xFF3E2F00);
        hint.setTypeface(Typeface.DEFAULT_BOLD);
        hintBox.addView(hint, Ui.weight(1));
        TextView skip = Ui.text(a, "تخطَّ", 13, 0xFF7A5C00);
        skip.setPadding(dp(10), dp(4), dp(4), dp(4));
        skip.setOnClickListener(v -> {
            if (tour != 0) {
                endTour();
                return;
            }
            hintHidden = true;
            hintBox.setVisibility(View.GONE);
        });
        nextBtn = smallButton("التالي", v -> tourNext());
        nextBtn.setBackground(Ui.rounded(0xFF43A047, dp(12)));
        nextBtn.setVisibility(View.GONE);
        hintBox.addView(nextBtn, Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 6, 0, 0, 0));
        hintBox.addView(skip);
        topCol.addView(hintBox, Ui.margins(Ui.matchWrap(), a, 10, 8, 10, 0));

        // ---- bottom: object tools (when something is selected) + main buttons
        LinearLayout bottom = Ui.column(a);
        contextLabel = Ui.text(a, "", 12.5f, Ui.TEXT_3);
        contextLabel.setBackgroundColor(0xF0181A1E);
        contextLabel.setPadding(dp(14), dp(6), dp(14), 0);
        contextLabel.setClickable(true);
        bottom.addView(contextLabel, Ui.matchWrap());
        toolsBar = Ui.row(a);
        toolsBar.setBackgroundColor(0xF0181A1E);
        toolsBar.setPadding(dp(6), dp(6), dp(6), dp(6));
        toolsBar.setClickable(true);
        bottom.addView(toolsBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(82)));
        updateContext();

        LinearLayout main = Ui.row(a);
        main.setBackgroundColor(0xF0181A1E);
        main.setPadding(dp(8), dp(8), dp(8), dp(10));
        main.setGravity(Gravity.CENTER_VERTICAL);
        main.setClickable(true);
        // Only three big numbered steps: 1 add, 2 make it work, 3 play.
        addBtn = stepButton("١", "أضف", 0xFFFF9800, v -> showSheet());
        main.addView(addBtn, Ui.margins(Ui.weight(1), a, 4, 0, 4, 0));
        makeBtn = stepButton("٢", "اجعله يعمل", 0xFF1E88E5, v -> withSelected(n -> showBehavior()));
        main.addView(makeBtn, Ui.margins(Ui.weight(1), a, 4, 0, 4, 0));
        playBtn = stepButton("٣", "العب", 0xFF43A047, v -> {
            tourEvent("play");
            shell.play();
        });
        main.addView(playBtn, Ui.margins(Ui.weight(1), a, 4, 0, 4, 0));
        makeBtn.setAlpha(0.55f); // step 2 lights up once something is selected

        bottom.addView(main, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(86)));

        // ---- numbered steps popup (optional)
        stepsSheet = Ui.column(a);
        stepsSheet.setBackground(Ui.rounded(0xFA1C1F24, dp(20), Ui.BORDER, 1));
        stepsSheet.setClickable(true);
        stepsSheet.setVisibility(View.GONE);
        overlay.addView(stepsSheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        // ---- "add something" sheet
        sheet = buildSheet();
        sheet.setVisibility(View.GONE);
        int h = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.6f);
        overlay.addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h, Gravity.BOTTOM));

        setHint("اضغط «١ أضف» لتضيف أول شيء إلى لعبتك.");
        topPart = topCol;
        bottomPart = bottom;
        sheetsLayer = overlay;
        // Arabic: the simple mode reads from right to left (first button on the right).
        topPart.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bottomPart.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sheetsLayer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }

    private View topBar() {
        LinearLayout top = Ui.row(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(8), dp(6), dp(8), dp(6));
        TextView tag = Ui.text(a, BUILD_TAG, 10.5f, Ui.TEXT_3);
        top.addView(tag, Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 0, 0, 6, 0));
        top.addView(smallButton("رجوع", v -> shell.exitProject()), new LinearLayout.LayoutParams(-2, -2));
        top.addView(smallButton("تراجع", v -> Bridge.gl(() -> Bridge.controls().actionUndo())), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 4, 0, 0, 0));
        // A plain View with wrap_content height takes ALL the height it is offered (View.getDefaultSize), which made this
        // bar as tall as the screen. Give the spacer a fixed 1px height.
        top.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(smallButton("المزيد", v -> showMore()), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 4, 0, 0, 0));
        TextView steps = smallButton("الخطوات", v -> showSteps());
        steps.setBackground(Ui.rounded(0xFF1E88E5, dp(12)));
        top.addView(steps, Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 4, 0, 0, 0));
        // Save, redo and the professional mode moved into "المزيد" to keep this bar nearly empty.
        // Scrollable so nothing is ever cut off on narrow screens
        HorizontalScrollView sc = new HorizontalScrollView(a);
        sc.setFillViewport(true);
        sc.setHorizontalScrollBarEnabled(false);
        sc.setBackgroundColor(0xF0181A1E);
        sc.setClickable(true);
        sc.addView(top, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return sc;
    }

    private TextView smallButton(String label, View.OnClickListener l) {
        TextView t = Ui.text(a, label, 12.5f, Ui.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(9), dp(7), dp(9), dp(7));
        t.setBackground(Ui.ripple(Ui.SURFACE_2, dp(12)));
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout stepButton(String number, String label, int color, View.OnClickListener l) {
        LinearLayout b = Ui.column(a);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(6), dp(8), dp(6), dp(8));
        b.setBackground(Ui.rounded(color, dp(18)));
        TextView n = Ui.text(a, number, 22, 0xFFFFFFFF);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        n.setGravity(Gravity.CENTER);
        b.addView(n);
        TextView t = Ui.text(a, label, 14, 0xFFFFFFFF);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        b.addView(t);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout bigButton(int icon, String label, int color, View.OnClickListener l) {
        LinearLayout b = Ui.row(a);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10), dp(14), dp(10), dp(14));
        b.setBackground(Ui.rounded(color, dp(18)));
        b.addView(Ui.smallIcon(a, icon, 0xFFFFFFFF, 26));
        TextView t = Ui.text(a, label, 17, 0xFFFFFFFF);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(8), 0, dp(4), 0);
        b.addView(t);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout toolButton(int icon, String label, View.OnClickListener l) {
        LinearLayout b = Ui.column(a);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(4), dp(8), dp(4), dp(8));
        b.setBackground(Ui.ripple(Ui.SURFACE_2, dp(12)));
        b.addView(Ui.smallIcon(a, icon, Ui.TEXT, 24));
        TextView t = Ui.text(a, label, 11.5f, Ui.TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(4), 0, 0);
        b.addView(t);
        b.setOnClickListener(l);
        return b;
    }

    private void setHint(String s) {
        if (tour != 0) return; // the lesson owns the guide bar while it runs
        if (hint != null) hint.setText(s);
        if (hintBox != null && !hintHidden) hintBox.setVisibility(View.VISIBLE);
    }

    // =============================================================== add sheet

    private LinearLayout buildSheet() {
        LinearLayout s = Ui.column(a);
        s.setBackground(Ui.rounded(0xFA1C1F24, dp(20), Ui.BORDER, 1));
        s.setClickable(true);
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(12), dp(12), dp(8));
        TextView title = Ui.text(a, "أضف شيئاً", 20, Ui.TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, Ui.weight(1));
        TextView close = smallButton("إغلاق", v -> hideSheet());
        head.addView(close);
        s.addView(head, Ui.matchWrap());

        LinearLayout col = Ui.column(a);
        col.setPadding(dp(10), 0, dp(10), dp(14));
        LinearLayout pics = Ui.row(a);
        pics.setGravity(Gravity.CENTER_VERTICAL);
        pics.setPadding(dp(14), dp(12), dp(14), dp(12));
        pics.setBackground(Ui.rounded(0xFF22402A, dp(14)));
        pics.addView(Ui.smallIcon(a, R.drawable.ic_s2_collections, 0xFF66BB6A, 30));
        TextView picsText = Ui.text(a, "كل الصور الجاهزة (حزم كاملة)", 15, Ui.TEXT);
        picsText.setTypeface(Typeface.DEFAULT_BOLD);
        picsText.setPadding(dp(10), 0, 0, 0);
        pics.addView(picsText);
        pics.setOnClickListener(v -> {
            hideSheet();
            showCollections();
        });
        col.addView(pics, Ui.margins(Ui.matchWrap(), a, 4, 4, 4, 10));
        picturesSection(col);
        section(col, "شخصية أو عدو", THINGS);
        TextView shapeNote = Ui.text(a, "اختر شكلاً، ثم ألبسه صورة شخصية أو عدو من زر «المظهر».", 12.5f, Ui.TEXT_3);
        shapeNote.setPadding(dp(6), 0, dp(6), dp(8));
        col.addView(shapeNote, Ui.matchWrap());
        section(col, "عناصر اللعبة", WORDS);
        section(col, "إضاءة", EFFECTS);
        section(col, "المزيد", MORE);
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        s.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return s;
    }

    private void section(LinearLayout col, String title, Object[][] items) {
        col.addView(Ui.sectionLabel(a, title));
        GridLayout g = new GridLayout(a);
        g.setColumnCount(3);
        for (Object[] it : items) {
            final String name = (String) it[0];
            final String type = (String) it[1];
            final int pos = (Integer) it[2];
            final boolean light = (Boolean) it[3];
            LinearLayout card = Ui.column(a);
            card.setGravity(Gravity.CENTER);
            card.setPadding(dp(6), dp(12), dp(6), dp(10));
            card.setBackground(Ui.ripple(Ui.SURFACE_2, dp(14)));
            card.addView(Ui.smallIcon(a, ElementsPanel.typeIcon(type), ElementsPanel.typeColor(type), 34));
            TextView t = Ui.text(a, name, 13.5f, Ui.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(6), 0, 0);
            card.addView(t);
            cardViews.put(name, card);
            card.setOnClickListener(v -> {
                hideSheet();
                Bridge.gl(() -> {
                    if (light) Bridge.controls().actionAddLight(pos);
                    else Bridge.controls().actionAddBody(pos);
                });
                added = true;
                done[2] = true;
                setHint("ممتاز! أضفتَ «" + name + "» إلى لعبتك. اضغط «صورة» لتلبسه صورة، أو أضف شيئاً آخر.");
                tourEvent("added:" + name);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            g.addView(card, lp);
        }
        col.addView(g, Ui.matchWrap());
    }

    /** Free picture packs shipped with the app (copied into the project's images folder). */
    private void showCollections() {
        Bridge.query(() -> Bridge.editor().getProject().getPath(),
                p -> CollectionsDialog.show(a, new java.io.File(p), () -> { }));
    }

    private void showSheet() {
        shell.panels.hide();
        hideSteps();
        sheet.setVisibility(View.VISIBLE);
        tourEvent("sheet");
    }

    private void hideSheet() {
        sheet.setVisibility(View.GONE);
    }

    // =============================================================== numbered steps (optional popup)

    private static final String[][] STEPS = {
            {"أضف", "اختر لاعباً أو عدواً أو عملة من البطاقات"},
            {"اجعله يعمل", "المس شيئاً ثم اختر: لاعب، عدو، أو شيء يُجمع"},
            {"العب", "جرّب لعبتك الآن"},
    };

    private void showSteps() {
        shell.panels.hide();
        hideSheet();
        stepsSheet.removeAllViews();
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(12), dp(12), dp(6));
        TextView title = Ui.text(a, "خطوات صناعة لعبتك", 19, Ui.TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, Ui.weight(1));
        head.addView(smallButton("إغلاق", v -> hideSteps()));
        stepsSheet.addView(head, Ui.matchWrap());
        TextView note = Ui.text(a, "ثلاث خطوات فقط. اضغط أي خطوة لتبدأها.", 13, Ui.TEXT_3);
        note.setPadding(dp(16), 0, dp(16), dp(6));
        stepsSheet.addView(note, Ui.matchWrap());
        TextView lesson = Ui.text(a, "ابدأ الدرس الأول: لعبتك الأولى خطوة بخطوة", 15, 0xFFFFFFFF);
        lesson.setTypeface(Typeface.DEFAULT_BOLD);
        lesson.setGravity(Gravity.CENTER);
        lesson.setPadding(dp(10), dp(12), dp(10), dp(12));
        lesson.setBackground(Ui.rounded(0xFF43A047, dp(14)));
        lesson.setOnClickListener(v -> {
            hideSteps();
            startTour();
        });
        stepsSheet.addView(lesson, Ui.margins(Ui.matchWrap(), a, 10, 4, 10, 6));
        TextView fresh = Ui.text(a, "لعبة جديدة (فارغة أو جاهزة)", 14, Ui.TEXT);
        fresh.setGravity(Gravity.CENTER);
        fresh.setPadding(dp(10), dp(10), dp(10), dp(10));
        fresh.setBackground(Ui.ripple(Ui.SURFACE_2, dp(14)));
        fresh.setOnClickListener(v -> {
            hideSteps();
            newGameDialog();
        });
        stepsSheet.addView(fresh, Ui.margins(Ui.matchWrap(), a, 10, 0, 10, 6));
        for (int i = 0; i < STEPS.length; i++) {
            final int n = i + 1;
            LinearLayout row = Ui.row(a);
            row.setPadding(dp(14), dp(10), dp(14), dp(10));
            row.setBackground(Ui.ripple(0x00000000, dp(12)));
            TextView num = Ui.text(a, done[n] ? "✓" : String.valueOf(n), 17, 0xFFFFFFFF);
            num.setGravity(Gravity.CENTER);
            num.setTypeface(Typeface.DEFAULT_BOLD);
            num.setBackground(Ui.rounded(done[n] ? 0xFF43A047 : 0xFF1E88E5, dp(18)));
            row.addView(num, new LinearLayout.LayoutParams(dp(36), dp(36)));
            LinearLayout texts = Ui.column(a);
            texts.setPadding(dp(12), 0, dp(8), 0);
            TextView t1 = Ui.text(a, STEPS[i][0], 16, Ui.TEXT);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            texts.addView(t1);
            texts.addView(Ui.text(a, STEPS[i][1], 12.5f, Ui.TEXT_3));
            row.addView(texts, Ui.weight(1));
            row.setOnClickListener(v -> runStep(n));
            stepsSheet.addView(row, Ui.margins(Ui.matchWrap(), a, 6, 0, 6, 0));
        }
        View pad = new View(a);
        stepsSheet.addView(pad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(12)));
        stepsSheet.setVisibility(View.VISIBLE);
    }

    /** Saves and closes the open game, then the home screen shows the new-game dialog or the ready games. */
    private void startNewGame(boolean fromReady) {
        shell.save();
        shell.panels.hide();
        if (fromReady) ProjectsHomeView.openTemplatesOnShow = true;
        else ProjectsHomeView.openNewOnShow = true;
        Bridge.gl(() -> Bridge.app().closeProject());
    }

    private void hideSteps() {
        if (stepsSheet != null) stepsSheet.setVisibility(View.GONE);
    }

    private void runStep(int n) {
        hideSteps();
        done[n] = true;
        switch (n) {
            case 1:
                showSheet();
                break;
            case 2:
                withSelected(name -> showBehavior());
                break;
            default:
                tourEvent("play");
                shell.play();
                break;
        }
    }

    private void newGameDialog() {
        new AlertDialog.Builder(a)
                .setTitle("لعبة جديدة")
                .setMessage("سنحفظ لعبتك الحالية ونغلقها. كيف تريد أن تبدأ؟")
                .setPositiveButton("لعبة فارغة", (d, w) -> startNewGame(false))
                .setNeutralButton("من لعبة جاهزة", (d, w) -> startNewGame(true))
                .setNegativeButton("إلغاء", null)
                .show();
    }

    // =============================================================== more (technical panels, still reachable)

    private void showMore() {
        hideSheet();
        final ArrayList<String> names = new ArrayList<>();
        final ArrayList<Runnable> acts = new ArrayList<>();
        names.add("حفظ لعبتك");
        acts.add(() -> {
            shell.save();
            setHint("تم حفظ لعبتك.");
        });
        names.add("إعادة (عكس التراجع)");
        acts.add(() -> Bridge.gl(() -> Bridge.controls().actionRedo()));
        if (selected) {
            names.add("انسخ هذا الشيء");
            acts.add(() -> shell.duplicateSelected());
        }
        names.add("الخلفية والبيئة");
        acts.add(this::showBackground);
        names.add("الأصوات والمؤثرات");
        acts.add(this::showSounds);
        names.add("خطوات صناعة اللعبة");
        acts.add(this::showSteps);
        names.add("إعدادات الشيء (متقدم)");
        acts.add(() -> shell.togglePanel(shell.properties));
        names.add("ماذا يحدث عندما...؟ (متقدم)");
        acts.add(() -> shell.togglePanel(shell.events));
        names.add("كل الأشياء في اللعبة (متقدم)");
        acts.add(() -> shell.togglePanel(shell.elements));
        names.add("إعدادات اللعبة (متقدم)");
        acts.add(() -> shell.togglePanel(shell.settings));
        names.add("الوضع الاحترافي (كل أدوات المحرر)");
        acts.add(() -> {
            set(a, false);
            shell.build();
        });
        menu("المزيد", names.toArray(new String[0]), acts.toArray(new Runnable[0]));
    }

    // =============================================================== selection feedback

    void onSelectionChanged() {
        Bridge.query(() -> Bridge.editor().getSelectedActor() != null, has -> {
            selected = Boolean.TRUE.equals(has);
            updateContext();
            if (selected) tourEvent("selected");
            if (selected) setHint("هذه أدوات الشيء المحدد فقط: حرّك، المظهر، السلوك، انسخ أو احذف.");
            else if (added) setHint("المس أي شيء لتغيّره، أو المس الخلفية لتغيّر اللعبة نفسها.");
        });
    }

    // =============================================================== context tools

    /** Shows only the tools that belong to what the user is touching: the selected thing, or the game background. */
    private void updateContext() {
        if (toolsBar == null) return;
        toolsBar.removeAllViews();
        if (selected) {
            contextLabel.setVisibility(View.VISIBLE);
            toolsBar.setVisibility(View.VISIBLE);
            contextLabel.setText("أدوات الشيء المحدد");
            if (makeBtn != null) makeBtn.setAlpha(1f);
            moveBtn = addCtx(R.drawable.ic_s2_move, "حرّك", v -> {
                shell.setTool("move");
                tourEvent("move");
                setHint("اسحب الشيء بإصبعك إلى المكان الذي تريده.");
            });
            addCtx(R.drawable.ic_s2_palette, "المظهر", v -> showAppearance());
            addCtx(R.drawable.ic_s2_wand, "السلوك", v -> showBehavior());
            addCtx(R.drawable.ic_s2_delete, "احذف", v -> shell.deleteSelected());
        } else {
            // Nothing selected: only the two big buttons remain on screen.
            moveBtn = null;
            if (makeBtn != null) makeBtn.setAlpha(0.55f);
            contextLabel.setVisibility(View.GONE);
            toolsBar.setVisibility(View.GONE);
        }
    }

    private View addCtx(int icon, String label, View.OnClickListener l) {
        View b = toolButton(icon, label, l);
        toolsBar.addView(b, Ui.margins(Ui.weight(1), a, 2, 0, 2, 0));
        return b;
    }

    private void menu(String title, String[] names, Runnable[] actions) {
        new AlertDialog.Builder(a).setTitle(title)
                .setItems(names, (d, which) -> actions[which].run())
                .show();
    }

    /** Gives the name of the selected thing to {@code then}, or tells the user to touch something first. */
    private void withSelected(final java.util.function.Consumer<String> then) {
        Bridge.query(() -> {
            com.badlogic.gdx.scenes.scene2d.Actor s = Bridge.editor().getSelectedActor();
            return s == null ? "" : s.getName();
        }, name -> {
            if (name == null || name.isEmpty()) {
                setHint("المس الشيء أولاً.");
                return;
            }
            then.accept(name);
        });
    }

    private void setLook(final String name, final String propsJson) {
        new Thread(() -> {
            try {
                CardOps.setProps(name, propsJson);
            } catch (Throwable t) {
                a.runOnUiThread(() -> error(t));
            }
        }).start();
    }

    /** Appearance in four plain choices: picture, color, size, turn. (The full property list stays under "متقدم".) */
    private void showAppearance() {
        menu("مظهر الشيء", new String[]{"غيّر الصورة", "غيّر اللون", "كبّر أو صغّر", "دوّر", "صور شخصيات جاهزة", "كل إعدادات الشيء (متقدم)"}, new Runnable[]{
                () -> withSelected(name -> listProjectFiles("images", files -> {
                    ArrayList<String> imgs = new ArrayList<>();
                    for (String f : files) {
                        String l = f.toLowerCase();
                        if (l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".webp")) imgs.add(f);
                    }
                    if (imgs.isEmpty()) {
                        setHint("لا توجد صور في لعبتك. أضف صوراً جاهزة أولاً.");
                        showCollections();
                        return;
                    }
                    final String[] arr = imgs.toArray(new String[0]);
                    new AlertDialog.Builder(a).setTitle("اختر الصورة").setItems(arr,
                            (d, w) -> setLook(name, "{\"image\":\"/" + arr[w] + "\"}")).show();
                })),
                () -> withSelected(name -> {
                    final String[] colorNames = {"أحمر", "أزرق", "أخضر", "أصفر", "برتقالي", "أسود", "اللون الأصلي"};
                    final String[] hex = {"#FF3B30", "#1E88E5", "#43A047", "#FDD835", "#FB8C00", "#222222", "#FFFFFF"};
                    new AlertDialog.Builder(a).setTitle("اختر اللون").setItems(colorNames,
                            (d, w) -> setLook(name, "{\"Tint\":\"" + hex[w] + "\"}")).show();
                }),
                () -> {
                    shell.setTool("scale");
                    setHint("اسحب لتكبّر الشيء أو تصغّره.");
                },
                () -> {
                    shell.setTool("rotate");
                    setHint("اسحب لتدوير الشيء.");
                },
                this::showCollections,
                () -> {
                    shell.togglePanel(shell.properties);
                    setHint("هذه كل إعدادات الشيء للمتقدمين.");
                }
        });
    }

    /** Behavior in plain roles: player, enemy, collectible, walk animation. (Advanced panels stay under "متقدم".) */
    private void showBehavior() {
        menu("سلوك الشيء", new String[]{"اجعله لاعباً (أتحكم به)", "اجعله عدواً", "اجعله شيئاً يُجمع", "شغّل حركة المشي",
                "بطاقات مخصصة (ترتيب وإضافة)", "قدرات جاهزة (متقدم)", "ماذا يحدث عندما...؟ (متقدم)"}, new Runnable[]{
                () -> withSelected(this::askMove),
                () -> withSelected(name -> {
                    if (!needPlayer()) askEnemy(name);
                }),
                () -> withSelected(name -> {
                    if (!needPlayer()) makeCollectible(name);
                }),
                this::openWalk,
                this::openCards,
                () -> {
                    shell.togglePanel(shell.properties);
                    setHint("انزل في الإعدادات إلى قسم السلوكيات وأضف قدرة جاهزة.");
                },
                () -> {
                    shell.togglePanel(shell.events);
                    setHint("اختر متى يحدث الفعل (عند اللمس أو الاصطدام...) ثم ما يحدث.");
                }
        });
    }

    private void makeCollectible(final String name) {
        ensureSounds(() -> {
            ArrayList<String> ids = new ArrayList<>();
            ids.add("point");
            ids.add("hide");
            ids.add("sound");
            HashMap<String, String> param = new HashMap<>();
            param.put("sound", "coin.wav");
            applyCards(name, playerName, ids, param);
        });
    }

    private void showBackground() {
        menu("الخلفية والبيئة", new String[]{"لون الخلفية", "الإضاءة", "اتجاه الشاشة (طولي أو عرضي)", "صور ورسومات جاهزة"}, new Runnable[]{
                shell::sceneColor,
                () -> LightSettings.show(a),
                () -> Dialogs.confirm(a, "اتجاه الشاشة", "ستُحفظ المشاهد وتُعاد فتحها.", null,
                        () -> Bridge.gl(() -> Bridge.controls().actionToggleOrientation())),
                this::showCollections
        });
    }

    private void showSounds() {
        menu("الأصوات والمؤثرات", new String[]{"أضف أصواتاً جاهزة (عملة، قفز، اصطدام، فوز)", "أضف صوتاً من هاتفك", "اجعل شيئاً يشغّل صوتاً"}, new Runnable[]{
                () -> ensureSounds(() -> setHint("أُضيفت 4 أصوات جاهزة: coin وjump وhit وwin. تُستعمل تلقائيًا مع العملة والعدو والقفز.")),
                () -> Bridge.query(() -> Bridge.editor().getProject().getPath(), p -> {
                    java.io.File d = new java.io.File(p, "sounds");
                    d.mkdirs();
                    shell.host().importFiles(d.getAbsolutePath(), () -> setHint("أُضيف الصوت. الآن اختر شيئاً ثم السلوك ثم «شغّل صوتاً»."));
                }),
                () -> {
                    shell.togglePanel(shell.events);
                    setHint("اختر الحدث ثم أضف الأمر «شغّل صوتاً» من القائمة.");
                }
        });
    }
    // =============================================================== action cards (ready-made, can be combined and re-ordered)
    // They write normal blocks into the scene event "onCollisionStart" (and "OnCreate"), so the pro editor and Java still see and edit them.

    private static final String[][] CARDS = {
            {"point", "أضف نقطة"},
            {"hide", "اختفِ بهذا الشيء"},
            {"sound", "شغّل صوتاً"},
            {"life", "اخسر حياة"},
            {"respawn", "أعد اللاعب إلى نقطة البداية"},
    };

    private static String cardLabel(String id) {
        for (String[] c : CARDS) if (c[0].equals(id)) return c[1];
        return id;
    }

    private static String lit(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void error(Throwable t) {
        String m = t.getMessage() == null ? String.valueOf(t) : t.getMessage();
        new AlertDialog.Builder(a).setTitle("لم يكتمل الأمر").setMessage(m).setPositiveButton("حسناً", null).show();
    }

    /** Lists the file names of a project folder (for example sounds or anims) and gives them to {@code done} on the UI thread. */
    private void listProjectFiles(String folder, java.util.function.Consumer<String[]> done) {
        Bridge.query(() -> Bridge.editor().getProject().getPath(), path -> {
            String[] names = new java.io.File(path, folder).list();
            if (names == null) names = new String[0];
            java.util.Arrays.sort(names);
            done.accept(names);
        });
    }

    private void openCards() {
        Bridge.query(() -> {
            com.badlogic.gdx.scenes.scene2d.Actor s = Bridge.editor().getSelectedActor();
            return s == null ? "" : s.getName();
        }, name -> {
            if (name == null || name.isEmpty()) {
                setHint("المس الشيء أولاً (مثل العملة أو العدو) ثم اختر البطاقات.");
                return;
            }
            shell.save();
            new Thread(() -> {
                try {
                    final ArrayList<String> names = CardOps.elementNames();
                    a.runOnUiThread(() -> showComposer(name, names));
                } catch (Throwable t) {
                    a.runOnUiThread(() -> error(t));
                }
            }).start();
        });
    }

    private void showComposer(final String target, ArrayList<String> names) {
        final ArrayList<String> players = new ArrayList<>(names);
        players.remove(target);
        final String[] player = {players.contains("player") ? "player" : (players.isEmpty() ? "" : players.get(0))};
        final ArrayList<String> ids = new ArrayList<>();
        final HashMap<String, String> param = new HashMap<>();
        final Runnable[] render = new Runnable[1];

        final LinearLayout box = Ui.column(a);
        box.setPadding(dp(14), dp(8), dp(14), dp(4));
        final TextView who = smallButton("", null);
        box.addView(who, Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 0, 0, 0, 8));
        TextView presetLabel = Ui.text(a, "ابدأ ببطاقات جاهزة:", 13, Ui.TEXT_3);
        box.addView(presetLabel);
        LinearLayout presets = Ui.row(a);
        presets.addView(smallButton("عملة", v -> {
            ids.clear();
            ids.add("point");
            ids.add("hide");
            ids.add("sound");
            render[0].run();
        }), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 0, 4, 6, 8));
        presets.addView(smallButton("عدو", v -> {
            ids.clear();
            ids.add("life");
            ids.add("respawn");
            render[0].run();
        }), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 0, 4, 6, 8));
        presets.addView(smallButton("فارغ", v -> {
            ids.clear();
            render[0].run();
        }), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 0, 4, 6, 8));
        box.addView(presets);
        final LinearLayout list = Ui.column(a);
        box.addView(list, Ui.matchWrap());
        box.addView(smallButton("+ أضف بطاقة", v -> {
            final String[] labels = new String[CARDS.length];
            for (int i = 0; i < CARDS.length; i++) labels[i] = CARDS[i][1];
            new AlertDialog.Builder(a).setTitle("اختر بطاقة").setItems(labels, (d, which) -> {
                ids.add(CARDS[which][0]);
                render[0].run();
            }).show();
        }), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 0, 8, 0, 4));

        who.setOnClickListener(v -> {
            if (players.isEmpty()) {
                setHint("لا يوجد شيء آخر في اللعبة ليكون اللاعب. أضف اللاعب أولاً.");
                return;
            }
            final String[] pn = players.toArray(new String[0]);
            new AlertDialog.Builder(a).setTitle("من هو اللاعب؟").setItems(pn, (d, which) -> {
                player[0] = pn[which];
                render[0].run();
            }).show();
        });

        render[0] = () -> {
            who.setText("اللاعب: " + (player[0].isEmpty() ? "اختر" : player[0]));
            list.removeAllViews();
            if (ids.isEmpty()) {
                list.addView(Ui.text(a, "لا توجد بطاقات بعد. اضغط «+ أضف بطاقة» أو اختر بطاقات جاهزة.", 13, Ui.TEXT_3));
            }
            for (int i = 0; i < ids.size(); i++) {
                final int idx = i;
                final String id = ids.get(i);
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(6), dp(8));
                row.setBackground(Ui.rounded(0xFF2A2E35, dp(12)));
                String label = (idx + 1) + ". " + cardLabel(id);
                if (id.equals("sound")) label += param.containsKey("sound") ? " (" + param.get("sound") + ")" : " (اضغط لاختيار الصوت)";
                TextView t = Ui.text(a, label, 14.5f, Ui.TEXT);
                t.setOnClickListener(v -> {
                    if (!id.equals("sound")) return;
                    listProjectFiles("sounds", files -> {
                        if (files.length == 0) {
                            setHint("لا توجد أصوات في لعبتك. أضف صوتاً من زر «الأصوات» أولاً.");
                            return;
                        }
                        new AlertDialog.Builder(a).setTitle("اختر الصوت").setItems(files, (d, which) -> {
                            param.put("sound", files[which]);
                            render[0].run();
                        }).show();
                    });
                });
                row.addView(t, Ui.weight(1));
                row.addView(smallButton("▲", v -> {
                    if (idx > 0) {
                        ids.add(idx - 1, ids.remove(idx));
                        render[0].run();
                    }
                }));
                row.addView(smallButton("▼", v -> {
                    if (idx < ids.size() - 1) {
                        ids.add(idx + 1, ids.remove(idx));
                        render[0].run();
                    }
                }), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 4, 0, 0, 0));
                row.addView(smallButton("✕", v -> {
                    ids.remove(idx);
                    render[0].run();
                }), Ui.margins(new LinearLayout.LayoutParams(-2, -2), a, 4, 0, 0, 0));
                list.addView(row, Ui.margins(Ui.matchWrap(), a, 0, 0, 0, 6));
            }
        };
        render[0].run();

        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        new AlertDialog.Builder(a)
                .setTitle("عندما يلمس اللاعب «" + target + "»")
                .setView(sv)
                .setPositiveButton("طبّق", (d, w) -> applyCards(target, player[0], ids, param))
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void applyCards(String target, String player, ArrayList<String> ids, HashMap<String, String> param) {
        if (player.isEmpty() || ids.isEmpty()) {
            setHint("اختر اللاعب وأضف بطاقة واحدة على الأقل.");
            return;
        }
        if (ids.contains("sound") && !param.containsKey("sound")) {
            setHint("اختر الصوت لبطاقة «شغّل صوتاً» أولاً (اضغط عليها).");
            return;
        }
        // Names like coin1, coin2 (copies of one thing) all match the same cards.
        String base = target.replaceAll("\\d+$", "");
        boolean many = !base.isEmpty() && !base.equals(target);
        String tm = many ? "startsWith(\"" + lit(base) + "\")" : "equals(\"" + lit(target) + "\")";
        String pm = "equals(\"" + lit(player) + "\")";
        String cond = "(body1.getName()." + pm + " && body2.getName()." + tm + ") || (body2.getName()." + pm + " && body1.getName()." + tm + ")";
        String P = lit(player);

        JsonArray inner = new JsonArray();
        ArrayList<String[]> vars = new ArrayList<>();
        boolean needStart = false;
        if (ids.contains("hide")) inner.add(code("PlayerItem hit = body1.getName()." + tm + " ? body1 : body2;"));
        for (String id : ids) {
            switch (id) {
                case "point":
                    inner.add(block("changeVariable", "variable", "score", "by", "1"));
                    vars.add(new String[]{"score", "int", "0"});
                    break;
                case "life":
                    inner.add(block("changeVariable", "variable", "lives", "by", "-1"));
                    vars.add(new String[]{"lives", "int", "3"});
                    break;
                case "sound":
                    inner.add(block("playSound", "Sound", param.get("sound")));
                    break;
                case "hide":
                    inner.add(block("hide", "body", "hit"));
                    inner.add(code("{ final PlayerItem __d = hit; Timer.schedule(new Timer.Task(){ public void run(){ if(__d.getActor().getStage() != null) __d.destroy(); } }, 0.05f); }"));
                    break;
                case "respawn":
                    inner.add(code("{ Timer.schedule(new Timer.Task(){ public void run(){ if(" + P + ".getBody() != null){ " + P + ".getBody().setTransform(startX, startY, " + P + ".getBody().getAngle()); " + P + ".getBody().setLinearVelocity(0f, 0f); } } }, 0.05f); }"));
                    vars.add(new String[]{"startX", "float", "0f"});
                    vars.add(new String[]{"startY", "float", "0f"});
                    needStart = true;
                    break;
                default:
                    break;
            }
        }
        JsonObject iff = new JsonObject();
        iff.addProperty("block", "ifThen");
        JsonObject f = new JsonObject();
        f.addProperty("boolean", cond);
        iff.add("fields", f);
        iff.add("do", inner);
        final JsonArray blocks = new JsonArray();
        blocks.add(iff);
        final String[][] varArr = vars.toArray(new String[0][]);
        final boolean start = needStart;
        final String startCode = "if (" + P + ".getBody() != null) { startX = " + P + ".getBodyX(); startY = " + P + ".getBodyY(); }";
        setHint("جارٍ إضافة البطاقات...");
        new Thread(() -> {
            try {
                final boolean skipped = "SKIPPED".equals(CardOps.addToSceneEvent(a, "onCollisionStart", blocks.toString(), varArr));
                if (start) {
                    JsonArray sb = new JsonArray();
                    sb.add(code(startCode));
                    CardOps.addToSceneEvent(a, "OnCreate", sb.toString(), null);
                }
                a.runOnUiThread(() -> setHint(skipped
                        ? "هذه البطاقات مضافة من قبل ولن تتكرر."
                        : "تمت إضافة البطاقات. جرّب لعبتك بزر «٣ العب»."));
            } catch (Throwable t) {
                a.runOnUiThread(() -> error(t));
            }
        }).start();
    }

    private static JsonObject block(String title, String... kv) {
        JsonObject o = new JsonObject();
        o.addProperty("block", title);
        JsonObject f = new JsonObject();
        for (int i = 0; i + 1 < kv.length; i += 2) f.addProperty(kv[i], kv[i + 1]);
        o.add("fields", f);
        return o;
    }

    private static JsonObject code(String java) {
        return block("codeLine", "code", java);
    }

    /** "Play the walking animation": starts an animation of the project (anims folder) on the selected thing when the game starts. */
    private void openWalk() {
        Bridge.query(() -> {
            com.badlogic.gdx.scenes.scene2d.Actor s = Bridge.editor().getSelectedActor();
            return s == null ? "" : s.getName();
        }, name -> {
            if (name == null || name.isEmpty()) {
                setHint("المس الشخصية أولاً ثم اختر «شغّل حركة المشي».");
                return;
            }
            listProjectFiles("anims", files -> {
                if (files.length == 0) {
                    setHint("لا توجد حركات في لعبتك. أنشئ حركة المشي أولاً (مجلد anims في الملفات) ثم ارجع.");
                    return;
                }
                new AlertDialog.Builder(a).setTitle("اختر حركة المشي").setItems(files, (d, which) -> {
                    final String anim = files[which];
                    shell.save();
                    new Thread(() -> {
                        try {
                            JsonArray b = new JsonArray();
                            b.add(block("setAnimation", "body", name, "animation", anim));
                            CardOps.addToSceneEvent(a, "OnCreate", b.toString(), null);
                            a.runOnUiThread(() -> setHint("ستبدأ حركة «" + anim + "» عند بدء اللعبة. جرّبها بزر «٣ العب»."));
                        } catch (Throwable t) {
                            a.runOnUiThread(() -> error(t));
                        }
                    }).start();
                }).show();
            });
        });
    }
    // =============================================================== first-run lesson: "your first game", step by step
    // Each step says exactly where to tap and WHY, pulses the button to tap, and moves on when the user does it.

    private static final String PREF_TOUR_DONE = "tour_done";

    private static final String PREF_LEVEL_CHOSEN = "level_chosen";

    /** Called by EditorShell every time the editor becomes visible (a project is open). */
    void onShown() {
        if (tourAsked || tour != 0) return;
        tourAsked = true;
        if (!prefs(a).getBoolean(PREF_LEVEL_CHOSEN, false)) {
            askLevel();
            return;
        }
        askTour();
    }

    /** First run: beginner = easy mode with the lesson, professional = the full editor right away. */
    private void askLevel() {
        new AlertDialog.Builder(a)
                .setTitle("مرحباً بك في لعبتي!")
                .setMessage("هل سبق أن صنعتَ ألعاباً؟")
                .setPositiveButton("لا، أنا مبتدئ", (d, w) -> {
                    prefs(a).edit().putBoolean(PREF_LEVEL_CHOSEN, true).apply();
                    askTour();
                })
                .setNegativeButton("نعم، أنا محترف", (d, w) -> {
                    prefs(a).edit().putBoolean(PREF_LEVEL_CHOSEN, true).putBoolean(PREF_TOUR_DONE, true).apply();
                    set(a, false);
                    shell.build();
                })
                .setCancelable(false)
                .show();
    }

    private void askTour() {
        if (prefs(a).getBoolean(PREF_TOUR_DONE, false)) return;
        new AlertDialog.Builder(a)
                .setTitle("لنصنع لعبتك الأولى")
                .setMessage("هل تريد أن نصنع معاً لعبتك الأولى خطوة بخطوة؟ سأريك أين تضغط ولماذا، وتستغرق دقائق قليلة.")
                .setPositiveButton("نعم، هيا", (d, w) -> startTour())
                .setNegativeButton("لاحقاً", (d, w) -> {
                    prefs(a).edit().putBoolean(PREF_TOUR_DONE, true).apply();
                    setHint("يمكنك بدء الدرس الأول في أي وقت من زر «الخطوات».");
                })
                .setCancelable(false)
                .show();
    }

    private void startTour() {
        tour = 1;
        tourShow();
    }

    private void endTour() {
        tour = 0;
        stopPulse();
        if (nextBtn != null) nextBtn.setVisibility(View.GONE);
        prefs(a).edit().putBoolean(PREF_TOUR_DONE, true).apply();
        setHint("تم إيقاف الدرس. يمكنك بدؤه من جديد من زر «الخطوات».");
    }

    private void finishTour() {
        tour = 0;
        stopPulse();
        if (nextBtn != null) nextBtn.setVisibility(View.GONE);
        prefs(a).edit().putBoolean(PREF_TOUR_DONE, true).apply();
        setHint("رائع! صنعتَ لعبتك الأولى. لتضيف عملة أو عدواً: المس الشيء ثم «السلوك». ولتغيّر الخلفية: المس مكاناً فارغاً.");
    }

    private void say(String s, String nextLabel) {
        if (hint != null) hint.setText(s);
        if (hintBox != null) hintBox.setVisibility(View.VISIBLE);
        if (nextBtn != null) {
            if (nextLabel == null) {
                nextBtn.setVisibility(View.GONE);
            } else {
                nextBtn.setText(nextLabel);
                nextBtn.setVisibility(View.VISIBLE);
            }
        }
    }

    private void tourShow() {
        stopPulse();
        switch (tour) {
            case 1:
                say("الخطوة 1 من 8: لنضف لاعبك الأول. اضغط الزر البرتقالي «١ أضف» في الأسفل ⬇", null);
                pulse(addBtn);
                break;
            case 2:
                say("الخطوة 2 من 8: اختر «مربع». سيكون هذا لاعبك، نبدأ بشكل بسيط نحرّكه. (إن أُغلقت اللوحة اضغط «١ أضف»)", null);
                pulse(cardViews.get("مربع"));
                break;
            case 3:
                if (selected) {
                    tour = 4;
                    tourShow();
                    return;
                }
                say("الخطوة 3 من 8: أحسنت! هذا لاعبك. المسه بإصبعك لتختاره، فتظهر في الأسفل أدواته الخاصة به فقط.", null);
                break;
            case 4:
                say("الخطوة 4 من 8: اضغط «حرّك» ⬇ لتنقل لاعبك إلى المكان الذي تريده.", null);
                pulse(moveBtn);
                break;
            case 5:
                say("الخطوة 5 من 8: اسحب لاعبك بإصبعك إلى أي مكان في الشاشة. وعندما تنتهي اضغط «التالي».", "التالي");
                break;
            case 6:
                say("الخطوة 6 من 8: لاعبك لا يتحرك وحده! نحتاج «عصا التحكم» لنحرّكه بإصبعنا. اضغط «١ أضف» ثم اختر «عصا التحكم».", null);
                pulse(addBtn);
                break;
            case 7:
                say("الخطوة 7 من 8: الآن نربط العصا باللاعب، فيتحرك حين تحرّك العصا. اضغط «اربط العصا باللاعب».", "اربط العصا باللاعب");
                break;
            case 8:
                say("الخطوة 8 من 8: اضغط الزر الأخضر «٣ العب» ⬇ وحرّك لاعبك بالعصا!", null);
                pulse(playBtn);
                break;
            default:
                break;
        }
    }

    private void tourNext() {
        if (tour == 5) {
            tour = 6;
            tourShow();
        } else if (tour == 7) {
            tourWire();
        }
    }

    private void tourEvent(String e) {
        if (tour == 0) return;
        switch (tour) {
            case 1:
                if (e.equals("sheet")) {
                    tour = 2;
                    tourShow();
                }
                break;
            case 2:
                if (e.equals("added:مربع") || e.equals("added:كرة")) {
                    tour = 3;
                    tourShow();
                }
                break;
            case 3:
                if (e.equals("selected")) {
                    tour = 4;
                    tourShow();
                }
                break;
            case 4:
                if (e.equals("move")) {
                    tour = 5;
                    tourShow();
                }
                break;
            case 6:
                if (e.equals("sheet")) {
                    pulse(cardViews.get("عصا التحكم"));
                } else if (e.equals("added:عصا التحكم")) {
                    tour = 7;
                    tourShow();
                }
                break;
            case 8:
                if (e.equals("play")) finishTour();
                break;
            default:
                break;
        }
    }

    private void pulse(View v) {
        stopPulse();
        if (v == null) return;
        pulsing = v;
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(1f, 1.1f);
        va.setDuration(550);
        va.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        va.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        va.addUpdateListener(x -> {
            float f = (Float) x.getAnimatedValue();
            v.setScaleX(f);
            v.setScaleY(f);
        });
        va.start();
        pulseAnim = va;
    }

    private void stopPulse() {
        if (pulseAnim != null) pulseAnim.cancel();
        if (pulsing != null) {
            pulsing.setScaleX(1f);
            pulsing.setScaleY(1f);
        }
        pulseAnim = null;
        pulsing = null;
    }

    /** Step 7: connect the joystick to the player (top-down movement: no gravity, move with the joystick). */
    private void tourWire() {
        if (wiring) return;
        wiring = true;
        nextBtn.setEnabled(false);
        shell.save();
        new Thread(() -> {
            try {
                ArrayList<String[]> kinds = CardOps.elementKinds();
                String player = null;
                String joy = null;
                for (String[] k : kinds) {
                    String t = k[1] == null ? "" : k[1].toUpperCase();
                    if (joy == null && t.contains("JOYSTICK")) joy = k[0];
                }
                for (int i = kinds.size() - 1; i >= 0; i--) {
                    String t = kinds.get(i)[1] == null ? "" : kinds.get(i)[1].toUpperCase();
                    if (t.equals("BOX") || t.equals("CIRCLE")) {
                        player = kinds.get(i)[0];
                        break;
                    }
                }
                if (player == null || joy == null) {
                    throw new Exception("لم أجد اللاعب أو العصا. تأكد أنك أضفتَ «مربع» ثم «عصا التحكم»، ثم اضغط الزر مرة أخرى.");
                }
                CardOps.setProps(joy, "{\"width\":300,\"height\":300}");
                CardOps.setProps(player, "{\"type\":\"DYNAMIC\",\"Fixed Rotation\":true}");
                JsonArray g = new JsonArray();
                g.add(block("setWorldGravity", "strength", "0"));
                CardOps.addToSceneEvent(a, "OnCreate", g.toString(), null);
                JsonArray m = new JsonArray();
                m.add(block("moveWithJoystick", "body", player, "joystick", joy, "speed", "350"));
                CardOps.addToSceneEvent(a, "OnStep", m.toString(), null);
                a.runOnUiThread(() -> {
                    wiring = false;
                    nextBtn.setEnabled(true);
                    tour = 8;
                    tourShow();
                });
            } catch (Throwable t) {
                a.runOnUiThread(() -> {
                    wiring = false;
                    nextBtn.setEnabled(true);
                    error(t);
                });
            }
        }).start();
    }
    // =============================================================== ready characters and things (with pictures)
    // One tap copies the picture into the game's images folder and adds a box that wears it.

    // {Arabic name, pack, file, base name of the element}
    private static final String[][] PICTURES = {
            {"لاعب", "platformer", "hero.png", "hero", "120"},
            {"فضائي", "kenney_alien", "alienPink_stand.png", "alien", "120"},
            {"سيارة زرقاء", "racing", "car_blue.png", "carBlue", "120"},
            {"سيارة حمراء", "racing", "car_red.png", "carRed", "120"},
            {"سيارة صفراء", "racing", "car_yellow.png", "carYellow", "120"},
            {"سفينة فضاء", "space", "ship.png", "ship", "120"},
            {"طائر", "sky_flyer", "bird.png", "bird", "120"},
            {"عملة", "platformer", "coin.png", "coin", "120"},
            {"نجمة", "starter", "star.png", "star", "120"},
            {"صخرة", "space", "rock.png", "rock", "120"},
            {"صندوق", "platformer", "crate.png", "crate", "120"},
            {"أرض عشبية", "platformer", "grass_ground.png", "ground", "400"},
    };

    private void picturesSection(LinearLayout col) {
        col.addView(Ui.sectionLabel(a, "شخصيات وأشياء جاهزة بالصور"));
        GridLayout g = new GridLayout(a);
        g.setColumnCount(3);
        for (String[] it : PICTURES) {
            final String label = it[0];
            final String pack = it[1];
            final String file = it[2];
            final String base = it[3];
            final int size = Integer.parseInt(it[4]);
            LinearLayout card = Ui.column(a);
            card.setGravity(Gravity.CENTER);
            card.setPadding(dp(6), dp(10), dp(6), dp(8));
            card.setBackground(Ui.ripple(Ui.SURFACE_2, dp(14)));
            android.widget.ImageView thumb = new android.widget.ImageView(a);
            try (java.io.InputStream in = a.getAssets().open("collections/" + pack + "/" + file)) {
                thumb.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in));
            } catch (Exception ignored) {
            }
            thumb.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            card.addView(thumb, new LinearLayout.LayoutParams(dp(56), dp(56)));
            TextView t = Ui.text(a, label, 13, Ui.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(6), 0, 0);
            card.addView(t);
            cardViews.put(label, card);
            card.setOnClickListener(v -> {
                hideSheet();
                addPicture(label, pack, file, base, size);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            g.addView(card, lp);
        }
        col.addView(g, Ui.matchWrap());
    }

    private void addPicture(final String label, final String pack, final String file, final String base, final int size) {
        shell.save();
        Bridge.query(() -> Bridge.editor().getProject().getPath(), path -> new Thread(() -> {
            try {
                java.io.File images = new java.io.File(path, "images");
                images.mkdirs();
                if (!CollectionsDialog.copy(a, pack + "/" + file, images)) {
                    throw new Exception("تعذّر نسخ الصورة إلى لعبتك.");
                }
                // keep the picture's shape: its longest side becomes 120
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (java.io.InputStream in = a.getAssets().open("collections/" + pack + "/" + file)) {
                    android.graphics.BitmapFactory.decodeStream(in, null, o);
                }
                float k = (float) size / Math.max(1, Math.max(o.outWidth, o.outHeight));
                int w = Math.max(16, Math.round(o.outWidth * k));
                int h = Math.max(16, Math.round(o.outHeight * k));
                String name = CardOps.uniqueName(base);
                JsonObject props = new JsonObject();
                props.addProperty("x", 200 + 70 * (pictureCount % 6));
                props.addProperty("y", 250);
                props.addProperty("width", w);
                props.addProperty("height", h);
                props.addProperty("image", "/" + file);
                props.addProperty("type", "STATIC"); // stays where it is put (the lesson makes the player dynamic)
                CardOps.addElement(name, "BOX", props.toString());
                pictureCount++;
                added = true;
                done[2] = true;
                a.runOnUiThread(() -> {
                    setHint("أضفتُ «" + label + "» إلى لعبتك. المسها لتختارها وتحرّكها.");
                    if (tour == 2) tourEvent("added:مربع");
                    else if (tour == 0) askRole(name, label);
                });
            } catch (Throwable t) {
                a.runOnUiThread(() -> error(t));
            }
        }).start());
    }
    // =============================================================== role wizard after adding a picture
    // player / enemy / collectible / decoration, then only the few questions that role needs; the rest is automatic.

    private String playerName = null;

    private boolean needPlayer() {
        if (playerName == null) {
            setHint("أضف اللاعب أولاً: اختر «لاعب» عند إضافة صورته.");
            return true;
        }
        return false;
    }

    private void askRole(final String name, final String label) {
        menu("ما دور «" + label + "» في لعبتك؟",
                new String[]{"لاعب (أتحكم به)", "عدو", "شيء يُجمع (يعطي نقطة ويختفي)", "ديكور (لا يفعل شيئاً)"},
                new Runnable[]{
                        () -> askMove(name),
                        () -> {
                            if (!needPlayer()) askEnemy(name);
                        },
                        () -> {
                            if (needPlayer()) return;
                            makeCollectible(name);
                        },
                        () -> setHint("تمام، سيبقى «" + label + "» ديكوراً.")
                });
    }

    private void askMove(final String name) {
        menu("كيف تريد أن تحرّكه؟", new String[]{"بعصا التحكم (حركة من الأعلى)", "باللمس (يتبع إصبعي)", "منصات: يمشي ويقفز"}, new Runnable[]{
                () -> setupPlayer(name, true),
                () -> setupPlayer(name, false),
                () -> setupPlatformer(name)
        });
    }

    private void askEnemy(final String name) {
        menu("ماذا يحدث عندما يلمس اللاعب هذا العدو؟",
                new String[]{"يخسر اللاعب حياة ويعود لنقطة البداية", "يصطدمان ويرتدان (مثل السيارات)", "لا شيء"},
                new Runnable[]{
                        () -> ensureSounds(() -> {
                            ArrayList<String> ids = new ArrayList<>();
                            ids.add("sound");
                            ids.add("life");
                            ids.add("respawn");
                            HashMap<String, String> param = new HashMap<>();
                            param.put("sound", "hit.wav");
                            applyCards(name, playerName, ids, param);
                        }),
                        () -> new Thread(() -> {
                            try {
                                CardOps.setProps(name, "{\"type\":\"DYNAMIC\"}");
                                a.runOnUiThread(() -> setHint("سيصطدم اللاعب والعدو ويرتدان عند اللعب."));
                            } catch (Throwable t) {
                                a.runOnUiThread(() -> error(t));
                            }
                        }).start(),
                        () -> setHint("تمام، لن يحدث شيء عند اللمس.")
                });
    }

    /** Makes {@code name} the player: dynamic body, no gravity (top-down), and moved by the joystick or by touching the screen. */
    private void setupPlayer(final String name, final boolean joystick) {
        playerName = name;
        shell.save();
        setHint("جارٍ تجهيز اللاعب...");
        new Thread(() -> {
            try {
                CardOps.setProps(name, "{\"type\":\"DYNAMIC\",\"Fixed Rotation\":true}");
                JsonArray g = new JsonArray();
                g.add(block("setWorldGravity", "strength", "0"));
                CardOps.addToSceneEvent(a, "OnCreate", g.toString(), null);
                JsonArray step = new JsonArray();
                if (joystick) {
                    String joy = null;
                    for (String[] k : CardOps.elementKinds()) {
                        if (joy == null && k[1] != null && k[1].toUpperCase().contains("JOYSTICK")) joy = k[0];
                    }
                    if (joy == null) {
                        joy = CardOps.uniqueName("joystick");
                        CardOps.addElement(joy, "JOYSTICK", "{\"width\":300,\"height\":300,\"x\":220,\"y\":220}");
                    }
                    step.add(block("moveWithJoystick", "body", name, "joystick", joy, "speed", "350"));
                } else {
                    JsonObject tx = new JsonObject();
                    tx.addProperty("r", "touch x");
                    tx.add("args", new JsonArray());
                    JsonObject ty = new JsonObject();
                    ty.addProperty("r", "touch y");
                    ty.add("args", new JsonArray());
                    JsonObject go = new JsonObject();
                    go.addProperty("block", "goTo");
                    JsonObject gf = new JsonObject();
                    gf.addProperty("body", name);
                    gf.add("x", tx);
                    gf.add("y", ty);
                    go.add("fields", gf);
                    JsonArray doArr = new JsonArray();
                    doArr.add(go);
                    JsonObject iff = new JsonObject();
                    iff.addProperty("block", "ifTouching");
                    iff.add("fields", new JsonObject());
                    iff.add("do", doArr);
                    step.add(iff);
                }
                CardOps.addToSceneEvent(a, "OnStep", step.toString(), null);
                a.runOnUiThread(() -> setHint(joystick
                        ? "تم! لاعبك يتحرك الآن بعصا التحكم. جرّبه بزر «٣ العب»."
                        : "تم! لاعبك يتبع إصبعك الآن. جرّبه بزر «٣ العب»."));
            } catch (Throwable t) {
                a.runOnUiThread(() -> error(t));
            }
        }).start();
    }
    /**
     * Platformer: gravity, walking with the joystick and a green jump button (the documented "Coin Run" recipe).
     * The player can jump at any moment (there is no ground check yet), so add a ground under it.
     */
    private void setupPlatformer(final String name) {
        playerName = name;
        shell.save();
        setHint("جارٍ تجهيز لاعب المنصات...");
        Bridge.query(() -> Bridge.editor().getProject().getPath(), path -> new Thread(() -> {
            try {
                java.io.File images = new java.io.File(path, "images");
                images.mkdirs();
                if (!CollectionsDialog.copy(a, "platformer/btn_jump.png", images)) {
                    throw new Exception("تعذّر نسخ صورة زر القفز.");
                }
                copyReadySounds(path);
                CardOps.setProps(name, "{\"type\":\"DYNAMIC\",\"Fixed Rotation\":true}");
                JsonArray g = new JsonArray();
                g.add(block("setWorldGravity", "strength", "800"));
                CardOps.addToSceneEvent(a, "OnCreate", g.toString(), null);
                String joy = null;
                for (String[] k : CardOps.elementKinds()) {
                    if (joy == null && k[1] != null && k[1].toUpperCase().contains("JOYSTICK")) joy = k[0];
                }
                if (joy == null) {
                    joy = CardOps.uniqueName("joystick");
                    CardOps.addElement(joy, "JOYSTICK", "{\"width\":300,\"height\":300,\"x\":40,\"y\":40,\"z\":100}");
                }
                JsonArray step = new JsonArray();
                step.add(block("walkWithJoystick", "body", name, "joystick", joy, "speed", "300"));
                CardOps.addToSceneEvent(a, "OnStep", step.toString(), null);
                String jumpName = CardOps.uniqueName("jumpBtn");
                CardOps.addElement(jumpName, "BOX", "{\"type\":\"UI\",\"x\":540,\"y\":60,\"width\":150,\"height\":150,\"image\":\"/btn_jump.png\",\"z\":100}");
                JsonArray jump = new JsonArray();
                jump.add(block("jump", "body", name, "power", "450"));
                jump.add(block("playSound", "Sound", "jump.wav"));
                CardOps.addToElementEvent(a, jumpName, "onTouchStart", jump.toString());
                a.runOnUiThread(() -> setHint("تم! العصا للمشي والزر الأخضر للقفز. أضف «أرض عشبية» تحت لاعبك وإلا سيسقط."));
            } catch (Throwable t) {
                a.runOnUiThread(() -> error(t));
            }
        }).start());
    }
    // =============================================================== ready sound effects (assets/sounds)

    private static final String[] READY_SOUNDS = {"coin.wav", "jump.wav", "hit.wav", "win.wav"};

    /** Copies the ready sound effects into the game's sounds folder. Files that already exist are kept. */
    private void copyReadySounds(String projectPath) {
        java.io.File dir = new java.io.File(projectPath, "sounds");
        dir.mkdirs();
        for (String f : READY_SOUNDS) {
            java.io.File target = new java.io.File(dir, f);
            if (target.exists()) continue;
            try (java.io.InputStream in = a.getAssets().open("sounds/" + f);
                 java.io.OutputStream out = new java.io.FileOutputStream(target)) {
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
            } catch (Exception ignored) {
            }
        }
    }

    /** Makes sure the ready sounds are in the game, then runs {@code then} on the UI thread. */
    private void ensureSounds(final Runnable then) {
        Bridge.query(() -> Bridge.editor().getProject().getPath(), path -> new Thread(() -> {
            copyReadySounds(path);
            a.runOnUiThread(then);
        }).start());
    }
}
