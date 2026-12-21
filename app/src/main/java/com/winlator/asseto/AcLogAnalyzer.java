package com.winlator.asseto;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class AcLogAnalyzer {
    public static String analyze(File logFile) {
        if (logFile == null || !logFile.exists()) {
            return "Nenhum log.txt encontrado.";
        }
        try (InputStream in = new FileInputStream(logFile)) {
            return analyzeStream(in);
        } catch (Exception e) {
            return "Erro ao ler log.txt: " + e.getMessage();
        }
    }

    public static String analyzeStream(InputStream in) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (Exception e) {
            return "Erro ao ler arquivo de log: " + e.getMessage();
        }
        String text = sb.toString();
        String lower = text.toLowerCase();

        if (lower.contains("resetmultvolume") || lower.contains("fmod")) {
            return "Erro de áudio FMOD detectado (comum quando o nome da pasta do carro não bate com sfx/<nome>.bank).\n\nVerifique a pasta sfx/ do carro.";
        }
        if (lower.contains("extended-")) {
            return "Mod travado para CSP (VERSION=extended-*). Use o Auto-Fix para trocar para VERSION=2 no car.ini.";
        }
        if (lower.contains("flames.ini") || lower.contains("flame_presets")) {
            return "Erro relacionado a chamas (flames.ini / flame_presets.ini). Renomeie esses arquivos para .bak.";
        }
        if (lower.contains("crash") || lower.contains("error:")) {
            int idx = Math.max(0, text.length() - 600);
            return "Erro detectado no log.txt. Trecho final:\n\n" + text.substring(idx);
        }
        return "Nenhum crash conhecido encontrado no log.txt (" + text.length() + " caracteres).";
    }
}
