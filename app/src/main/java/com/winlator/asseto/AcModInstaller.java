package com.winlator.asseto;

import android.content.Context;
import android.net.Uri;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class AcModInstaller {
    public static class InstallResult {
        public int carsInstalled;
        public int tracksInstalled;
        public int filesExtracted;
        public String message;
    }

    private static class MappingPlan {
        // Maps detected archive prefix (e.g. "MyPack/ferrari_f40/") -> relative target inside acRoot (e.g. "content/cars/ferrari_f40/")
        final Map<String, String> prefixMap = new HashMap<>();
        final Set<String> cars = new HashSet<>();
        final Set<String> tracks = new HashSet<>();
    }

    public static InstallResult installFromUri(Context context, Uri uri, File acRoot) throws Exception {
        InstallResult result = new InstallResult();
        if (acRoot == null || !acRoot.isDirectory()) {
            result.message = "Pasta do Assetto Corsa inválida.";
            return result;
        }

        File tmpFile = new File(context.getCacheDir(), "ac_mod_import.tmp");
        try {
            try (InputStream is = context.getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(tmpFile)) {
                if (is == null) throw new Exception("Não foi possível abrir o arquivo.");
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
            }

            boolean is7z = isSevenZ(tmpFile);
            List<String> entryNames = is7z ? list7zEntries(tmpFile) : listZipEntries(tmpFile);
            MappingPlan plan = buildPlan(entryNames);

            if (plan.prefixMap.isEmpty()) {
                boolean looksLikeSkin = false;
                for (String n : entryNames) {
                    String ln = n.toLowerCase(Locale.ROOT);
                    if (ln.contains("ui_skin.json") || ln.contains("livery.png") || ln.contains("/skins/")) {
                        looksLikeSkin = true;
                        break;
                    }
                }
                result.message = looksLikeSkin
                    ? "Este arquivo parece ser uma SKIN, não um carro/pista completo."
                    : "Nenhum carro ou pista reconhecido neste arquivo.";
                return result;
            }

            String rootCanonical = acRoot.getCanonicalPath() + File.separator;
            result.filesExtracted = is7z
                ? extract7z(tmpFile, acRoot, rootCanonical, plan)
                : extractZip(tmpFile, acRoot, rootCanonical, plan);

            result.carsInstalled = plan.cars.size();
            result.tracksInstalled = plan.tracks.size();

            if (result.filesExtracted == 0) {
                result.message = "Nenhum arquivo extraído (estrutura não suportada).";
            } else {
                result.message = "Instalado: " + result.carsInstalled + " carro(s), "
                    + result.tracksInstalled + " pista(s) (" + result.filesExtracted + " arquivos).";
            }
            return result;
        } finally {
            if (tmpFile.exists()) tmpFile.delete();
        }
    }

    private static boolean isSevenZ(File f) throws Exception {
        byte[] sig = new byte[6];
        try (FileInputStream fis = new FileInputStream(f)) {
            if (fis.read(sig) < 6) return false;
        }
        return sig[0] == 0x37 && sig[1] == 0x7A && (sig[2] & 0xFF) == 0xBC
            && (sig[3] & 0xFF) == 0xAF && sig[4] == 0x27 && sig[5] == 0x1C;
    }

    private static String norm(String raw) {
        String s = raw.replace('\\', '/');
        while (s.startsWith("./")) s = s.substring(2);
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    private static List<String> listZipEntries(File f) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (!e.isDirectory()) names.add(norm(e.getName()));
            }
        }
        return names;
    }

    private static List<String> list7zEntries(File f) throws Exception {
        List<String> names = new ArrayList<>();
        try (SevenZFile sz = SevenZFile.builder().setFile(f).get()) {
            SevenZArchiveEntry e;
            while ((e = sz.getNextEntry()) != null) {
                if (!e.isDirectory()) names.add(norm(e.getName()));
            }
        }
        return names;
    }

    private static MappingPlan buildPlan(List<String> entries) {
        MappingPlan plan = new MappingPlan();
        for (String path : entries) {
            String lower = path.toLowerCase(Locale.ROOT);

            // Caso A: estrutura content/cars/<mod>/ ou content/tracks/<mod>/
            int cIdx = lower.indexOf("content/cars/");
            if (cIdx >= 0) {
                String after = path.substring(cIdx + "content/cars/".length());
                int slash = after.indexOf('/');
                if (slash > 0) {
                    String mod = after.substring(0, slash);
                    String srcPrefix = path.substring(0, cIdx + "content/cars/".length() + slash + 1);
                    plan.prefixMap.put(srcPrefix, "content/cars/" + mod + "/");
                    plan.cars.add(mod);
                }
                continue;
            }
            int tIdx = lower.indexOf("content/tracks/");
            if (tIdx >= 0) {
                String after = path.substring(tIdx + "content/tracks/".length());
                int slash = after.indexOf('/');
                if (slash > 0) {
                    String mod = after.substring(0, slash);
                    String srcPrefix = path.substring(0, tIdx + "content/tracks/".length() + slash + 1);
                    plan.prefixMap.put(srcPrefix, "content/tracks/" + mod + "/");
                    plan.tracks.add(mod);
                }
                continue;
            }

            // Caso B: carro solto (<mod>/data.acd, <mod>/data/car.ini, <mod>/collider.kn5)
            registerMarker(plan, path, lower, "/data.acd", true);
            registerMarker(plan, path, lower, "/data/car.ini", true);
            registerMarker(plan, path, lower, "/collider.kn5", true);

            // Caso C: pista solta (<mod>/models.ini, <mod>/ui/ui_track.json)
            registerMarker(plan, path, lower, "/models.ini", false);
            registerMarker(plan, path, lower, "/ui/ui_track.json", false);
        }
        return plan;
    }

    private static void registerMarker(MappingPlan plan, String path, String lower, String marker, boolean isCar) {
        if (!lower.endsWith(marker)) return;
        String dir = path.substring(0, path.length() - marker.length());
        int lastSlash = dir.lastIndexOf('/');
        String mod = lastSlash >= 0 ? dir.substring(lastSlash + 1) : dir;
        if (mod.isEmpty() || mod.equalsIgnoreCase("content") || mod.equalsIgnoreCase("cars") || mod.equalsIgnoreCase("tracks")) return;
        String srcPrefix = dir + "/";
        if (plan.prefixMap.containsKey(srcPrefix)) return;
        String target = (isCar ? "content/cars/" : "content/tracks/") + mod + "/";
        plan.prefixMap.put(srcPrefix, target);
        if (isCar) plan.cars.add(mod);
        else plan.tracks.add(mod);
    }

    private static String resolveTarget(String entryName, MappingPlan plan) {
        String bestSrc = null;
        for (String src : plan.prefixMap.keySet()) {
            if (entryName.startsWith(src)) {
                if (bestSrc == null || src.length() > bestSrc.length()) {
                    bestSrc = src;
                }
            }
        }
        if (bestSrc == null) return null;
        return plan.prefixMap.get(bestSrc) + entryName.substring(bestSrc.length());
    }

    private static int extractZip(File f, File acRoot, String rootCanonical, MappingPlan plan) throws Exception {
        int count = 0;
        byte[] buf = new byte[65536];
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String rel = resolveTarget(norm(e.getName()), plan);
                if (rel == null) continue;
                File out = new File(acRoot, rel);
                if (!out.getCanonicalPath().startsWith(rootCanonical)) continue;
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    int n;
                    while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                }
                count++;
            }
        }
        return count;
    }

    private static int extract7z(File f, File acRoot, String rootCanonical, MappingPlan plan) throws Exception {
        int count = 0;
        byte[] buf = new byte[65536];
        try (SevenZFile sz = SevenZFile.builder().setFile(f).get()) {
            SevenZArchiveEntry e;
            while ((e = sz.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String rel = resolveTarget(norm(e.getName()), plan);
                if (rel == null) continue;
                File out = new File(acRoot, rel);
                if (!out.getCanonicalPath().startsWith(rootCanonical)) continue;
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    int n;
                    while ((n = sz.read(buf)) > 0) fos.write(buf, 0, n);
                }
                count++;
            }
        }
        return count;
    }
}
