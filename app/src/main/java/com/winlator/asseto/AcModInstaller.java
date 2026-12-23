package com.winlator.asseto;

import android.content.Context;
import android.net.Uri;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import com.github.junrar.Archive;
import com.github.junrar.exception.UnsupportedRarV5Exception;
import com.github.junrar.rarfile.FileHeader;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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

            if (tmpFile.length() < 16) {
                result.message = "Arquivo vazio ou incompleto.";
                return result;
            }

            if (looksLikeHtml(tmpFile)) {
                result.message = "O site retornou uma página HTML (login/Cloudflare) em vez do mod.";
                return result;
            }

            boolean isRarFile = isRar(tmpFile);
            boolean is7z = !isRarFile && isSevenZ(tmpFile);
            boolean isZip = !isRarFile && !is7z && isZipFile(tmpFile);
            if (!isRarFile && !is7z && !isZip) {
                result.message = "Formato não suportado (use .zip, .7z ou .rar).";
                return result;
            }

            List<String> entryNames;
            try {
                entryNames = isRarFile ? listRarEntries(tmpFile) : (is7z ? list7zEntries(tmpFile) : listZipEntries(tmpFile));
            } catch (UnsupportedRarV5Exception e) {
                result.message = "Arquivo RAR5 não suportado — use o ZArchiver para converter para .zip.";
                return result;
            }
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
                    : "Nenhum carro ou pista reconhecido neste arquivo (" + entryNames.size() + " itens).";
                return result;
            }

            String rootCanonical = acRoot.getCanonicalPath() + File.separator;
            result.filesExtracted = isRarFile
                ? extractRar(tmpFile, acRoot, rootCanonical, plan)
                : (is7z
                    ? extract7z(tmpFile, acRoot, rootCanonical, plan)
                    : extractZip(tmpFile, acRoot, rootCanonical, plan));

            result.carsInstalled = plan.cars.size();
            result.tracksInstalled = plan.tracks.size();

            if (result.filesExtracted == 0) {
                result.message = "Nenhum arquivo extraído (estrutura não suportada).";
            } else {
                result.message = "Instalado: " + result.carsInstalled + " carro(s), "
                    + result.tracksInstalled + " pista(s) (" + result.filesExtracted + " arquivos).";
            }
            return result;
        } catch (Exception e) {
            String detail = e.getMessage();
            if (detail == null || detail.trim().isEmpty()) {
                detail = e.getClass().getSimpleName();
            }
            throw new Exception(detail, e);
        } finally {
            if (tmpFile.exists()) tmpFile.delete();
        }
    }

    private static byte[] readHeader(File f, int len) throws Exception {
        byte[] sig = new byte[len];
        try (FileInputStream fis = new FileInputStream(f)) {
            int n = fis.read(sig);
            if (n < 0) return new byte[0];
            if (n < len) {
                byte[] out = new byte[n];
                System.arraycopy(sig, 0, out, 0, n);
                return out;
            }
        }
        return sig;
    }

    private static boolean isSevenZ(File f) throws Exception {
        byte[] sig = readHeader(f, 6);
        return sig.length >= 6 && sig[0] == 0x37 && sig[1] == 0x7A && (sig[2] & 0xFF) == 0xBC
            && (sig[3] & 0xFF) == 0xAF && sig[4] == 0x27 && sig[5] == 0x1C;
    }

    private static boolean isZipFile(File f) throws Exception {
        byte[] sig = readHeader(f, 4);
        return sig.length >= 4 && sig[0] == 0x50 && sig[1] == 0x4B;
    }

    private static boolean isRar(File f) throws Exception {
        byte[] sig = readHeader(f, 4);
        return sig.length >= 4 && sig[0] == 0x52 && sig[1] == 0x61 && sig[2] == 0x72 && sig[3] == 0x21;
    }

    private static boolean looksLikeHtml(File f) throws Exception {
        byte[] sig = readHeader(f, 64);
        String s = new String(sig, StandardCharsets.UTF_8).trim().toLowerCase(Locale.ROOT);
        return s.startsWith("<!doctype") || s.startsWith("<html") || s.startsWith("<head") || s.startsWith("<script");
    }

    private static String norm(String raw) {
        String s = raw.replace('\\', '/');
        while (s.startsWith("./")) s = s.substring(2);
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    private static List<String> listZipEntries(File f) throws Exception {
        try {
            return listZipWithCharset(f, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return listZipWithCharset(f, StandardCharsets.ISO_8859_1);
        }
    }

    private static List<String> listZipWithCharset(File f, java.nio.charset.Charset cs) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(f)), cs)) {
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

            // Caso A: content/cars/<mod>/ ou cars/<mod>/
            if (registerContainerPath(plan, path, lower, "content/cars/", true)) continue;
            if (registerContainerPath(plan, path, lower, "content/tracks/", false)) continue;
            if (registerContainerPath(plan, path, lower, "cars/", true)) continue;
            if (registerContainerPath(plan, path, lower, "tracks/", false)) continue;

            // Caso B: carro solto
            registerMarker(plan, path, lower, "/data.acd", true);
            registerMarker(plan, path, lower, "/data/car.ini", true);
            registerMarker(plan, path, lower, "/collider.kn5", true);
            registerMarker(plan, path, lower, "/ui/ui_car.json", true);

            // Caso C: pista solta (incluindo models_*.ini e ui/<layout>/ui_track.json)
            registerMarker(plan, path, lower, "/models.ini", false);
            registerMarker(plan, path, lower, "/ui/ui_track.json", false);
            registerMarker(plan, path, lower, "/data/surfaces.ini", false);
            registerModelsIniPattern(plan, path, lower);
            registerNestedTrackUi(plan, path, lower);
        }
        return plan;
    }

    private static boolean registerContainerPath(MappingPlan plan, String path, String lower, String token, boolean isCar) {
        int idx = lower.indexOf(token);
        if (idx < 0) return false;
        if (idx > 0 && path.charAt(idx - 1) != '/') return false;
        String after = path.substring(idx + token.length());
        int slash = after.indexOf('/');
        if (slash <= 0) return false;
        String mod = after.substring(0, slash);
        if (mod.isEmpty() || mod.equals(".")) return false;
        String srcPrefix = path.substring(0, idx + token.length() + slash + 1);
        plan.prefixMap.put(srcPrefix, (isCar ? "content/cars/" : "content/tracks/") + mod + "/");
        if (isCar) plan.cars.add(mod);
        else plan.tracks.add(mod);
        return true;
    }

    private static void registerModelsIniPattern(MappingPlan plan, String path, String lower) {
        int lastSlash = lower.lastIndexOf('/');
        if (lastSlash <= 0) return;
        String file = lower.substring(lastSlash + 1);
        if (!file.startsWith("models_") || !file.endsWith(".ini")) return;
        String dir = path.substring(0, lastSlash);
        addFolder(plan, dir, false);
    }

    private static void registerNestedTrackUi(MappingPlan plan, String path, String lower) {
        if (!lower.endsWith("/ui_track.json")) return;
        int uiIdx = lower.lastIndexOf("/ui/");
        if (uiIdx <= 0) return;
        String dir = path.substring(0, uiIdx);
        addFolder(plan, dir, false);
    }

    private static void registerMarker(MappingPlan plan, String path, String lower, String marker, boolean isCar) {
        if (!lower.endsWith(marker)) return;
        String dir = path.substring(0, path.length() - marker.length());
        addFolder(plan, dir, isCar);
    }

    private static void addFolder(MappingPlan plan, String dir, boolean isCar) {
        if (dir.isEmpty()) return;
        int lastSlash = dir.lastIndexOf('/');
        String mod = lastSlash >= 0 ? dir.substring(lastSlash + 1) : dir;
        if (mod.isEmpty() || mod.equalsIgnoreCase("content") || mod.equalsIgnoreCase("cars") || mod.equalsIgnoreCase("tracks") || mod.equalsIgnoreCase("ui")) return;
        String srcPrefix = dir + "/";
        if (plan.prefixMap.containsKey(srcPrefix)) return;
        plan.prefixMap.put(srcPrefix, (isCar ? "content/cars/" : "content/tracks/") + mod + "/");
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
        try {
            return extractZipWithCharset(f, acRoot, rootCanonical, plan, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return extractZipWithCharset(f, acRoot, rootCanonical, plan, StandardCharsets.ISO_8859_1);
        }
    }

    private static int extractZipWithCharset(File f, File acRoot, String rootCanonical, MappingPlan plan, java.nio.charset.Charset cs) throws Exception {
        int count = 0;
        byte[] buf = new byte[65536];
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(f)), cs)) {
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

    private static List<String> listRarEntries(File f) throws Exception {
        List<String> names = new ArrayList<>();
        try (Archive archive = new Archive(f)) {
            FileHeader fh;
            while ((fh = archive.nextFileHeader()) != null) {
                if (!fh.isDirectory()) {
                    String name = fh.getFileName();
                    if (name != null) names.add(norm(name));
                }
            }
        }
        return names;
    }

    private static int extractRar(File f, File acRoot, String rootCanonical, MappingPlan plan) throws Exception {
        int count = 0;
        try (Archive archive = new Archive(f)) {
            FileHeader fh;
            while ((fh = archive.nextFileHeader()) != null) {
                if (fh.isDirectory()) continue;
                String name = fh.getFileName();
                if (name == null) continue;
                String rel = resolveTarget(norm(name), plan);
                if (rel == null) continue;
                File out = new File(acRoot, rel);
                if (!out.getCanonicalPath().startsWith(rootCanonical)) continue;
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    archive.extractFile(fh, fos);
                }
                count++;
            }
        }
        return count;
    }
}
