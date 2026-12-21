package com.winlator.asseto;

import com.winlator.container.Container;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class AcPresets {
    public static File writeVideoIni(Container container, int width, int height) throws Exception {
        File cfgDir = AcRaceIniGenerator.findCfgDir(container);
        if (!cfgDir.exists()) cfgDir.mkdirs();
        File f = new File(cfgDir, "video.ini");
        String content =
            "[VIDEO]\n" +
            "FULLSCREEN=0\n" +
            "ANISOTROPIC=0\n" +
            "AASAMPLES=1\n" +
            "VSYNC=0\n" +
            "AAQUALITY=0\n" +
            "SHADOW_MAP_SIZE=512\n" +
            "DISABLE_LEGACY_HDR=1\n" +
            "FPS_CAP_MS=0\n" +
            "WIDTH=" + width + "\n" +
            "HEIGHT=" + height + "\n" +
            "REFRESH=60\n\n" +
            "[EFFECTS]\n" +
            "MOTION_BLUR=0\n" +
            "FXAA=0\n" +
            "SMOKE=1\n" +
            "RENDER_SMOKE_IN_MIRROR=0\n\n" +
            "[CUBEMAP]\n" +
            "SIZE=128\n" +
            "FACES_PER_FRAME=0\n" +
            "FARPLANE=500\n\n" +
            "[MIRROR]\n" +
            "SIZE=256\n" +
            "HQ=0\n\n" +
            "[POST_PROCESS]\n" +
            "ENABLED=0\n";
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return f;
    }

    public static File writeControlsIni(Container container, String mode) throws Exception {
        File cfgDir = AcRaceIniGenerator.findCfgDir(container);
        if (!cfgDir.exists()) cfgDir.mkdirs();
        File f = new File(cfgDir, "controls.ini");

        String content;
        if ("xbox".equals(mode)) {
            content =
                "[HEADER]\nINPUT_METHOD=X360\n\n" +
                "[STEER]\nJOY=0\nAXLE=0\nMIN=-1\nMAX=1\nDEBOUNCE=0\nSCALE=1\n" +
                "FF_GAIN=0\nFILTER_FF=0\nSTEER_GAMMA=1.5\nSTEER_FILTER=0.8\nSPEED_SENSITIVITY=0.25\n\n" +
                "[THROTTLE]\nJOY=0\nAXLE=5\nMIN=-1\nMAX=1\n\n" +
                "[BRAKES]\nJOY=0\nAXLE=2\nMIN=-1\nMAX=1\n\n" +
                "[CLUTCH]\nJOY=-1\nAXLE=-1\n\n" +
                "[HANDBRAKE]\nJOY=0\nBUTTON=2\n\n" +
                "[GEARUP]\nJOY=0\nBUTTON=5\n\n" +
                "[GEARDN]\nJOY=0\nBUTTON=4\n";
        } else {
            boolean wasd = "wasd".equals(mode);
            String gas = wasd ? "0x57" : "0x26";
            String brake = wasd ? "0x53" : "0x28";
            String left = wasd ? "0x41" : "0x25";
            String right = wasd ? "0x44" : "0x27";
            content =
                "[HEADER]\nINPUT_METHOD=KEYBOARD\n\n" +
                "[KEYBOARD]\n" +
                "GAS=" + gas + "\n" +
                "BRAKE=" + brake + "\n" +
                "LEFT=" + left + "\n" +
                "RIGHT=" + right + "\n" +
                "HAND_BRAKE=0x20\n" +
                "MINIMUM_STEERING=0.05\n" +
                "STEERING_SPEED=1.75\n" +
                "STEERING_OPPOSITE_DIRECTION_SPEED=2.5\n" +
                "STEER_GAIN=0.18\n" +
                "STEER_RESET_SPEED=1.8\n" +
                "LOOKAHEAD_POINTS=6\n" +
                "MOUSE_STEER=0\n" +
                "MOUSE_ACCELERATOR_BRAKE=0\n" +
                "COMBINE_WITH_KEYBOARD_CONTROL=0\n\n" +
                "[GEARUP]\nKEY=0x45\n\n" +
                "[GEARDN]\nKEY=0x51\n";
        }
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return f;
    }
}
