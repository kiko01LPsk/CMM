package net.kiko.client.photoframe;

import net.kiko.screen.video.VideoTools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Gets a picture (or a copied picture file) from the computer's clipboard and the "choose a file" window, without extra libraries. */
final class ClipboardImage {

    private ClipboardImage() {}

    /** The bytes of the picture on the clipboard, or null if there is none. Blocks: run it on a worker thread. */
    static byte[] fromClipboard() throws IOException, InterruptedException {
        if (VideoTools.WINDOWS) {
            String script = "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; "
                    + "if ([Windows.Forms.Clipboard]::ContainsFileDropList()) { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8; "
                    + "Write-Output ([Windows.Forms.Clipboard]::GetFileDropList()[0]) } "
                    + "elseif ([Windows.Forms.Clipboard]::ContainsImage()) { $p = [IO.Path]::GetTempFileName() + '.png'; "
                    + "[Windows.Forms.Clipboard]::GetImage().Save($p, [Drawing.Imaging.ImageFormat]::Png); Write-Output $p }";
            String path = run(List.of("powershell", "-NoProfile", "-STA", "-WindowStyle", "Hidden", "-Command", script));
            return path.isBlank() ? null : readFile(path.trim());
        }
        if (VideoTools.MAC) {
            Path tmp = Files.createTempFile("cmm_clip", ".png");
            try {
                run(List.of("osascript",
                        "-e", "set f to open for access POSIX file \"" + tmp + "\" with write permission",
                        "-e", "set eof f to 0",
                        "-e", "write (the clipboard as «class PNGf») to f",
                        "-e", "close access f"));
                return Files.size(tmp) > 0 ? Files.readAllBytes(tmp) : null;
            } finally {
                Files.deleteIfExists(tmp);
            }
        }
        for (List<String> cmd : List.of(List.of("wl-paste", "--type", "image/png"),
                List.of("xclip", "-selection", "clipboard", "-t", "image/png", "-o"))) {
            try {
                Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
                byte[] out = p.getInputStream().readNBytes(net.kiko.photoframe.ImageInfo.MAX_BYTES + 1);
                p.waitFor(20, TimeUnit.SECONDS);
                if (out.length > 0) return out;
            } catch (IOException missing) {
                // try the next tool
            }
        }
        return null;
    }

    /** Opens the "choose a picture" window; returns the chosen path or null. */
    static String chooseFile() throws IOException, InterruptedException {
        if (VideoTools.WINDOWS) {
            String script = "Add-Type -AssemblyName System.Windows.Forms; "
                    + "$o = New-Object System.Windows.Forms.Form; $o.TopMost = $true; "
                    + "$f = New-Object System.Windows.Forms.OpenFileDialog; "
                    + "$f.Title = 'Pick a picture'; "
                    + "$f.Filter = 'Pictures|*.png;*.jpg;*.jpeg;*.gif;*.bmp|All files|*.*'; "
                    + "if ($f.ShowDialog($o) -eq 'OK') { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8; Write-Output $f.FileName }";
            return run(List.of("powershell", "-NoProfile", "-STA", "-WindowStyle", "Hidden", "-Command", script));
        }
        if (VideoTools.MAC) {
            return run(List.of("osascript", "-e", "POSIX path of (choose file with prompt \"Pick a picture\")"));
        }
        try {
            return run(List.of("zenity", "--file-selection", "--title=Pick a picture"));
        } catch (IOException noZenity) {
            return run(List.of("kdialog", "--getopenfilename", System.getProperty("user.home"), "*.png *.jpg *.jpeg *.gif *.bmp|Pictures"));
        }
    }

    static byte[] readFile(String path) throws IOException {
        Path p = Path.of(path.replace("\"", ""));
        if (!Files.isRegularFile(p)) throw new IOException("There is no file at that path.");
        if (Files.size(p) > net.kiko.photoframe.ImageInfo.MAX_BYTES) throw new IOException("That picture is bigger than 8 MB.");
        return Files.readAllBytes(p);
    }

    private static String run(List<String> cmd) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor(10, TimeUnit.MINUTES);
        String line = out.strip();
        int nl = line.indexOf('\n');
        return nl >= 0 ? line.substring(0, nl).strip() : line;
    }
}
