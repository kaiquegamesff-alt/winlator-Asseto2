package com.winlator.asseto;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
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
import com.winlator.container.ContainerManager;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class AcLauncherFragment extends Fragment {
    private static final String PREF_AC_ROOT = "asseto_ac_root_path";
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

        String savedPath = prefs.getString(PREF_AC_ROOT, "");
        rootInput.setText(savedPath);

        scanBtn.setOnClickListener(v -> scanContent());
        raceBtn.setOnClickListener(v -> launchRace());
        logBtn.setOnClickListener(v -> showLogAnalysis());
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

    private void ensureDefaultContainer(@Nullable Runnable onReady) {
        if (!isAdded()) return;
        Container existing = getDefaultContainer();
        if (existing != null) {
            if (onReady != null) onReady.run();
            return;
        }
        if (creatingContainer) return;
        creatingContainer = true;
        statusText.setText("Criando container Assetto Android (SD845)...");

        try {
            ContainerManager manager = new ContainerManager(requireContext());
            JSONObject data = new JSONObject();
            data.put("name", "Assetto Android");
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
        final EditText input = new EditText(requireContext());
        input.setHint("/storage/emulated/0/Download/AssettoCorsa");
        input.setSingleLine(true);
        new AlertDialog.Builder(requireContext())
            .setTitle("Pasta do Assetto Corsa")
            .setMessage("Informe a pasta onde está o acs.exe (ex.: Download/AssettoCorsa):")
            .setView(input)
            .setPositiveButton("Salvar", (d, w) -> {
                rootInput.setText(input.getText().toString().trim());
                scanContent();
            })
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

        Intent intent = new Intent(requireContext(), XServerDisplayActivity.class);
        intent.putExtra("container_id", c.id);

        String path = rootInput.getText().toString().trim();
        File acsExe = new File(path, "acs.exe");
        if (acsExe.exists()) {
            intent.putExtra("exec_path", acsExe.getAbsolutePath());
        }
        startActivity(intent);
    }

    private void showLogAnalysis() {
        Container c = getDefaultContainer();
        String result = (c == null)
            ? "Nenhum container encontrado."
            : AcLogAnalyzer.analyze(AcRaceIniGenerator.findLogFile(c));
        new AlertDialog.Builder(requireContext())
            .setTitle("Diagnóstico do log.txt")
            .setMessage(result)
            .setPositiveButton("Fechar", null)
            .show();
    }
}
