package com.brailin.compartirapps;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Mi Compartidor de Apps — app original de Brailin, sin anuncios y sin
 * permiso de internet. Funciones (inspiradas en las apps clasicas de
 * compartir APK, sin copiar codigo ni marca de ninguna):
 *  - Lista y busca las aplicaciones instaladas (icono, version, tamano)
 *  - Comparte el APK de una o varias apps (Bluetooth, WhatsApp, Drive...)
 *  - Comparte el enlace de Play Store de una app
 *  - Guarda una copia del APK en Descargas
 *  - Abre o desinstala una app
 */
public class MainActivity extends Activity {

    static class AppItem {
        String label;
        String packageName;
        String versionName;
        long sizeBytes;
        boolean system;
        String sourceDir;
        String[] splitDirs;
        Drawable icon;
    }

    private final List<AppItem> all = new ArrayList<AppItem>();
    private final List<AppItem> visible = new ArrayList<AppItem>();
    private final Set<String> selected = new HashSet<String>();

    private AppAdapter adapter;
    private EditText searchBox;
    private CheckBox showSystem;
    private TextView countView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        searchBox = (EditText) findViewById(R.id.search);
        showSystem = (CheckBox) findViewById(R.id.show_system);
        countView = (TextView) findViewById(R.id.count);
        ListView list = (ListView) findViewById(R.id.list);
        Button shareSel = (Button) findViewById(R.id.share_selected);

