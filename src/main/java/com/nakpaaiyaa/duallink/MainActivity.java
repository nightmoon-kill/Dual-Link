package com.nakpaaiyaa.duallink;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.Presentation;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Display;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;

import static com.nakpaaiyaa.duallink.PixelTheme.*;

import com.nakpaaiyaa.duallink.ControllerArt.Shape;

public final class MainActivity extends Activity implements DisplayManager.DisplayListener {
    private static final int A = 1, B = 2, SELECT = 4, START = 8;
    private static final int RIGHT = 16, LEFT = 32, UP = 64, DOWN = 128, KEY_R = 256, L = 512;
    private static final int KEY_X = 1 << 10, KEY_Y = 1 << 11;
    private static final int ROM = 20, IMPORT = 30, EXPORT = 40;
    private static final int TOP_BOTTOM = 0, SIDE_BY_SIDE = 1, AUTO = -1;

    private static final int HOME_PORTRAIT = 0, HOME_LANDSCAPE = 1, HOME_DUAL = 2;

    static MainActivity runningActivity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String[] hashes = new String[2];
    private final String[] names = new String[2];
    private final GameScreen[] gameFrames = new GameScreen[2];
    private final boolean[] dsTouchLarge = new boolean[2];
    private final TextView[] badges = new TextView[2];
    private final TextView[] localizedPadKeys = new TextView[6];
    private final ArrayList<View> overlayKeys = new ArrayList<>();
    private static final int[] PAD_LABELS = {
        R.string.pad_up, R.string.pad_left, R.string.pad_right,
        R.string.pad_down, R.string.pad_select, R.string.pad_start
    };
    private final short[] pcm = new short[2048];
    private final Runnable drawFrame = this::drawFrame;
    private final Runnable secondScreenTimeout = this::secondScreenFailed;
    private DisplayManager displays;
    private SaveStore storage;
    private SharedPreferences preferences;
    private Resources uiResources;
    private Typeface pixelFont;
    private boolean thai;
    private LinearLayout root, screens;
    private TextView activeButton, layoutButton, secondButton, endButton, gameLanguage;
    private FrameLayout pad;
    private ImageButton padButton;
    private Presentation presentation;
    private SecondScreenActivity secondActivity;
    private GameScreen secondGame;
    private int requestedDisplay = Display.INVALID_DISPLAY;
    private int secondSide = 1;
    private int declinedDisplay = Display.INVALID_DISPLAY;
    private int active, touchKeys, accessibilityKeys, buttonKeys, hatKeys, audioOffset, audioCount;
    private int arrangement, homeMode;
    private final View[] homePlayers = new View[2];
    private View homeDualStatus;
    private FrameLayout secondHome;
    private boolean useSecondScreen, visible, busy;
    private long session;
    private boolean dsSession;
    private AudioTrack sound;
    private Bitmap creditArt;
    private int mutedScreens;
    private int audioSide = -1;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BEZEL);
        getWindow().setNavigationBarColor(BEZEL);
        displays = getSystemService(DisplayManager.class);
        displays.registerDisplayListener(this, handler);
        storage = new SaveStore(getFilesDir(), getContentResolver());
        preferences = getSharedPreferences("duallink", MODE_PRIVATE);
        thai = "th".equals(preferences.getString("language", "en"));
        mutedScreens = preferences.getInt("mutedScreens", 0);
        loadUiResources();
        pixelFont = getResources().getFont(R.font.silkscreen_bold);
        arrangement = preferences.getInt("arrangement", AUTO);
        useSecondScreen = preferences.getBoolean("secondScreen", true);
        for (int side = 0; side < 2; ++side) {
            hashes[side] = preferences.getString("hash" + side, null);
            names[side] = preferences.getString("name" + side, null);
        }
        homeMode = preferences.getInt("homeMode", HOME_PORTRAIT);
        runningActivity = this;
        orientHome();
        renderHome();
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (session != 0) {
            pauseEmulation(false);
            openAudio();
            handler.post(drawFrame);
        }
        refreshSecondScreen();
    }

    @Override protected void onStop() {
        visible = false;
        handler.removeCallbacks(drawFrame);
        if (root != null) root.removeCallbacks(drawFrame);
        clearKeys();
        closeAudio();
        if (session != 0) pauseEmulation(true);
        super.onStop();
    }

    @Override protected void onDestroy() {
        stop();
        closeSecondScreen();
        if (runningActivity == this) runningActivity = null;
        displays.unregisterDisplayListener(this);
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (session != 0) {
            applyArrangement();
        } else {
            renderHome();
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && session != 0) hideBars(getWindow());
        if (!focused) clearKeys();
    }

    @Override public void onBackPressed() {
        if (session == 0) {
            super.onBackPressed();
        } else {
            stop();
            renderHome();
        }
    }

    static void hideBars(Window window) {
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    private void loadUiResources() {
        Configuration locale = new Configuration(getResources().getConfiguration());
        locale.setLocale(thai ? Locale.forLanguageTag("th") : Locale.ENGLISH);
        uiResources = createConfigurationContext(locale).getResources();
    }

    private String copy(int resource, Object... args) {
        return args.length == 0 ? uiResources.getString(resource) : uiResources.getString(resource, args);
    }

    private String sideName(int side) { return side == 0 ? "A" : "B"; }

    private TextView languageButton() {
        TextView button = action("", this::toggleLanguage);
        button.setTypeface(pixelFont);
        button.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
        button.setTextSize(11);
        styleButton(button, BEZEL, EDGE, INK, SHADOW, WHITE);
        updateLanguageButton(button);
        return button;
    }

    private void updateLanguageButton(TextView button) {
        // The current language is listed first.
        button.setText(thai ? "TH/EN" : "EN/TH");
        String english = copy(R.string.language_en);
        String thaiLabel = copy(R.string.language_th);
        button.setContentDescription(copy(R.string.language_status,
                thai ? thaiLabel : english, thai ? english : thaiLabel));
    }

    private void toggleLanguage() {
        thai = !thai;
        preferences.edit().putString("language", thai ? "th" : "en").apply();
        loadUiResources();
        if (session == 0) renderHome();
        else updateGameLabels();
    }

    private void orientHome() {
        int orientation = homeMode == HOME_LANDSCAPE ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : homeMode == HOME_PORTRAIT ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        if (getRequestedOrientation() != orientation) setRequestedOrientation(orientation);
    }

    private void chooseHomeMode() {
        if (busy) return;
        String[] choices = {copy(R.string.home_portrait), copy(R.string.home_landscape), copy(R.string.home_dual)};
        new AlertDialog.Builder(this).setTitle(copy(R.string.home_layout))
                .setSingleChoiceItems(choices, homeMode, (dialog, which) -> {
                    dialog.dismiss();
                    homeMode = which;
                    preferences.edit().putInt("homeMode", which).apply();
                    if (which == HOME_DUAL) {
                        useSecondScreen = true;
                        preferences.edit().putBoolean("secondScreen", true).apply();
                    }
                    declinedDisplay = Display.INVALID_DISPLAY;
                    orientHome();
                    renderHome();
                    refreshSecondScreen();
                }).setNegativeButton(copy(R.string.cancel), null).show();
    }

    private void renderHome() {
        orientHome();
        getWindow().getDecorView().setSystemUiVisibility(0);
        LinearLayout page = column();
        setContentView(homePage(this, page, homeMode == HOME_LANDSCAPE ? 940 : 540));
        page.addView(homeHeader());
        space(page, 8);

        int modeLabel = homeMode == HOME_LANDSCAPE ? R.string.home_landscape
                : homeMode == HOME_DUAL ? R.string.home_dual : R.string.home_portrait;
        page.addView(action(copy(R.string.home_layout_button, copy(modeLabel)), this::chooseHomeMode),
                new LinearLayout.LayoutParams(-1, dp(40)));
        homeDualStatus = null;
        if (homeMode == HOME_DUAL) {
            homeDualStatus = label(copy(R.string.home_dual_wait), 13, INK);
            page.addView(homeDualStatus);
        }
        space(page, 10);

        boolean row = homeMode == HOME_LANDSCAPE;
        LinearLayout players = new LinearLayout(this);
        players.setBaselineAligned(false);
        players.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int side = 0; side < 2; ++side) {
            LinearLayout card = homePlayer(this, side);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(row ? 0 : -1, -2, row ? 1 : 0);
            params.setMargins(0, 0, row && side == 0 ? dp(8) : 0, dp(8));
            players.addView(card, params);
            homePlayers[side] = card;
        }
        page.addView(players);
        TextView begin = action(copy(busy ? R.string.opening : R.string.start_link), this::start);
        begin.setTypeface(thai || busy ? Typeface.DEFAULT_BOLD : pixelFont);
        begin.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
        begin.setTextSize(17);
        styleButton(begin, BERRY, 0xff652442, 0xff4c2137, SHADOW, WHITE);
        enable(begin, !busy && hashes[0] != null && hashes[1] != null);
        page.addView(begin, new LinearLayout.LayoutParams(-1, dp(54)));
        page.addView(homeCredit());
        syncHomePlayers();
    }

    private View homePage(android.content.Context context, LinearLayout page, int maxWidth) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(SHELL);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        float density = context.getResources().getDisplayMetrics().density;
        int margin = Math.round(12 * density);
        container.setPadding(margin, margin, margin, margin);
        container.addView(page, new LinearLayout.LayoutParams(Math.max(1, Math.min(Math.round(maxWidth * density),
                context.getResources().getDisplayMetrics().widthPixels - 2 * margin)), -2));
        scroll.addView(container);
        return scroll;
    }

    private LinearLayout homePlayer(android.content.Context context, int side) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(14));
        card.setBackground(panel(PAPER, EDGE, SHADOW, dp(2)));
        TextView sideLabel = label(context, copy(R.string.side, sideName(side)), 16, INK);
        sideLabel.setTypeface(thai ? Typeface.DEFAULT_BOLD : pixelFont);
        card.addView(sideLabel);
        space(card, 4);
        TextView name = label(context, names[side] == null ? copy(R.string.no_rom) : names[side],
                15, names[side] == null ? MUTED : INK);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(name);
        space(card, 9);
        LinearLayout actions = new LinearLayout(context);
        TextView choose = action(context, copy(R.string.pick_rom), () -> pick(ROM + side));
        enable(choose, !busy);
        addWeighted(actions, choose, 49);
        TextView importButton = action(context, copy(R.string.import_save), () -> confirmImport(side));
        TextView exportButton = action(context, copy(R.string.export_save), () -> chooseExportFormat(side));
        boolean hasRom = hashes[side] != null;
        boolean hasSave = hasRom && storage.save(hashes[side], side).getBaseFile().length() > 0;
        enable(importButton, hasRom && !busy);
        enable(exportButton, hasSave && !busy);
        addWeighted(actions, importButton, 49);
        addWeighted(actions, exportButton, 49);
        card.addView(actions);
        return card;
    }

    private LinearLayout homeCredit() {
        LinearLayout page = column();
        space(page, 14);
        TextView credit = label(copy(R.string.creator_credit), 15, INK);
        credit.setTypeface(Typeface.DEFAULT_BOLD);
        credit.setGravity(Gravity.CENTER);
        page.addView(credit);
        space(page, 6);
        ImageView artwork = new ImageView(this);
        if (creditArt == null) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 4;
            creditArt = BitmapFactory.decodeResource(getResources(), R.drawable.nakpaaiyaa_credit, options);
        }
        artwork.setImageBitmap(creditArt);
        artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams art = new LinearLayout.LayoutParams(dp(104), dp(104));
        art.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(artwork, art);
        return page;
    }

    private void syncHomePlayers() {
        for (int side = 0; side < 2; side++) {
            if (homePlayers[side] != null) {
                homePlayers[side].setVisibility(secondHome != null && side == secondSide ? View.GONE : View.VISIBLE);
            }
        }
        if (homeDualStatus != null) homeDualStatus.setVisibility(secondHome == null ? View.VISIBLE : View.GONE);
        if (secondHome != null) {
            android.content.Context context = secondHome.getContext();
            LinearLayout page = new LinearLayout(context);
            page.setOrientation(LinearLayout.VERTICAL);
            page.addView(homePlayer(context, secondSide));
            secondHome.removeAllViews();
            secondHome.addView(homePage(context, page, 540), new FrameLayout.LayoutParams(-1, -1));
        }
    }

    private View homeHeader() {
        LinearLayout bezel = column();
        bezel.setPadding(dp(9), dp(9), dp(9), dp(12));
        bezel.setBackground(panel(BEZEL, INK, SHADOW, dp(3)));
        LinearLayout lcd = new LinearLayout(this);
        lcd.setPadding(dp(12), dp(10), dp(10), dp(9));
        lcd.setBackground(panel(LCD, SCREEN, INK, dp(2)));
        lcd.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleBlock = column();
        TextView title = label("DUAL\nLINK", 27, LCD_INK);
        title.setTypeface(pixelFont);
        title.setIncludeFontPadding(false);
        titleBlock.addView(title);
        space(titleBlock, 6);
        TextView platform = label(copy(R.string.platforms), 10, LCD_INK);
        platform.setTypeface(pixelFont);
        platform.setSingleLine(true);
        titleBlock.addView(platform);
        lcd.addView(titleBlock, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout right = column();
        right.setGravity(Gravity.END);
        right.addView(languageButton(), new LinearLayout.LayoutParams(dp(70), dp(37)));
        LinkGlyph glyph = new LinkGlyph(this);
        right.addView(glyph, new LinearLayout.LayoutParams(dp(88), dp(49)));
        lcd.addView(right);
        bezel.addView(lcd, new LinearLayout.LayoutParams(-1, -2));
        return bezel;
    }

    private void enable(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : .38f);
    }

    private void confirmImport(int side) {
        if (storage.save(hashes[side], side).getBaseFile().length() == 0) {
            pick(IMPORT + side);
            return;
        }
        new AlertDialog.Builder(this).setMessage(copy(R.string.replace_save, sideName(side)))
            .setNegativeButton(copy(R.string.cancel), null)
            .setPositiveButton(copy(R.string.pick_new_save), (dialog, which) -> pick(IMPORT + side)).show();
    }

    private void chooseExportFormat(int side) {
        if (busy) return;
        new AlertDialog.Builder(this)
                .setTitle(copy(R.string.export_format))
                .setItems(new String[] {".sav", isDsRom(side) ? ".srm" : ".srm (RetroArch)"}, (dialog, which) -> {
                    String name = names[side];
                    int dot = name.lastIndexOf('.');
                    if (dot > 0) name = name.substring(0, dot);
                    String filename = name + (which == 0 ? ".sav" : ".srm");
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .setType("application/octet-stream")
                            .putExtra(Intent.EXTRA_TITLE, filename);
                    launchPicker(intent, EXPORT + side);
                })
                .setNegativeButton(copy(R.string.cancel), null)
                .show();
    }

    private void pick(int request) {
        launchPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), request);
    }

    private void launchPicker(Intent intent, int request) {
        if (busy) return;
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            if (secondHome != null && request % 10 == secondSide) {
                if (secondActivity != null) {
                    secondActivity.openDocument(intent, request);
                } else {
                    ActivityOptions options = ActivityOptions.makeBasic().setLaunchDisplayId(requestedDisplay);
                    try {
                        startActivityForResult(intent, request, options.toBundle());
                    } catch (android.content.ActivityNotFoundException | SecurityException | IllegalArgumentException e) {
                        startActivityForResult(intent, request);
                    }
                }
            } else {
                startActivityForResult(intent, request);
            }
        } catch (android.content.ActivityNotFoundException e) {
            notice(copy(R.string.no_picker));
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        receiveDocument(request, result, data);
    }

    void receiveDocument(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        int action = request / 10 * 10;
        int side = request % 10;
        if (side > 1 || action < ROM || action > EXPORT) return;
        Uri uri = data.getData();
        String hash = hashes[side];
        busy = true;
        renderHome();
        new Thread(() -> {
            String imported = null;
            String name = null;
            int message = 0;
            try {
                if (action == ROM) {
                    SaveStore.ImportedRom rom = storage.importRom(uri, displayName(uri));
                    name = rom.name;
                    imported = rom.hash;
                } else if (action == IMPORT) {
                    storage.importSave(uri, hash, side);
                    message = R.string.import_done;
                } else {
                    storage.exportSave(uri, hash, side);
                    message = R.string.export_done;
                }
            } catch (SaveStore.RomImportException e) {
                message = e.message;
            } catch (IOException | RuntimeException e) {
                if (action == ROM) message = R.string.rom_file_error;
                else if (action == IMPORT) message = R.string.import_error;
                else message = R.string.export_error;
            }
            String loadedHash = imported;
            String loadedName = name;
            int status = message;
            handler.post(() -> {
                if (loadedHash != null) {
                    hashes[side] = loadedHash;
                    names[side] = loadedName;
                    preferences.edit().putString("hash" + side, loadedHash).putString("name" + side, loadedName).apply();
                }
                if (isDestroyed()) return;
                busy = false;
                if (status != 0) notice(status == R.string.import_done
                        ? copy(status, sideName(side)) : copy(status));
                renderHome();
            });
        }, "Dual Link files").start();
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                String name = column < 0 ? null : cursor.getString(column);
                if (name != null && !name.trim().isEmpty()) return name;
            }
        } catch (RuntimeException e) {
            // The document stream may still be readable when metadata is unavailable.
        }
        String path = uri.getLastPathSegment();
        if (path == null) return null;
        String name = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf(':')) + 1);
        return RomFormat.isDsName(name) || RomFormat.isGameBoyName(name) ? name : null;
    }

    private boolean isDsRom(int side) {
        return RomFormat.isDsName(names[side]);
    }

    private void start() {
        if (busy || session != 0) return;
        for (String hash : hashes) {
            if (hash == null || !storage.rom(hash).isFile()) {
                notice(copy(R.string.reselect_roms));
                return;
            }
        }
        boolean nds = isDsRom(0);
        if (nds != isDsRom(1)) {
            notice(copy(R.string.pair_platforms));
            return;
        }
        String romA = storage.rom(hashes[0]).getPath();
        String romB = storage.rom(hashes[1]).getPath();
        String saveA = storage.save(hashes[0], 0).getBaseFile().getPath();
        String saveB = storage.save(hashes[1], 1).getBaseFile().getPath();
        if (nds) {
            busy = true;
            renderHome();
            new Thread(() -> {
                long[] handle = new long[1];
                int error;
                try {
                    error = DsEmulator.open(romA, romB, saveA, saveB, handle);
                } catch (LinkageError e) {
                    error = 5;
                }
                int status = error;
                handler.post(() -> {
                    busy = false;
                    if (isDestroyed() || isFinishing()) {
                        if (status == 0) DsEmulator.close(handle[0]);
                        return;
                    }
                    finishStart(true, status, handle[0]);
                });
            }, "Dual Link DS loader").start();
        } else {
            long[] handle = new long[1];
            int error = Emulator.open(romA, romB, saveA, saveB, handle);
            finishStart(false, error, handle[0]);
        }
    }

    private void finishStart(boolean nds, int error, long handle) {
        if (error != 0) {
            if (nds) renderHome();
            if (error == 6) notice(copy(R.string.pair_platforms));
            else if (nds && error == 7) notice(copy(R.string.ds_rom_memory));
            else if (error == 1 || error == 2) notice(copy(R.string.rom_start_error, sideName(error - 1)));
            else if (error == 3 || error == 4) notice(copy(R.string.save_start_error, sideName(error - 3)));
            else notice(copy(R.string.emulator_start_error, error));
            return;
        }
        closeSecondScreen();
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        dsSession = nds;
        session = handle;
        runningActivity = this;
        declinedDisplay = Display.INVALID_DISPLAY;
        active = 0;
        dsTouchLarge[0] = dsTouchLarge[1] = false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideBars(getWindow());
        renderGame();
        if (visible) {
            openAudio();
            refreshSecondScreen();
            handler.post(drawFrame);
        } else {
            pauseEmulation(true);
        }
    }

    private void stop() {
        if (session == 0) return;
        handler.removeCallbacks(drawFrame);
        if (root != null) root.removeCallbacks(drawFrame);
        if (dsSession) {
            for (GameScreen screen : gameFrames) screen.releaseStylus();
            if (secondGame != null) secondGame.releaseStylus();
        }
        closeSecondScreen();
        closeAudio();
        clearKeys();
        long closing = session;
        session = 0;
        if (dsSession) DsEmulator.close(closing);
        else Emulator.close(closing);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        handler.post(() -> { if (!isDestroyed() && session == 0) refreshSecondScreen(); });
    }

    private void renderGame() {
        root = column();
        root.setPadding(dp(5), dp(4), dp(5), dp(4));
        root.setBackgroundColor(SHELL);
        setContentView(root);

        LinearLayout layoutControls = new LinearLayout(this);
        activeButton = action("", () -> setActive(active ^ 1));
        styleButton(activeButton, ControllerArt.DECK, BEZEL, INK, SHADOW, WHITE);
        layoutButton = action("", this::toggleArrangement);
        secondButton = action("", this::toggleSecondScreen);
        endButton = action("", () -> { stop(); renderHome(); });
        gameLanguage = languageButton();
        addWeighted(layoutControls, activeButton, 43);
        addWeighted(layoutControls, layoutButton, 43);
        addWeighted(layoutControls, secondButton, 43);
        addWeighted(layoutControls, endButton, 43);
        padButton = new ImageButton(this);
        padButton.setPadding(0, 0, 0, 0);
        padButton.setScaleType(ImageView.ScaleType.CENTER);
        padButton.setImageResource(R.drawable.ic_touch_pad);
        padButton.setBackground(panel(BEZEL, INK, SHADOW, dp(2)));
        padButton.setOnClickListener(view -> setPadVisible(pad.getVisibility() != View.VISIBLE));
        LinearLayout.LayoutParams padToggle = new LinearLayout.LayoutParams(dp(43), dp(43));
        padToggle.setMargins(dp(2), dp(2), dp(2), dp(2));
        layoutControls.addView(padButton, padToggle);
        LinearLayout.LayoutParams lang = new LinearLayout.LayoutParams(dp(57), dp(43));
        lang.setMargins(dp(2), dp(2), dp(2), dp(2));
        layoutControls.addView(gameLanguage, lang);
        root.addView(layoutControls);

        FrameLayout playArea = new FrameLayout(this);
        playArea.setMotionEventSplittingEnabled(true);
        root.addView(playArea, new LinearLayout.LayoutParams(-1, 0, 1f));
        screens = new LinearLayout(this);
        screens.setMotionEventSplittingEnabled(true);
        playArea.addView(screens, new FrameLayout.LayoutParams(-1, -1));
        for (int side = 0; side < 2; ++side) {
            GameScreen frame = createGameScreen(this, side);
            frame.setPadding(dp(4), dp(4), dp(4), dp(5));
            TextView badge = label(Integer.toString(side + 1), 12, WHITE);
            badge.setTypeface(pixelFont);
            badge.setGravity(Gravity.CENTER);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(dp(26), dp(25), Gravity.TOP | Gravity.LEFT);
            badgeParams.setMargins(dp(4), dp(4), 0, 0);
            frame.addView(badge, badgeParams);
            gameFrames[side] = frame;
            badges[side] = badge;
        }
        addPad(playArea);
        applyArrangement();
    }

    private void addPad(FrameLayout playArea) {
        overlayKeys.clear();
        FrameLayout deck = new FrameLayout(this);
        pad = deck;
        deck.setAlpha(.62f);
        deck.setMotionEventSplittingEnabled(true);
        int height = dp(151);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-1, height, Gravity.LEFT | Gravity.BOTTOM);
        playArea.addView(deck, position);
        deck.setPivotX(0);
        deck.setPivotY(height);
        playArea.addOnLayoutChangeListener((view, left, top, right, bottom, ol, ot, or, ob) -> {
            int width = right - left;
            int availableHeight = bottom - top;
            if (width == 0 || availableHeight == 0) return;
            float scale = Math.min(1f, Math.min(width / (float) dp(300), availableHeight / (float) height));
            deck.setScaleX(scale);
            deck.setScaleY(scale);
            int layoutWidth = Math.round(width / scale);
            if (position.width != layoutWidth) {
                position.width = layoutWidth;
                deck.setLayoutParams(position);
            }
        });

        TextView left = padKey("L", L, Shape.LEFT_SHOULDER, 24);
        left.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        left.setPadding(dp(13), 0, 0, dp(2));
        addDeckView(deck, left, 76, 33, Gravity.LEFT, 13, 6);
        TextView right = padKey("R", KEY_R, Shape.RIGHT_SHOULDER, 24);
        right.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        right.setPadding(0, 0, dp(13), dp(2));
        addDeckView(deck, right, 76, 33, Gravity.RIGHT, 13, 6);

        FrameLayout cross = new FrameLayout(this);
        cross.setBackground(new ControllerArt(Shape.CROSS));
        cross.setMotionEventSplittingEnabled(true);
        addDeckView(deck, cross, 105, 105, Gravity.LEFT, 13, 41);
        localizedPadKeys[0] = padKey("▲", UP, Shape.DIRECTION, 22);
        localizedPadKeys[1] = padKey("◀", LEFT, Shape.DIRECTION, 22);
        localizedPadKeys[2] = padKey("▶", RIGHT, Shape.DIRECTION, 22);
        localizedPadKeys[3] = padKey("▼", DOWN, Shape.DIRECTION, 22);
        addDeckView(cross, localizedPadKeys[0], 35, 35, Gravity.CENTER_HORIZONTAL, 0, 0);
        addDeckView(cross, localizedPadKeys[1], 35, 35, Gravity.LEFT, 0, 35);
        addDeckView(cross, localizedPadKeys[2], 35, 35, Gravity.RIGHT, 0, 35);
        addDeckView(cross, localizedPadKeys[3], 35, 35, Gravity.CENTER_HORIZONTAL, 0, 70);

        addDeckView(deck, padKey("A", A, Shape.FACE, 25), 52, 52, Gravity.RIGHT, 13, 49);
        addDeckView(deck, padKey("B", B, Shape.FACE, 25), 52, 52, Gravity.RIGHT, 62, 94);
        if (dsSession) {
            LinearLayout extra = new LinearLayout(this);
            extra.addView(padKey("Y", KEY_Y, Shape.FACE, 15), new LinearLayout.LayoutParams(dp(29), dp(29)));
            extra.addView(padKey("X", KEY_X, Shape.FACE, 15), new LinearLayout.LayoutParams(dp(29), dp(29)));
            addDeckView(deck, extra, 58, 29, Gravity.CENTER_HORIZONTAL, 0, 15);
        }
        localizedPadKeys[4] = padKey("SELECT", SELECT, Shape.PILL, 11);
        localizedPadKeys[5] = padKey("START", START, Shape.PILL, 11);
        addDeckView(deck, localizedPadKeys[4], 62, 32, Gravity.CENTER_HORIZONTAL, 0, 50);
        addDeckView(deck, localizedPadKeys[5], 62, 32, Gravity.CENTER_HORIZONTAL, 0, 86);
    }

    private void addDeckView(FrameLayout parent, View view, int width, int height,
                             int gravity, int edge, int top) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                dp(width), dp(height), Gravity.TOP | gravity);
        params.setMargins(gravity == Gravity.LEFT ? dp(edge) : 0, dp(top),
                gravity == Gravity.RIGHT ? dp(edge) : 0, 0);
        parent.addView(view, params);
    }

    private TextView padKey(String text, int bit, Shape shape, int textSize) {
        TextView key = action(text, () -> {
            long playing = session;
            if (playing == 0) return;
            int side = active;
            accessibilityKeys |= bit;
            sendKeys();
            handler.postDelayed(() -> {
                if (session == playing && active == side) {
                    accessibilityKeys &= ~bit;
                    sendKeys();
                }
            }, 70);
        });
        overlayKeys.add(key);
        key.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
        key.setTextSize(textSize);
        key.setTextColor(ControllerArt.KEY_TEXT);
        key.setBackground(new ControllerArt(shape));
        key.setIncludeFontPadding(false);
        key.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchKeys |= bit;
                    v.setPressed(true);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    touchKeys &= ~bit;
                    v.setPressed(false);
                    break;
                default:
                    return true;
            }
            sendKeys();
            return true;
        });
        return key;
    }

    private void setPadVisible(boolean show) {
        if ((pad.getVisibility() == View.VISIBLE) == show) return;
        pad.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            touchKeys = accessibilityKeys = 0;
            for (View key : overlayKeys) key.setPressed(false);
            sendKeys();
        }
        updatePadButton();
    }

    private void updatePadButton() {
        boolean shown = pad.getVisibility() == View.VISIBLE;
        String action = copy(shown ? R.string.hide_touch_pad : R.string.show_touch_pad);
        padButton.setImageAlpha(shown ? 255 : 165);
        padButton.setContentDescription(action);
        padButton.setTooltipText(action);
    }

    private int resolvedArrangement() {
        if (arrangement != AUTO) return arrangement;
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? SIDE_BY_SIDE : TOP_BOTTOM;
    }

    private void toggleArrangement() {
        arrangement = resolvedArrangement() ^ 1;
        preferences.edit().putInt("arrangement", arrangement).apply();
        applyArrangement();
    }

    private void applyArrangement() {
        if (session == 0 || screens == null) return;
        boolean dual = secondGame != null;
        boolean row = resolvedArrangement() == SIDE_BY_SIDE && !dual;
        screens.removeAllViews();
        screens.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int side = 0; side < 2; ++side) {
            gameFrames[side].setFillAvailable(dual);
            if (dual && side == secondSide) continue;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(row ? 0 : -1, row ? -1 : 0, 1f);
            params.setMargins(dp(2), dp(2), dp(2), dp(3));
            screens.addView(gameFrames[side], params);
        }
        if (dual) secondGame.setFillAvailable(true);
        layoutButton.setVisibility(dual ? View.GONE : View.VISIBLE);
        secondButton.setVisibility(findSecondary() != null || dual ? View.VISIBLE : View.GONE);
        updateGameLabels();
    }

    private void updateGameLabels() {
        boolean dual = secondGame != null;
        endButton.setText(copy(R.string.end_session));
        layoutButton.setText(copy(resolvedArrangement() == SIDE_BY_SIDE ? R.string.side_by_side : R.string.stacked));
        secondButton.setText(copy(dual ? R.string.use_one_screen : R.string.use_two_screens));
        updateLanguageButton(gameLanguage);
        updatePadButton();
        for (int side = 0; side < 2; ++side) {
            updateScreenLabels(gameFrames[side], side);
            if (dual && side == secondSide) updateScreenLabels(secondGame, side);
        }
        for (int i = 0; i < PAD_LABELS.length; i++) {
            localizedPadKeys[i].setContentDescription(copy(PAD_LABELS[i]));
        }
        localizedPadKeys[4].setText(thai ? copy(R.string.pad_select) : "SELECT");
        localizedPadKeys[5].setText(thai ? copy(R.string.pad_start) : "START");
        updateActiveSide();
    }

    private void updateActiveSide() {
        String control = copy(R.string.active_side, active + 1);
        activeButton.setText(control);
        activeButton.setContentDescription(control);
        ControllerArt indicator = new ControllerArt(Shape.SCREEN_STATUS, active);
        indicator.setBounds(0, 0, dp(37), dp(18));
        activeButton.setCompoundDrawables(null, indicator, null, null);
        for (int side = 0; side < 2; ++side) {
            boolean focused = active == side;
            gameFrames[side].setBackground(panel(BEZEL, focused ? LCD_DARK : INK, SHADOW, dp(2)));
            badges[side].setBackground(panel(focused ? LCD : BEZEL, INK, SCREEN, dp(2)));
            badges[side].setTextColor(focused ? LCD_INK : WHITE);
        }
    }

    void setActive(int side) {
        if (active != side) {
            clearKeys();
            active = side;
            updateAudioSide();
        }
        updateActiveSide();
    }

    private void sendKeys() {
        if (session == 0) return;
        int keys = touchKeys | accessibilityKeys | buttonKeys | hatKeys;
        if (dsSession) DsEmulator.input(session, active, keys);
        else Emulator.input(session, active, keys);
    }

    private void clearKeys() {
        touchKeys = accessibilityKeys = buttonKeys = hatKeys = 0;
        sendKeys();
    }

    private void pauseEmulation(boolean pause) {
        if (dsSession) {
            if (pause) {
                for (GameScreen screen : gameFrames) screen.releaseStylus();
                if (secondGame != null) secondGame.releaseStylus();
            }
            DsEmulator.pause(session, pause);
        } else {
            Emulator.pause(session, pause);
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return gameKey(event) || super.dispatchKeyEvent(event);
    }

    boolean gameKey(KeyEvent event) {
        if (session == 0) return false;
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        InputDevice device = event.getDevice();
        boolean directional = code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_CENTER;
        if (down && event.getRepeatCount() == 0 && device != null && !device.isVirtual()
                && (event.isFromSource(InputDevice.SOURCE_GAMEPAD)
                    || event.isFromSource(InputDevice.SOURCE_JOYSTICK)
                    || event.isFromSource(InputDevice.SOURCE_DPAD)
                    || (device.supportsSource(InputDevice.SOURCE_DPAD) && directional)
                    || (device.supportsSource(InputDevice.SOURCE_GAMEPAD) && KeyEvent.isGamepadButton(code)))) {
            setPadVisible(false);
        }
        if (code == KeyEvent.KEYCODE_BUTTON_MODE || code == KeyEvent.KEYCODE_BUTTON_THUMBR || code == KeyEvent.KEYCODE_TAB) {
            if (down && event.getRepeatCount() == 0) setActive(active ^ 1);
            return true;
        }
        int bit;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: bit = UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: bit = DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: bit = LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: bit = RIGHT; break;
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_X: bit = A; break;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_Z: bit = B; break;
            case KeyEvent.KEYCODE_BUTTON_X: if (!dsSession) return false; bit = KEY_X; break;
            case KeyEvent.KEYCODE_BUTTON_Y: if (!dsSession) return false; bit = KEY_Y; break;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: bit = START; break;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SHIFT_RIGHT: bit = SELECT; break;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_Q: bit = L; break;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_W: bit = KEY_R; break;
            default: return false;
        }
        if (down) buttonKeys |= bit;
        else buttonKeys &= ~bit;
        sendKeys();
        return true;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return gameMotion(event) || super.dispatchGenericMotionEvent(event);
    }

    boolean gameMotion(MotionEvent event) {
        if (session == 0 || !event.isFromSource(InputDevice.SOURCE_JOYSTICK)
                    || event.getActionMasked() != MotionEvent.ACTION_MOVE) return false;
        float x = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float y = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (x == 0 && y == 0) {
            x = event.getAxisValue(MotionEvent.AXIS_X);
            y = event.getAxisValue(MotionEvent.AXIS_Y);
        }
        int directions = (x < -.5 ? LEFT : x > .5 ? RIGHT : 0) | (y < -.5 ? UP : y > .5 ? DOWN : 0);
        InputDevice device = event.getDevice();
        if ((directions & ~hatKeys) != 0 && device != null && !device.isVirtual()) setPadVisible(false);
        hatKeys = directions;
        sendKeys();
        return true;
    }

    private boolean isMuted(int side) {
        return (mutedScreens & (1 << side)) != 0;
    }

    private void toggleMute(int side) {
        if (session == 0) return;
        mutedScreens ^= 1 << side;
        preferences.edit().putInt("mutedScreens", mutedScreens).apply();
        updateScreenLabels(gameFrames[side], side);
        if (secondGame != null && side == secondSide) updateScreenLabels(secondGame, side);
        updateAudioSide();
    }

    private int audibleSide() {
        if (!isMuted(active)) return active;
        int other = active ^ 1;
        return isMuted(other) ? -1 : other;
    }

    private void updateAudioSide() {
        int next = audibleSide();
        if (next == audioSide) return;
        audioSide = next;
        audioOffset = audioCount = 0;
        if (sound == null) return;

        try {
            sound.pause();
            sound.flush();
            if (next >= 0) {
                // Drop PCM queued while this screen was inaudible.
                readAudio(next);
                readAudio(next);
                sound.play();
            }
        } catch (IllegalStateException e) {
            closeAudio();
        }
    }

    private int readAudio(int side) {
        return dsSession ? DsEmulator.audio(session, side, pcm) : Emulator.audio(session, side, pcm);
    }

    private void openAudio() {
        if (sound != null) return;
        try {
            AudioFormat format = new AudioFormat.Builder().setSampleRate(44100)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build();
            int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            sound = new AudioTrack.Builder().setAudioFormat(format)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min, 12000)).build();
            audioSide = audibleSide();
            if (audioSide >= 0) sound.play();
        } catch (IllegalArgumentException | IllegalStateException e) {
            closeAudio();
        }
    }

    private void closeAudio() {
        if (sound != null) {
            sound.release();
            sound = null;
        }
        audioSide = -1;
        audioOffset = audioCount = 0;
    }

    private void drawFrame() {
        if (!visible || session == 0) return;
        for (int side = 0; side < 2; ++side) {
            (secondGame != null && side == secondSide ? secondGame : gameFrames[side]).display(session);
        }
        if (sound != null && audioSide >= 0) {
            if (audioOffset == audioCount) {
                audioOffset = 0;
                audioCount = readAudio(audioSide);
            }
            if (audioCount > audioOffset) {
                int sent = sound.write(pcm, audioOffset, audioCount - audioOffset, AudioTrack.WRITE_NON_BLOCKING);
                if (sent < 0) closeAudio();
                else audioOffset += sent;
            }
        }
        root.postOnAnimation(drawFrame);
    }

    private int ownDisplay() {
        return getWindowManager().getDefaultDisplay().getDisplayId();
    }

    private Display findSecondary() {
        for (Display display : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (display.getDisplayId() != ownDisplay() && display.getState() == Display.STATE_ON) return display;
        }
        for (Display display : displays.getDisplays()) {
            if (display.getDisplayId() != ownDisplay() && display.getState() == Display.STATE_ON
                    && (display.getFlags() & Display.FLAG_PRIVATE) == 0) return display;
        }
        return null;
    }

    private void toggleSecondScreen() {
        useSecondScreen = secondGame == null;
        declinedDisplay = Display.INVALID_DISPLAY;
        preferences.edit().putBoolean("secondScreen", useSecondScreen).apply();
        refreshSecondScreen();
    }

    private void refreshSecondScreen() {
        if (!visible || isFinishing() || isDestroyed()) return;
        boolean wantSecond = session == 0 ? homeMode == HOME_DUAL : useSecondScreen;
        Display display = wantSecond ? findSecondary() : null;
        int target = display == null ? Display.INVALID_DISPLAY : display.getDisplayId();
        if (requestedDisplay != target) closeSecondScreen();
        if (display != null && target != declinedDisplay && requestedDisplay == Display.INVALID_DISPLAY) {
            requestedDisplay = target;
            secondSide = target == Display.DEFAULT_DISPLAY ? 0 : 1;
            if ((display.getFlags() & Display.FLAG_PRESENTATION) != 0 && showPresentation(display)) {
                refreshDisplayLayout();
                return;
            }
            try {
                Intent intent = new Intent(this, SecondScreenActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ActivityOptions options = ActivityOptions.makeBasic().setLaunchDisplayId(target);
                startActivity(intent, options.toBundle());
                handler.postDelayed(secondScreenTimeout, 2000);
            } catch (RuntimeException e) {
                secondScreenFailed();
            }
        }
        refreshDisplayLayout();
    }

    private void refreshDisplayLayout() {
        if (session == 0) {
            syncHomePlayers();
        } else {
            applyArrangement();
        }
    }

    private boolean showPresentation(Display display) {
        Presentation window = new Presentation(this, display);
        View content = secondaryView(window.getContext());
        window.setContentView(content, new FrameLayout.LayoutParams(-1, -1));
        window.setOnKeyListener((dialog, key, event) -> key != KeyEvent.KEYCODE_BACK && gameKey(event));
        window.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideBars(window.getWindow());
        try {
            window.show();
            window.getWindow().setLayout(-1, -1);
        } catch (RuntimeException e) {
            return false;
        }
        presentation = window;
        setSecondaryContent(content);
        window.setOnDismissListener(dialog -> {
            if (window != presentation) return;
            presentation = null;
            secondGame = null;
            secondHome = null;
            declinedDisplay = requestedDisplay;
            requestedDisplay = Display.INVALID_DISPLAY;
            refreshDisplayLayout();
        });
        return true;
    }

    private GameScreen createGameScreen(android.content.Context context, int side) {
        GameScreen screen = new GameScreen(context, side, dsSession,
                () -> setActive(side), () -> toggleMute(side), () -> swapDsScreens(side));
        updateScreenLabels(screen, side);
        return screen;
    }

    private void updateScreenLabels(GameScreen screen, int side) {
        screen.setGameDescription(copy(R.string.screen_side, side + 1));
        boolean muted = isMuted(side);
        screen.setMuted(muted, copy(muted ? R.string.unmute_screen : R.string.mute_screen, side + 1));
        boolean largeTouch = dsTouchLarge[side];
        screen.setTouchLarge(largeTouch, copy(largeTouch ? R.string.enlarge_ds_top : R.string.enlarge_ds_touch));
    }

    private void swapDsScreens(int side) {
        dsTouchLarge[side] = !dsTouchLarge[side];
        updateScreenLabels(gameFrames[side], side);
        if (secondGame != null && side == secondSide) updateScreenLabels(secondGame, side);
    }

    View secondaryView(android.content.Context context) {
        return session == 0 ? new FrameLayout(context) : createGameScreen(context, secondSide);
    }

    private void setSecondaryContent(View content) {
        if (content instanceof GameScreen) secondGame = (GameScreen) content;
        else secondHome = (FrameLayout) content;
    }

    boolean acceptsSecondScreen(int id) {
        return requestedDisplay != Display.INVALID_DISPLAY && id == requestedDisplay
                && secondGame == null && secondHome == null;
    }

    void secondOpened(SecondScreenActivity activity, View content) {
        handler.removeCallbacks(secondScreenTimeout);
        secondActivity = activity;
        setSecondaryContent(content);
        refreshDisplayLayout();
    }

    void secondClosed(SecondScreenActivity activity) {
        if (activity != secondActivity) return;
        declinedDisplay = requestedDisplay;
        secondActivity = null;
        secondGame = null;
        secondHome = null;
        requestedDisplay = Display.INVALID_DISPLAY;
        refreshDisplayLayout();
    }

    private void secondScreenFailed() {
        declinedDisplay = requestedDisplay;
        closeSecondScreen();
        refreshDisplayLayout();
        if (visible) notice(copy(R.string.secondary_error));
    }

    private void closeSecondScreen() {
        handler.removeCallbacks(secondScreenTimeout);
        requestedDisplay = Display.INVALID_DISPLAY;
        secondGame = null;
        secondHome = null;
        Presentation previous = presentation;
        presentation = null;
        if (previous != null) previous.dismiss();
        SecondScreenActivity activity = secondActivity;
        secondActivity = null;
        if (activity != null) activity.finish();
    }

    @Override public void onDisplayAdded(int id) { refreshSecondScreen(); }
    @Override public void onDisplayChanged(int id) { refreshSecondScreen(); }
    @Override public void onDisplayRemoved(int id) {
        if (declinedDisplay == id) declinedDisplay = Display.INVALID_DISPLAY;
        refreshSecondScreen();
    }

    private void notice(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView action(String text, Runnable command) {
        return action(this, text, command);
    }

    private TextView action(android.content.Context context, String text, Runnable command) {
        TextView view = label(context, text, 14, INK);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setMaxLines(2);
        view.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
        styleButton(view, PAPER, LCD, EDGE, SHADOW, INK);
        view.setOnClickListener(v -> command.run());
        view.setFocusable(true);
        return view;
    }

    private TextView label(String text, int size, int color) {
        return label(this, text, size, color);
    }

    private TextView label(android.content.Context context, String text, int size, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(true);
        return view;
    }

    private void styleButton(TextView view, int fill, int pressed, int edge, int shadow, int text) {
        view.setBackground(button(fill, pressed, edge, shadow, dp(2)));
        view.setTextColor(text);
    }

    private void addWeighted(LinearLayout layout, View view, int height) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(height), 1f);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        layout.addView(view, params);
    }

    private void space(LinearLayout layout, int height) {
        layout.addView(new View(this), new LinearLayout.LayoutParams(1, dp(height)));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
