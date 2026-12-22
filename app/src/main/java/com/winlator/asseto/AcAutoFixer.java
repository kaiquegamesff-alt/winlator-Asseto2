package com.winlator.asseto;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AcAutoFixer {
    public static class FixReport {
        public final List<String> applied = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();

        public boolean hasChangesOrWarnings() {
            return !applied.isEmpty() || !warnings.isEmpty();
        }

        public String summary() {
            StringBuilder sb = new StringBuilder();
            if (!applied.isEmpty()) {
                sb.append("AutoFix: ").append(String.join(", ", applied));
            }
            if (!warnings.isEmpty()) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append("Aviso: ").append(String.join(", ", warnings));
            }
            return sb.toString();
        }
    }

    private static final Pattern VERSION_HIGH = Pattern.compile("(?m)^(VERSION\\s*=\\s*)([3-9]\\d*)");

    public static FixReport fixCar(File carDir) {
        FixReport report = new FixReport();
        if (carDir == null || !carDir.isDirectory()) return report;

        File dataDir = new File(carDir, "data");
        if (dataDir.isDirectory()) {
            // 1. Renomeia flames.ini -> flames.ini.bak (evita crash em mods CSP no AC 1.16.3)
            File flames = new File(dataDir, "flames.ini");
            if (flames.isFile()) {
                File bak = new File(dataDir, "flames.ini.bak");
                if (bak.exists()) bak.delete();
                if (flames.renameTo(bak)) {
                    report.applied.add("flames.ini → .bak");
                }
            }

            // 2. Downgrade VERSION>=3 para VERSION=2 em data/car.ini (com backup unico)
            File carIni = new File(dataDir, "car.ini");
            if (carIni.isFile()) {
                try {
                    String content = readFile(carIni);
                    Matcher m = VERSION_HIGH.matcher(content);
                    if (m.find()) {
                        File bak = new File(dataDir, "car.ini.bak");
                        if (!bak.exists()) writeFile(bak, content);
                        String patched = m.replaceAll("$12");
                        writeFile(carIni, patched);
                        report.applied.add("car.ini VERSION=2");
                    }
                } catch (Exception e) {
                    report.warnings.add("falha ao ler car.ini");
                }
            }
        }

        // 3. Verifica arquivos de audio sfx/*.bank
        File sfxDir = new File(carDir, "sfx");
        boolean hasBank = false;
        if (sfxDir.isDirectory()) {
            File[] files = sfxDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".bank")) {
                        hasBank = true;
                        break;
                    }
                }
            }
        }
        if (!hasBank) {
            report.warnings.add("sfx/*.bank ausente (sem som)");
        }

        return report;
    }

    public static FixReport restoreCar(File carDir) {
        FixReport report = new FixReport();
        if (carDir == null || !carDir.isDirectory()) return report;
        File dataDir = new File(carDir, "data");
        if (!dataDir.isDirectory()) return report;

        File flamesBak = new File(dataDir, "flames.ini.bak");
        if (flamesBak.isFile()) {
            File flames = new File(dataDir, "flames.ini");
            if (flames.exists()) flames.delete();
            if (flamesBak.renameTo(flames)) {
                report.applied.add("flames.ini restaurado");
            }
        }

        File carBak = new File(dataDir, "car.ini.bak");
        if (carBak.isFile()) {
            File carIni = new File(dataDir, "car.ini");
            if (carIni.exists()) carIni.delete();
            if (carBak.renameTo(carIni)) {
                report.applied.add("car.ini restaurado");
            }
        }

        return report;
    }

    private static String readFile(File file) throws Exception {
        byte[] buf = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0;
            while (offset < buf.length) {
                int r = fis.read(buf, offset, buf.length - offset);
                if (r < 0) break;
                offset += r;
            }
        }
        return new String(buf, StandardCharsets.UTF_8);
    }

    private static void writeFile(File file, String text) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
