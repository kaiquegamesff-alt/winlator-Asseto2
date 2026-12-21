package com.winlator.asseto;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AcContentScanner {
    public static class CarInfo {
        public final String folder;
        public final List<String> skins;
        public final boolean hasMatchingBank;

        public CarInfo(String folder, List<String> skins, boolean hasMatchingBank) {
            this.folder = folder;
            this.skins = skins;
            this.hasMatchingBank = hasMatchingBank;
        }

        @Override
        public String toString() {
            return hasMatchingBank ? folder : folder + " (verificar sfx/.bank)";
        }
    }

    public static class TrackInfo {
        public final String folder;
        public final List<String> layouts;

        public TrackInfo(String folder, List<String> layouts) {
            this.folder = folder;
            this.layouts = layouts;
        }

        @Override
        public String toString() {
            return folder;
        }
    }

    public static List<CarInfo> scanCars(File acRoot) {
        List<CarInfo> list = new ArrayList<>();
        File carsDir = new File(acRoot, "content/cars");
        File[] dirs = carsDir.listFiles(File::isDirectory);
        if (dirs == null) return list;

        Arrays.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File dir : dirs) {
            List<String> skins = new ArrayList<>();
            File skinsDir = new File(dir, "skins");
            File[] skinDirs = skinsDir.listFiles(File::isDirectory);
            if (skinDirs != null) {
                Arrays.sort(skinDirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (File s : skinDirs) skins.add(s.getName());
            }
            if (skins.isEmpty()) skins.add("");

            File sfxDir = new File(dir, "sfx");
            boolean matchBank = new File(sfxDir, dir.getName() + ".bank").exists();
            if (!matchBank) {
                File[] banks = sfxDir.listFiles((d, name) -> name.toLowerCase().endsWith(".bank"));
                if (banks == null || banks.length == 0) matchBank = true;
            }
            list.add(new CarInfo(dir.getName(), skins, matchBank));
        }
        return list;
    }

    public static List<TrackInfo> scanTracks(File acRoot) {
        List<TrackInfo> list = new ArrayList<>();
        File tracksDir = new File(acRoot, "content/tracks");
        File[] dirs = tracksDir.listFiles(File::isDirectory);
        if (dirs == null) return list;

        Arrays.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File dir : dirs) {
            List<String> layouts = new ArrayList<>();
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    String n = f.getName();
                    if (f.isFile() && n.startsWith("models_") && n.endsWith(".ini")) {
                        layouts.add(n.substring("models_".length(), n.length() - 4));
                    }
                }
            }
            Collections.sort(layouts, String::compareToIgnoreCase);
            if (layouts.isEmpty()) layouts.add("");
            list.add(new TrackInfo(dir.getName(), layouts));
        }
        return list;
    }
}
