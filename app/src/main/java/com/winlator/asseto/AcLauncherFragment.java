package com.winlator.asseto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.provider.DocumentsContract;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.winlator.MainActivity;
import com.winlator.R;
import com.winlator.XServerDisplayActivity;
import com.winlator.container.Container;
import com.winlator.xenvironment.RootFS;
import com.winlator.core.FileUtils;
import com.winlator.container.ContainerManager;

import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class AcLauncherFragment extends Fragment {
    private static final String PREF_AC_ROOT = "asseto_ac_root_path";
    private static final int REQ_PICK_FOLDER = 9101;
    private static final int REQ_PICK_LOG = 9102;
    private static final int REQ_PICK_MOD = 9103;
    private static final int REQ_BROWSE_MODS = 9104;

    private EditText rootInput;
    private TextView statusText;
    private Spinner carSpinner;
    private Spinner trackSpinner;
    private Spinner layoutSpinner;

    private List<AcContentScanner.CarInfo> cars = new ArrayList<>();
    private List<AcContentScanner.TrackInfo> tracks = new ArrayList<>();
    private SharedPreferences prefs;
    private boolean creatingContainer = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.ac_launcher_fragment, container, false);
        prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());

        rootInput = view.findViewById(R.id.AcRootPathInput);
        statusText = view.findViewById(R.id.AcStatusText);
        carSpinner = view.findViewById(R.id.AcCarSpinner);
        trackSpinner = view.findViewById(R.id.AcTrackSpinner);
        layoutSpinner = view.findViewById(R.id.AcLayoutSpinner);

        Button scanBtn = view.findViewById(R.id.AcScanButton);
        Button raceBtn = view.findViewById(R.id.AcRaceButton);
        Button configBtn = view.findViewById(R.id.AcConfigButton);
        Button controlsBtn = view.findViewById(R.id.AcControlsButton);
        Button logBtn = view.findViewById(R.id.AcLogButton);

        scanBtn.setText("Escolher");

        String savedPath = prefs.getString(PREF_AC_ROOT, "");
        if (savedPath.startsWith("/storage/raw/")) {
            savedPath = savedPath.substring("/storage/raw/".length()).replace("//", "/");
            prefs.edit().putString(PREF_AC_ROOT, savedPath).apply();
        }
        rootInput.setText(savedPath);

        scanBtn.setOnClickListener(v -> openFolderPicker());
        raceBtn.setOnClickListener(v -> launchRace());
        logBtn.setOnClickListener(v -> openLogPicker());
        Button installModBtn = view.findViewById(R.id.AcInstallModButton);
        Button browseModsBtn = view.findViewById(R.id.AcBrowseModsButton);
        Button manageModsBtn = view.findViewById(R.id.AcManageModsButton);
        Button autoFixBtn = view.findViewById(R.id.AcAutoFixButton);
        if (installModBtn != null) installModBtn.setOnClickListener(v -> openModPicker());
        if (browseModsBtn != null) browseModsBtn.setOnClickListener(v -> openModBrowser());
        if (manageModsBtn != null) manageModsBtn.setOnClickListener(v -> openContentViewer());
        if (autoFixBtn != null) autoFixBtn.setOnClickListener(v -> showAutoFixDialog());
        Button presetsBtn = view.findViewById(R.id.AcPresetsButton);
        if (presetsBtn != null) presetsBtn.setOnClickListener(v -> showPresetsDialog());
        configBtn.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openWinlatorSection(R.id.menu_item_containers);
            }
        });
        controlsBtn.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openWinlatorSection(R.id.menu_item_input_controls);
            }
        });

        trackSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                updateLayouts(position);
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        ensureDefaultContainer(null);

        if (savedPath.isEmpty()) {
            promptGameFolder();
        } else {
            scanContent();
        }
        return view;
    }

    private void showPresetsDialog() {
        Container c = getDefaultContainer();
        if (c == null) {
            Toast.makeText(requireContext(), "Aguarde a criação do container primeiro.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = new String[] {
            "Vídeo: 854x480 (SD845 recomendado)",
            "Vídeo: 960x540 (Equilibrado)",
            "Vídeo: 1280x720 (HD)",
            "Controle: Teclado Setas",
            "Controle: Teclado WASD",
            "Controle: Xbox 360 Stick"
        };
        new AlertDialog.Builder(requireContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Presets (video.ini / controls.ini)")
            .setItems(options, (d, which) -> {
                try {
                    if (which == 0) AcPresets.writeVideoIni(c, 854, 480);
                    else if (which == 1) AcPresets.writeVideoIni(c, 960, 540);
                    else if (which == 2) AcPresets.writeVideoIni(c, 1280, 720);
                    else if (which == 3) AcPresets.writeControlsIni(c, "arrows");
                    else if (which == 4) AcPresets.writeControlsIni(c, "wasd");
                    else if (which == 5) AcPresets.writeControlsIni(c, "xbox");
                    Toast.makeText(requireContext(), "Preset aplicado no container!", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(requireContext(), "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            })
            .show();
    }

    private void openFolderPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_PICK_FOLDER);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getActivity() instanceof androidx.appcompat.app.AppCompatActivity) {
            androidx.appcompat.app.ActionBar ab = ((androidx.appcompat.app.AppCompatActivity) getActivity()).getSupportActionBar();
            if (ab != null) ab.setTitle("Assetto Android");
        }
    }

    private void showAutoFixDialog() {
        int carPos = carSpinner.getSelectedItemPosition();
        if (carPos < 0 || carPos >= cars.size()) {
            Toast.makeText(requireContext(), "Selecione um carro primeiro.", Toast.LENGTH_SHORT).show();
            return;
        }
        AcContentScanner.CarInfo car = cars.get(carPos);
        String[] options = new String[] {
            "Aplicar AutoFix em " + car.folder,
            "Restaurar backups (.bak) de " + car.folder
        };
        new AlertDialog.Builder(requireContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("AutoFix")
            .setItems(options, (d, which) -> {
                File carDir = new File(rootInput.getText().toString().trim(), "content/cars/" + car.folder);
                AcAutoFixer.FixReport report = (which == 0)
                    ? AcAutoFixer.fixCar(carDir)
                    : AcAutoFixer.restoreCar(carDir);
                String msg = report.hasChangesOrWarnings()
                    ? report.summary()
                    : (which == 0 ? "Nada para corrigir neste carro." : "Nenhum backup (.bak) encontrado.");
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
            })
            .show();
    }

    private void showDiagnosticsDialog() {
        String[] options = new String[] {
            "Analisar log.txt do Assetto Corsa",
            "AutoFix no carro selecionado",
            "Restaurar backups (.bak) do carro",
            "Instalar mod (.zip / .7z)",
            "Baixar mods (overtake.gg)",
            "Gerenciar mods (content/)"
        };
        new AlertDialog.Builder(requireContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Diagnóstico e AutoFix")
            .setItems(options, (d, which) -> {
                if (which == 0) {
                    openLogPicker();
                    return;
                }
                if (which == 3) {
                    openModPicker();
                    return;
                }
                if (which == 4) {
                    openModBrowser();
                    return;
                }
                if (which == 5) {
                    openContentViewer();
                    return;
                }
                int carPos = carSpinner.getSelectedItemPosition();
                if (carPos < 0 || carPos >= cars.size()) {
                    Toast.makeText(requireContext(), "Selecione um carro primeiro.", Toast.LENGTH_SHORT).show();
                    return;
                }
                AcContentScanner.CarInfo car = cars.get(carPos);
                File carDir = new File(rootInput.getText().toString().trim(), "content/cars/" + car.folder);
                AcAutoFixer.FixReport report = (which == 1)
                    ? AcAutoFixer.fixCar(carDir)
                    : AcAutoFixer.restoreCar(carDir);
                String msg = report.hasChangesOrWarnings()
                    ? report.summary()
                    : (which == 1 ? "Nada para corrigir neste carro." : "Nenhum backup (.bak) encontrado.");
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
            })
            .show();
    }

    private void openContentViewer() {
        String path = rootInput.getText().toString().trim();
        if (!new File(path, "content").isDirectory()) {
            Toast.makeText(requireContext(), "Selecione a pasta do Assetto Corsa primeiro.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(requireContext(), AcContentViewerActivity.class);
        intent.putExtra(AcContentViewerActivity.EXTRA_AC_ROOT, path);
        startActivityForResult(intent, REQ_BROWSE_MODS);
    }

    private void openModBrowser() {
        String path = rootInput.getText().toString().trim();
        if (!new File(path, "acs.exe").exists()) {
            Toast.makeText(requireContext(), "Selecione a pasta do Assetto Corsa primeiro.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(requireContext(), AcModBrowserActivity.class);
        intent.putExtra(AcModBrowserActivity.EXTRA_AC_ROOT, path);
        startActivityForResult(intent, REQ_BROWSE_MODS);
    }

    private void openModPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_PICK_MOD);
    }

    private void openLogPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_PICK_LOG);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BROWSE_MODS) { if (resultCode == Activity.RESULT_OK) scanContent(); return; }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == REQ_PICK_FOLDER) {
            try {
                requireContext().getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                );
            } catch (Exception ignored) {}
            String path = treeUriToPath(uri);
            if (!path.isEmpty()) {
                rootInput.setText(path);
                scanContent();
            } else {
                Toast.makeText(requireContext(), "Não foi possível resolver o caminho da pasta.", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_PICK_MOD) {
            String path = rootInput.getText().toString().trim();
            File acRoot = new File(path);
            if (!new File(acRoot, "acs.exe").exists()) {
                Toast.makeText(requireContext(), "Selecione a pasta do Assetto Corsa primeiro.", Toast.LENGTH_LONG).show();
                return;
            }
            statusText.setText("Instalando mod...");
            new Thread(() -> {
                String msg;
                boolean ok = false;
                try {
                    AcModInstaller.InstallResult res = AcModInstaller.installFromUri(requireContext(), uri, acRoot);
                    msg = res.message;
                    ok = res.filesExtracted > 0;
                } catch (Exception e) {
                    msg = "Erro ao instalar mod: " + e.getMessage();
                }
                final String finalMsg = msg;
                final boolean finalOk = ok;
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(), finalMsg, Toast.LENGTH_LONG).show();
                    if (finalOk) scanContent();
                    else statusText.setText(finalMsg);
                });
            }).start();
        } else if (requestCode == REQ_PICK_LOG) {
            String result;
            try (InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
                result = (in != null) ? AcLogAnalyzer.analyzeStream(in) : "Não foi possível abrir o arquivo.";
            } catch (Exception e) {
                result = "Erro ao abrir log: " + e.getMessage();
            }
            new AlertDialog.Builder(requireContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Diagnóstico do log.txt")
                .setMessage(result)
                .setPositiveButton("Fechar", null)
                .show();
        }
    }

    private String treeUriToPath(Uri uri) {
        try {
            String docId = DocumentsContract.getTreeDocumentId(uri);
            if (docId.startsWith("raw:")) {
                return docId.substring(4).replace("//", "/");
            }
            String[] split = docId.split(":", 2);
            if (split.length == 2 && "primary".equalsIgnoreCase(split[0])) {
                return "/storage/emulated/0/" + split[1];
            } else if (split.length == 1 && "primary".equalsIgnoreCase(split[0])) {
                return "/storage/emulated/0";
            } else if (split.length == 2) {
                return "/storage/" + split[0] + "/" + split[1];
            }
        } catch (Exception ignored) {}
        return "";
    }

    private void ensureDefaultContainer(@Nullable Runnable onReady) {
        if (!isAdded()) return;
        Container existing = getDefaultContainer();
        if (existing != null) {
            if (onReady != null) onReady.run();
            return;
        }
        File wineReadyMarker = new File(RootFS.find(requireContext()).getRootDir(), "opt/wine/lib/wine/x86_64-windows/kernel32.dll");
        if (!wineReadyMarker.exists()) {
            statusText.setText("Aguardando instalação dos arquivos do sistema...");
            return;
        }
        if (creatingContainer) return;
        creatingContainer = true;
        statusText.setText("Criando container Assetto Android (SD845)...");

        try {
            ContainerManager manager = new ContainerManager(requireContext());
            JSONObject data = new JSONObject();
            data.put("name", "Assetto Android");
            data.put("graphicsDriver", com.winlator.container.GraphicsDrivers.TURNIP + "," + com.winlator.container.GraphicsDrivers.DEFAULT_OPENGL_DRIVER);
            data.put("dxwrapper", "dxvk");
            manager.createContainerAsync(data, c -> {
                creatingContainer = false;
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (c != null) {
                        Toast.makeText(requireContext(), "Container pronto!", Toast.LENGTH_SHORT).show();
                        if (onReady != null) onReady.run();
                    } else {
                        statusText.setText("Aguardando instalação dos arquivos...");
                    }
                });
            });
        } catch (Exception e) {
            creatingContainer = false;
            statusText.setText("Aguardando instalação dos arquivos...");
        }
    }

    private void promptGameFolder() {
        new AlertDialog.Builder(requireContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Pasta do Assetto Corsa")
            .setMessage("Selecione no gerenciador de arquivos a pasta onde está o acs.exe:")
            .setPositiveButton("Escolher pasta", (d, w) -> openFolderPicker())
            .setNegativeButton("Depois", null)
            .show();
    }

    private void scanContent() {
        String path = rootInput.getText().toString().trim();
        prefs.edit().putString(PREF_AC_ROOT, path).apply();

        File root = new File(path);
        cars = AcContentScanner.scanCars(root);
        tracks = AcContentScanner.scanTracks(root);

        ArrayAdapter<AcContentScanner.CarInfo> carAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, cars);
        carSpinner.setAdapter(carAdapter);

        ArrayAdapter<AcContentScanner.TrackInfo> trackAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, tracks);
        trackSpinner.setAdapter(trackAdapter);

        updateLayouts(0);
        String exeOk = new File(root, "acs.exe").exists() ? "acs.exe OK" : "acs.exe não achado";
        statusText.setText(exeOk + " • " + cars.size() + " carros • " + tracks.size() + " pistas");
    }

    private void updateLayouts(int trackPos) {
        List<String> layouts = new ArrayList<>();
        if (trackPos >= 0 && trackPos < tracks.size()) {
            for (String l : tracks.get(trackPos).layouts) {
                layouts.add(l.isEmpty() ? "(padrão)" : l);
            }
        }
        ArrayAdapter<String> layoutAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, layouts);
        layoutSpinner.setAdapter(layoutAdapter);
    }

    private Container getDefaultContainer() {
        ContainerManager manager = new ContainerManager(requireContext());
        ArrayList<Container> list = manager.getContainers();
        return list.isEmpty() ? null : list.get(0);
    }

    private void launchRace() {
        Container c = getDefaultContainer();
        if (c == null) {
            Toast.makeText(requireContext(), "Criando container automaticamente...", Toast.LENGTH_SHORT).show();
            ensureDefaultContainer(this::launchRace);
            return;
        }

        String path = rootInput.getText().toString().trim();
        File acsExe = new File(path, "acs.exe");
        if (!acsExe.exists()) {
            Toast.makeText(requireContext(), "acs.exe não encontrado nessa pasta. Selecione a pasta do jogo.", Toast.LENGTH_LONG).show();
            openFolderPicker();
            return;
        }

        int carPos = carSpinner.getSelectedItemPosition();
        int trackPos = trackSpinner.getSelectedItemPosition();
        int layoutPos = layoutSpinner.getSelectedItemPosition();

        if (carPos >= 0 && carPos < cars.size() && trackPos >= 0 && trackPos < tracks.size()) {
            AcContentScanner.CarInfo car = cars.get(carPos);
            AcContentScanner.TrackInfo track = tracks.get(trackPos);
            String skin = car.skins.isEmpty() ? "" : car.skins.get(0);
            String layout = (layoutPos >= 0 && layoutPos < track.layouts.size()) ? track.layouts.get(layoutPos) : "";
            try {
                AcRaceIniGenerator.writeRaceIni(c, car.folder, skin, track.folder, layout);
            } catch (Exception e) {
                Toast.makeText(requireContext(), "Aviso ao gravar race.ini: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }

        // 2B.12: Auto-reparo se o prefixo .wine estiver sem kernel32.dll (race com RootFSInstaller)
        File repairSys32 = new File(c.getRootDir(), ".wine/drive_c/windows/system32");
        File repairKernel32 = new File(repairSys32, "kernel32.dll");
        if (!repairKernel32.exists()) {
            try {
                File rootDir = RootFS.find(requireContext()).getRootDir();
                File src64 = new File(rootDir, "opt/wine/lib/wine/x86_64-windows");
                File src32 = new File(rootDir, "opt/wine/lib/wine/i386-windows");
                File wow64 = new File(c.getRootDir(), ".wine/drive_c/windows/syswow64");
                repairSys32.mkdirs();
                wow64.mkdirs();
                int copied = 0;
                File[] f64 = src64.listFiles();
                if (f64 != null) {
                    for (File f : f64) {
                        File dst = new File(repairSys32, f.getName());
                        if (f.isFile() && !dst.exists()) { FileUtils.copy(f, dst); copied++; }
                    }
                }
                File[] f32 = src32.listFiles();
                if (f32 != null) {
                    for (File f : f32) {
                        File dst = new File(wow64, f.getName());
                        if (f.isFile() && !dst.exists()) { FileUtils.copy(f, dst); copied++; }
                    }
                }
                android.util.Log.i("AssettoAndroid", "AUTO_REPAIR copied=" + copied + " kernel32=" + repairKernel32.exists());
            } catch (Exception e) {
                android.util.Log.e("AssettoAndroid", "AUTO_REPAIR failed: " + e.getMessage());
            }
        }

        // 2B.12: Auto-reparo se o prefixo .wine estiver sem kernel32.dll (race com RootFSInstaller)
        File sys32 = new File(c.getRootDir(), ".wine/drive_c/windows/system32");
        File kernel32 = new File(sys32, "kernel32.dll");
        if (!kernel32.exists()) {
            try {
                File rootDir = RootFS.find(requireContext()).getRootDir();
                File src64 = new File(rootDir, "opt/wine/lib/wine/x86_64-windows");
                File src32 = new File(rootDir, "opt/wine/lib/wine/i386-windows");
                File wow64 = new File(c.getRootDir(), ".wine/drive_c/windows/syswow64");
                sys32.mkdirs();
                wow64.mkdirs();
                int copied = 0;
                File[] f64 = src64.listFiles();
                if (f64 != null) {
                    for (File f : f64) {
                        File dst = new File(sys32, f.getName());
                        if (f.isFile() && !dst.exists()) { FileUtils.copy(f, dst); copied++; }
                    }
                }
                File[] f32 = src32.listFiles();
                if (f32 != null) {
                    for (File f : f32) {
                        File dst = new File(wow64, f.getName());
                        if (f.isFile() && !dst.exists()) { FileUtils.copy(f, dst); copied++; }
                    }
                }
                android.util.Log.i("AssettoAndroid", "AUTO_REPAIR copied=" + copied + " kernel32=" + kernel32.exists());
            } catch (Exception e) {
                android.util.Log.e("AssettoAndroid", "AUTO_REPAIR failed: " + e.getMessage());
            }
        }

        Intent intent = new Intent(requireContext(), XServerDisplayActivity.class);
        intent.putExtra("container_id", c.id);
        intent.putExtra("exec_path", acsExe.getAbsolutePath());
        startActivity(intent);
    }
}