        adapter = new AppAdapter();
        list.setAdapter(adapter);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                showActions(visible.get(position));
            }
        });

        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        showSystem.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) { applyFilter(); }
        });
        shareSel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareSelected(); }
        });

        loadApps();
    }

    // ---------- Carga y filtrado ----------

    private void loadApps() {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Cargando tus apps…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                final List<AppItem> loaded = new ArrayList<AppItem>();
                PackageManager pm = getPackageManager();
                // v1.1: sin QUERY_ALL_PACKAGES (ese permiso hacia que Play
                // Protect marcara la app como danina). Se listan las apps
                // que se pueden abrir, visibles gracias al <queries> del
                // manifiesto; una misma app puede tener varias actividades
                // de inicio, por eso se deduplica por paquete.
                Intent launcherIntent = new Intent(Intent.ACTION_MAIN, null);
                launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> launchables = pm.queryIntentActivities(launcherIntent, 0);
                Set<String> seen = new HashSet<String>();
                for (ResolveInfo ri : launchables) {
                    try {
                        String pkg = ri.activityInfo.packageName;
                        if (pkg == null || !seen.add(pkg)) continue;
                        PackageInfo pi = pm.getPackageInfo(pkg, 0);
                        ApplicationInfo ai = pi.applicationInfo;
                        if (ai == null) continue;
                        AppItem it = new AppItem();
                        CharSequence lbl = ai.loadLabel(pm);
                        it.label = lbl != null ? lbl.toString() : pi.packageName;
                        it.packageName = pi.packageName;
                        it.versionName = pi.versionName != null ? pi.versionName : "";
                        it.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                        it.sourceDir = ai.publicSourceDir != null ? ai.publicSourceDir : ai.sourceDir;
                        it.splitDirs = ai.splitPublicSourceDirs;
                        it.sizeBytes = it.sourceDir != null ? new File(it.sourceDir).length() : 0;
                        if (it.splitDirs != null) {
                            for (String s : it.splitDirs) it.sizeBytes += new File(s).length();
                        }
                        try { it.icon = ai.loadIcon(pm); } catch (Exception ignored) {}
                        loaded.add(it);
                    } catch (Exception ignored) {}
                }
                Collections.sort(loaded, new Comparator<AppItem>() {
                    @Override public int compare(AppItem a, AppItem b) {
                        return a.label.compareToIgnoreCase(b.label);
                    }
                });
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        all.clear();
                        all.addAll(loaded);
                        pd.dismiss();
                        applyFilter();
                    }
                });
            }
        }).start();
    }

    private void applyFilter() {
        String q = searchBox.getText() != null ? searchBox.getText().toString().trim().toLowerCase() : "";
        boolean sys = showSystem.isChecked();
        visible.clear();
        for (AppItem it : all) {
            if (it.system && !sys) continue;
            if (q.length() > 0 && !it.label.toLowerCase().contains(q)
                    && !it.packageName.toLowerCase().contains(q)) continue;
            visible.add(it);
        }
        countView.setText(visible.size() + " apps · Toca una app para compartirla · Marca la casilla para elegir varias");
        adapter.notifyDataSetChanged();
    }

    static String formatSize(long bytes) {
        if (bytes <= 0) return "";
        double mb = bytes / 1048576.0;
        if (mb >= 1024) return String.format("%.2f GB", mb / 1024.0);
        if (mb >= 1) return String.format("%.1f MB", mb);
        return String.format("%.0f KB", bytes / 1024.0);
    }

    static String safeFileName(AppItem it) {
        String base = it.label.replaceAll("[^A-Za-z0-9._-]+", "_");
        if (base.length() == 0) base = it.packageName;
        String v = it.versionName != null && it.versionName.length() > 0
                ? "_" + it.versionName.replaceAll("[^A-Za-z0-9._-]+", "_") : "";
        return base + v + ".apk";
    }

    // ---------- Acciones por app ----------

    private void showActions(final AppItem it) {
        String[] options = new String[]{
                "Compartir el APK",
                "Compartir enlace de la tienda",
                "Guardar copia en Descargas",
                "Abrir la app",
                "Copiar el nombre del paquete",
                "Desinstalar"
        };
        new AlertDialog.Builder(this)
                .setTitle(it.label)
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        switch (which) {
                            case 0: shareApks(Collections.singletonList(it)); break;
                            case 1: shareLink(it); break;
                            case 2: backupToDownloads(it); break;
                            case 3: openApp(it); break;
                            case 4:
                                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("paquete", it.packageName));
                                Toast.makeText(MainActivity.this, "Copiado: " + it.packageName, Toast.LENGTH_SHORT).show();
                                break;
                            case 5:
                                try {
                                    startActivity(new Intent(Intent.ACTION_DELETE,
                                            Uri.parse("package:" + it.packageName)));
                                } catch (Exception e) {
                                    Toast.makeText(MainActivity.this, "No se pudo desinstalar", Toast.LENGTH_SHORT).show();
                                }
                                break;
                        }
                    }
                })
                .show();
        if (it.splitDirs != null && it.splitDirs.length > 0) {
            Toast.makeText(this, "Nota: esta app usa APK divididos; al compartir va el APK base.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void shareLink(AppItem it) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, it.label + "\nhttps://play.google.com/store/apps/details?id=" + it.packageName);
        startActivity(Intent.createChooser(i, "Compartir enlace"));
    }

    private void openApp(AppItem it) {
        Intent i = getPackageManager().getLaunchIntentForPackage(it.packageName);
        if (i == null) {
            Toast.makeText(this, "Esta app no se puede abrir directamente", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(i);
    }

    // ---------- Compartir APK(s) ----------

    private File copyToShared(AppItem it) throws Exception {
        File dir = ShareProvider.sharedDir(getCacheDir());
        File out = new File(dir, safeFileName(it));
        copyFile(new File(it.sourceDir), out);
        return out;
    }

    private static void copyFile(File src, File dst) throws Exception {
        InputStream in = new FileInputStream(src);
        OutputStream out = new FileOutputStream(dst);
        try {
            byte[] buf = new byte[262144];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
            try { out.close(); } catch (Exception ignored) {}
        }
    }

    private void shareSelected() {
        List<AppItem> items = new ArrayList<AppItem>();
        for (AppItem it : all) if (selected.contains(it.packageName)) items.add(it);
        if (items.isEmpty()) {
            Toast.makeText(this, "Marca la casilla de una o varias apps primero", Toast.LENGTH_SHORT).show();
            return;
        }
        shareApks(items);
    }

    private void shareApks(final List<AppItem> items) {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Preparando el APK…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final ArrayList<Uri> uris = new ArrayList<Uri>();
                    for (AppItem it : items) {
                        File f = copyToShared(it);
                        uris.add(ShareProvider.uriFor(f));
                    }
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            pd.dismiss();
                            Intent i;
                            if (uris.size() == 1) {
                                i = new Intent(Intent.ACTION_SEND);
                                i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
                            } else {
                                i = new Intent(Intent.ACTION_SEND_MULTIPLE);
                                i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
                            }
                            i.setType("application/vnd.android.package-archive");
                            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(Intent.createChooser(i, "Compartir APK por…"));
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            pd.dismiss();
                            Toast.makeText(MainActivity.this, "No se pudo preparar el APK", Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    // ---------- Copia en Descargas ----------

    private void backupToDownloads(final AppItem it) {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Guardando copia…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String name = safeFileName(it);
                    File src = new File(it.sourceDir);
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentResolver cr = getContentResolver();
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                        cv.put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive");
                        cv.put(MediaStore.Downloads.RELATIVE_PATH,
                                Environment.DIRECTORY_DOWNLOADS + "/MiCompartidorDeApps");
                        cv.put(MediaStore.Downloads.IS_PENDING, 1);
                        Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (uri == null) throw new Exception("sin uri");
                        OutputStream out = cr.openOutputStream(uri);
                        InputStream in = new FileInputStream(src);
                        try {
                            byte[] buf = new byte[262144];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        } finally {
                            try { in.close(); } catch (Exception ignored) {}
                            if (out != null) try { out.close(); } catch (Exception ignored) {}
                        }
                        ContentValues done = new ContentValues();
                        done.put(MediaStore.Downloads.IS_PENDING, 0);
                        cr.update(uri, done, null, null);
                    } else {
                        File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "MiCompartidorDeApps");
                        if (!dir.exists()) dir.mkdirs();
                        copyFile(src, new File(dir, name));
                    }
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            pd.dismiss();
                            Toast.makeText(MainActivity.this,
                                    "Copia guardada en Descargas/MiCompartidorDeApps", Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            pd.dismiss();
                            Toast.makeText(MainActivity.this, "No se pudo guardar la copia", Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    // ---------- Adaptador ----------

    class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return visible.size(); }
        @Override public Object getItem(int position) { return visible.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_app, parent, false);
            }
            final AppItem it = visible.get(position);
            ImageView icon = (ImageView) v.findViewById(R.id.icon);
            TextView name = (TextView) v.findViewById(R.id.name);
            TextView detail = (TextView) v.findViewById(R.id.detail);
            CheckBox box = (CheckBox) v.findViewById(R.id.select);

            if (it.icon != null) icon.setImageDrawable(it.icon);
            name.setText(it.label);
            String d = it.packageName;
            if (it.versionName.length() > 0) d += " · v" + it.versionName;
            String size = formatSize(it.sizeBytes);
            if (size.length() > 0) d += " · " + size;
            if (it.system) d += " · sistema";
            detail.setText(d);

            box.setOnCheckedChangeListener(null);
            box.setChecked(selected.contains(it.packageName));
            box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                    if (checked) selected.add(it.packageName); else selected.remove(it.packageName);
                }
            });
            return v;
        }
    }
}
