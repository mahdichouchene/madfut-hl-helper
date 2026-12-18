import com.mahdi.hlhelper.core.Fingerprint;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/** Build step: fingerprints every downloaded flag (N_id.png) and club badge (C_id.png) into refs.tsv. */
public class BuildRefs {
    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        File[] files = dir.listFiles((d, n) -> n.endsWith(".png"));
        int ok = 0, bad = 0;
        boolean append = args.length > 2 && args[2].equals("append");
        try (PrintWriter out = new PrintWriter(new java.io.FileWriter(new File(args[1]), StandardCharsets.UTF_8, append))) {
            if (files != null) {
                for (File f : files) {
                    String n = f.getName();
                    try {
                        BufferedImage im = ImageIO.read(f);
                        if (im == null) { bad++; continue; }
                        int w = im.getWidth(), h = im.getHeight();
                        int[] px = im.getRGB(0, 0, w, h, null, 0, w);
                        Fingerprint fp = Fingerprint.fromImage(px, w, h);
                        if (fp == null) { bad++; continue; }
                        String kind = n.substring(0, 1);
                        String id = n.substring(2, n.length() - 4);
                        out.println(kind + "\t" + id + "\t" + fp.encode());
                        ok++;
                    } catch (Exception e) {
                        bad++;
                    }
                }
            }
        }
        System.out.println("refs written: " + ok + ", unreadable: " + bad);
    }
}
