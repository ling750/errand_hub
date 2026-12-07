package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.gui.LoginView;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.stage.Stage;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;

/**
 * Renders the login screen off-automation and saves a PNG screenshot
 * (used when the computer-use broker is unavailable). Exit 0 on success.
 * Run: java --module-path <openjfx> --add-modules javafx.controls -cp target/classes LoginScreenshot
 */
public class LoginScreenshot extends Application {

    @Override
    public void start(Stage stage) {
        ErrandHubService hub = new ErrandHubService();
        LoginView login = new LoginView(null, hub);
        Scene scene = new Scene(login.getRoot(), 900, 600);
        scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
        stage.setScene(scene);
        stage.show();

        // wait for layout + css, then snapshot
        Platform.runLater(() -> {
            Image image = scene.snapshot(null);
            try {
                File out = new File("login-screenshot.png");
                savePng(image, out);
                System.out.println("saved " + out.getAbsolutePath());
            } catch (Exception ex) {
                System.out.println("FAILED: " + ex);
            }
            Platform.exit();
        });
    }

    /** Minimal PNG writer: 8-bit RGBA, non-interlaced, no compression. */
    private static void savePng(Image image, File out) throws Exception {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        PixelReader reader = image.getPixelReader();
        int[] row = new int[w];
        byte[] raw = new byte[(w * 4 + 1) * h];
        int p = 0;
        for (int y = 0; y < h; y++) {
            raw[p++] = 0; // filter type 0 (None)
            reader.getPixels(0, y, w, 1, javafx.scene.image.PixelFormat.getIntArgbInstance(), row, 0, w);
            for (int x = 0; x < w; x++) {
                int argb = row[x];
                raw[p++] = (byte) (argb >> 16 & 0xff); // R
                raw[p++] = (byte) (argb >> 8 & 0xff);  // G
                raw[p++] = (byte) (argb & 0xff);       // B
                raw[p++] = (byte) (argb >>> 24);       // A
            }
        }
        java.util.zip.Deflater compressor = new java.util.zip.Deflater(9);
        compressor.setInput(raw);
        compressor.finish();
        byte[] compressed = new byte[raw.length + 1024];
        int compressedLen = compressor.deflate(compressed);

        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        DataOutputStream out2 = new DataOutputStream(new FileOutputStream(out));
        byte[] signature = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        out2.write(signature);

        // IHDR
        byte[] ihdr = new byte[13];
        writeInt(ihdr, 0, w);
        writeInt(ihdr, 4, h);
        ihdr[8] = 8;  // bit depth
        ihdr[9] = 6;  // color type RGBA
        writeChunk(out2, (byte) 'I', (byte) 'H', (byte) 'D', (byte) 'R', ihdr, crc);

        // IDAT
        byte[] idat = new byte[compressedLen];
        System.arraycopy(compressed, 0, idat, 0, compressedLen);
        writeChunk(out2, (byte) 'I', (byte) 'D', (byte) 'A', (byte) 'T', idat, crc);

        // IEND
        writeChunk(out2, (byte) 'I', (byte) 'E', (byte) 'N', (byte) 'D', new byte[0], crc);
        out2.close();
    }

    private static void writeInt(byte[] b, int off, int v) {
        b[off] = (byte) (v >>> 24);
        b[off + 1] = (byte) (v >>> 16);
        b[off + 2] = (byte) (v >>> 8);
        b[off + 3] = (byte) v;
    }

    private static void writeChunk(DataOutputStream out, byte a, byte b, byte c, byte d,
                                   byte[] data, java.util.zip.CRC32 crc) throws Exception {
        byte[] type = {a, b, c, d};
        out.writeInt(data.length);
        out.write(type);
        out.write(data);
        crc.reset();
        crc.update(type);
        crc.update(data);
        out.writeInt((int) crc.getValue());
    }

    public static void main(String[] args) {
        launch(args);
    }
}
