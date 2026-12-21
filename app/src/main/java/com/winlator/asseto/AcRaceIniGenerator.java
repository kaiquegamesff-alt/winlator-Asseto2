package com.winlator.asseto;

import com.winlator.container.Container;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class AcRaceIniGenerator {
    public static File findCfgDir(Container container) {
        File root = container.getRootDir();
        File[] candidates = new File[] {
            new File(root, ".wine/drive_c/users/xuser/Documents/Assetto Corsa/cfg"),
            new File(root, "drive_c/users/xuser/Documents/Assetto Corsa/cfg"),
            new File(root, ".wine/drive_c/users/root/Documents/Assetto Corsa/cfg")
        };
        for (File c : candidates) {
            if (c.exists() || c.getParentFile().exists()) return c;
        }
        return candidates[0];
    }

    public static File findLogFile(Container container) {
        File cfgDir = findCfgDir(container);
        return new File(cfgDir.getParentFile(), "logs/log.txt");
    }

    public static File writeRaceIni(Container container, String car, String skin, String track, String layout) throws Exception {
        File cfgDir = findCfgDir(container);
        if (!cfgDir.exists()) cfgDir.mkdirs();
        File raceIni = new File(cfgDir, "race.ini");

        String content =
            "[RACE]\n" +
            "MODEL=" + car + "\n" +
            "MODEL_CONFIG=\n" +
            "SKIN=" + (skin == null ? "" : skin) + "\n" +
            "TRACK=" + track + "\n" +
            "CONFIG_TRACK=" + (layout == null ? "" : layout) + "\n" +
            "AI_LEVEL=95\n" +
            "CARS=1\n" +
            "DRIFT_MODE=0\n" +
            "FIXED_SETUP=0\n" +
            "PENALTIES=0\n\n" +
            "[CAR_0]\n" +
            "MODEL=-\n" +
            "SKIN=" + (skin == null ? "" : skin) + "\n" +
            "DRIVER_NAME=Driver\n" +
            "NATIONALITY=BRA\n" +
            "SETUP=\n\n" +
            "[SESSION_0]\n" +
            "NAME=Practice\n" +
            "TYPE=1\n" +
            "DURATION_MINUTES=0\n" +
            "SPAWN_SET=PIT\n\n" +
            "[TEMPERATURE]\n" +
            "AMBIENT=24\n" +
            "ROAD=30\n\n" +
            "[WIND]\n" +
            "SPEED_KMH_MIN=0\n" +
            "SPEED_KMH_MAX=0\n" +
            "DIRECTION_DEG=0\n\n" +
            "[WEATHER]\n" +
            "NAME=3_clear\n\n" +
            "[DYNAMIC_TRACK]\n" +
            "SESSION_START=98\n" +
            "RANDOMNESS=0\n" +
            "LAP_GAIN=1\n" +
            "SESSION_TRANSFER=98\n";

        try (FileOutputStream out = new FileOutputStream(raceIni)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return raceIni;
    }
}
