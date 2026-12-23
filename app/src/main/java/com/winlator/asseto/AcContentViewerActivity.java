package com.winlator.asseto;

import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class AcContentViewerActivity extends AppCompatActivity {
    public static final String EXTRA_AC_ROOT = "ac_root";
    private static final long HEAVY_BYTES = 120L * 1024L * 1024L;
    private static final Pattern VERSION_HIGH = Pattern.compile("(?m)^VERSION\\s*=\\s*[3-9]\\d*");

    private File contentRoot;
    private File currentDir;
    private TextView pathView;
    private ListView listView;
    private final List<File> entries = new ArrayList<>();
    private final List<String> titles = new ArrayList<>();
    private final List<String> subtitles = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String rootPath = getIntent().getStringExtra(EXTRA_AC_ROOT);
        if (rootPath == null || rootPath.trim().isEmpty()) {
            finish();
            return;
        }
        contentRoot = new File(rootPath.trim(), "content");
        if (!contentRoot.isDirectory()) {
            Toast.makeText(this, "Pasta content/ não encontrada.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        currentDir = contentRoot;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B0D12"));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.parseColor("#141822"));
        int pad = (int) (8 * getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad, pad, pad);

        Button upBtn = makeBarButton("‹");
        Button carsBtn = makeTabButton("Carros");
        Button tracksBtn = makeTabButton("Pistas");
        Button closeBtn = makeBarButton("✕");

        bar.addView(upBtn);
        bar.addView(carsBtn);
        bar.addView(tracksBtn);
        bar.addView(closeBtn);

        pathView = new TextView(this);
        pathView.setTextColor(Color.parseColor("#B0B7C6"));
        pathView.setTextSize(12);
        pathView.setPadding(pad * 2, pad, pad * 2, pad);
        pathView.setBackgroundColor(Color.parseColor("#0F131B"));

        listView = new ListView(this);
        listView.setDividerHeight(1);
        listView.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(bar);
        root.addView(pathView);
        root.addView(listView);
        setContentView(root);

        upBtn.setOnClickListener(v -> goUp());
        carsBtn.setOnClickListener(v -> {
            File cars = new File(contentRoot, "cars");
            if (cars.isDirectory()) loadDir(cars);
        });
        tracksBtn.setOnClickListener(v -> {
            File tracks = new File(contentRoot, "tracks");
            if (tracks.isDirectory()) loadDir(tracks);
        });
        closeBtn.setOnClickListener(v -> finish());

        listView.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < 0 || pos >= entries.size()) return;
            File f = entries.get(pos);
            if (isCarModDir(f) || isTrackModDir(f)) {
                showModActions(f, isCarModDir(f));
            } else if (f.isDirectory()) {
                loadDir(f);
            } else {
                Toast.makeText(this, f.getName() + " (" + formatSize(f.length()) + ")", Toast.LENGTH_SHORT).show();
            }
        });

        File cars = new File(contentRoot, "cars");
        loadDir(cars.isDirectory() ? cars : contentRoot);
    }

    private Button makeBarButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#E10600"));
        int w = (int) (40 * getResources().getDisplayMetrics().density);
        int h = (int) (36 * getResources().getDisplayMetrics().density);
        int m = (int) (4 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(m, 0, m, 0);
        b.setLayoutParams(lp);
        b.setPadding(0, 0, 0, 0);
        return b;
    }

    private Button makeTabButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#1D2330"));
        int h = (int) (36 * getResources().getDisplayMetrics().density);
        int m = (int) (4 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, h, 1f);
        lp.setMargins(m, 0, m, 0);
        b.setLayoutParams(lp);
        b.setPadding(0, 0, 0, 0);
        return b;
    }

    private boolean isInsideContent(File f) {
        try {
            String rootCan = contentRoot.getCanonicalPath();
            String fCan = f.getCanonicalPath();
            return fCan.equals(rootCan) || fCan.startsWith(rootCan + File.separator);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isCarModDir(File f) {
        return f.isDirectory() && f.getParentFile() != null
            && f.getParentFile().getName().equalsIgnoreCase("cars")
            && currentDir.getName().equalsIgnoreCase("cars");
    }

    private boolean isTrackModDir(File f) {
        return f.isDirectory() && f.getParentFile() != null
            && f.getParentFile().getName().equalsIgnoreCase("tracks")
            && currentDir.getName().equalsIgnoreCase("tracks");
    }

    private void goUp() {
        try {
            if (currentDir.getCanonicalPath().equals(contentRoot.getCanonicalPath())) {
                finish();
                return;
            }
            File parent = currentDir.getParentFile();
            if (parent != null && isInsideContent(parent)) {
                loadDir(parent);
            } else {
                loadDir(contentRoot);
            }
        } catch (Exception e) {
            finish();
        }
    }

    private void loadDir(File dir) {
        if (!isInsideContent(dir)) return;
        currentDir = dir;
        String rel;
        try {
            String r = contentRoot.getCanonicalPath();
            String c = dir.getCanonicalPath();
            rel = c.equals(r) ? "content/" : "content" + c.substring(r.length());
        } catch (Exception e) {
            rel = "content/";
        }
        pathView.setText("Pasta travada: " + rel);

        entries.clear();
        titles.clear();
        subtitles.clear();

        File[] files = dir.listFiles();
        if (files != null) {
            Arrays.sort(files, (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? -1 : 1) : a.getName().toLowerCase(Locale.ROOT).compareTo(b.getName().toLowerCase(Locale.ROOT)));
            for (File f : files) {
                entries.add(f);
                if (f.isDirectory()) {
                    titles.add("📁 " + f.getName());
                    if (isCarModDir(f)) {
                        subtitles.add(buildCarBadge(f));
                    } else if (isTrackModDir(f)) {
                        long sz = dirSize(f);
                        subtitles.add(formatSize(sz) + (sz > HEAVY_BYTES * 2 ? "  [PESADO]" : ""));
                    } else {
                        subtitles.add("Pasta");
                    }
                } else {
                    titles.add(f.getName());
                    subtitles.add(formatSize(f.length()));
                }
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_2, android.R.id.text1, titles) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView t1 = v.findViewById(android.R.id.text1);
                TextView t2 = v.findViewById(android.R.id.text2);
                String sub = subtitles.get(position);
                t1.setText(titles.get(position));
                t1.setTextColor(Color.WHITE);
                t1.setTextSize(14);
                t2.setText(sub);
                t2.setTextSize(12);
                if (sub.contains("[PESADO]") || sub.contains("[SEM SOM]") || sub.contains("[VER>=3]")) {
                    t2.setTextColor(Color.parseColor("#FF5252"));
                } else if (sub.contains("[CSP]")) {
                    t2.setTextColor(Color.parseColor("#FFD54F"));
                } else {
                    t2.setTextColor(Color.parseColor("#9BA3B5"));
                }
                v.setBackgroundColor(Color.parseColor("#0B0D12"));
                return v;
            }
        };
        listView.setAdapter(adapter);
    }

    private String buildCarBadge(File carDir) {
        long sz = dirSize(carDir);
        StringBuilder sb = new StringBuilder(formatSize(sz));
        if (sz > HEAVY_BYTES) sb.append("  [PESADO]");

        File sfxDir = new File(carDir, "sfx");
        boolean hasBank = false;
        if (sfxDir.isDirectory()) {
            File[] sf = sfxDir.listFiles();
            if (sf != null) {
                for (File x : sf) {
                    if (x.isFile() && x.getName().toLowerCase(Locale.ROOT).endsWith(".bank")) {
                        hasBank = true;
                        break;
                    }
                }
            }
        }
        if (!hasBank) sb.append("  [SEM SOM]");

        File carIni = new File(carDir, "data/car.ini");
        if (carIni.isFile() && carIni.length() < 200_000) {
            try {
                byte[] buf = new byte[(int) carIni.length()];
                try (FileInputStream fis = new FileInputStream(carIni)) {
                    int n = fis.read(buf);
                    if (n > 0) {
                        String text = new String(buf, 0, n, StandardCharsets.UTF_8);
                        if (VERSION_HIGH.matcher(text).find()) sb.append("  [VER>=3]");
                    }
                }
            } catch (Exception ignored) {}
        }

        if (new File(carDir, "extension").isDirectory()) sb.append("  [CSP]");
        return sb.toString();
    }

    private void showModActions(File modDir, boolean isCar) {
        String[] actions = isCar
            ? new String[]{"Abrir pasta", "Aplicar AutoFix", "Restaurar backups (.bak)", "Excluir mod"}
            : new String[]{"Abrir pasta", "Excluir mod"};

        new AlertDialog.Builder(this)
            .setTitle(modDir.getName())
            .setItems(actions, (d, which) -> {
                if (which == 0) {
                    loadDir(modDir);
                } else if (isCar && which == 1) {
                    AcAutoFixer.FixReport r = AcAutoFixer.fixCar(modDir);
                    Toast.makeText(this, r.hasChangesOrWarnings() ? r.summary() : "Nada para corrigir.", Toast.LENGTH_LONG).show();
                    loadDir(currentDir);
                } else if (isCar && which == 2) {
                    AcAutoFixer.FixReport r = AcAutoFixer.restoreCar(modDir);
                    Toast.makeText(this, r.hasChangesOrWarnings() ? r.summary() : "Nenhum backup (.bak) encontrado.", Toast.LENGTH_LONG).show();
                    loadDir(currentDir);
                } else {
                    new AlertDialog.Builder(this)
                        .setTitle("Excluir " + modDir.getName() + "?")
                        .setMessage("Isso remove a pasta permanentemente de content/.")
                        .setPositiveButton("Excluir", (d2, w2) -> {
                            deleteRecursive(modDir);
                            setResult(RESULT_OK);
                            Toast.makeText(this, "Mod removido.", Toast.LENGTH_SHORT).show();
                            loadDir(currentDir);
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
                }
            })
            .show();
    }

    private long dirSize(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long total = 0;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) total += dirSize(c);
        }
        return total;
    }

    private void deleteRecursive(File f) {
        if (f == null || !f.exists() || !isInsideContent(f)) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursive(c);
        }
        f.delete();
    }

    private String formatSize(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        if (bytes >= 1024L) {
            return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        }
        return bytes + " B";
    }

    @Override
    public void onBackPressed() {
        goUp();
    }
}
