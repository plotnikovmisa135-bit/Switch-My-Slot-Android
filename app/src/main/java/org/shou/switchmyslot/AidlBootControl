package org.shou.switchmyslot;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Minimal client for the device's android.hardware.boot.IBootControl Binder service.
 *
 * Transaction numbers follow the AOSP IBootControl AIDL declaration order.
 * This is a hidden shell interface, not a stable public Android API; verify it
 * against the target device before distributing a build.
 */
public final class AidlBootControl {
    private static final String SERVICE =
            "android.hardware.boot.IBootControl/default";

    private AidlBootControl() {}

    public static final class SlotInfo {
        public final int current;
        public final int active;
        public final int count;
        public final String currentSuffix;
        public final String activeSuffix;

        SlotInfo(int current, int active, int count,
                 String currentSuffix, String activeSuffix) {
            this.current = current;
            this.active = active;
            this.count = count;
            this.currentSuffix = currentSuffix;
            this.activeSuffix = activeSuffix;
        }
    }

    public static SlotInfo readSlotInfo() throws Exception {
        requireService();
        int current = readInt(2);
        int active = readInt(1);
        int count = readInt(3);

        if (count < 2 || current < 0 || current >= count
                || active < 0 || active >= count) {
            throw new Exception("IBootControl returned invalid slot information.");
        }

        return new SlotInfo(current, active, count,
                readString(5, current), readString(5, active));
    }

    public static void switchTo(int target) throws Exception {
        requireService();

        int count = readInt(3);
        if (target < 0 || target >= count) {
            throw new Exception("Requested slot is outside the device's slot range.");
        }

        // Transaction 6: isSlotBootable(int slot). Never select an unbootable slot.
        if (readInt(6, target) != 1) {
            throw new Exception("Target slot " + target + " is not marked bootable.");
        }

        // Transaction 9: setActiveBootSlot(int slot).
        call(9, target);

        // Verify the next-boot slot before allowing the caller to reboot.
        int activeAfter = readInt(1);
        if (activeAfter != target) {
            throw new Exception("The boot service did not confirm the requested slot. "
                    + "Active slot is still " + activeAfter + ".");
        }
    }

    private static void requireService() throws Exception {
        String result = run("service check " + SERVICE);
        String lower = result.toLowerCase(Locale.ROOT);
        if (lower.contains("not found") || !lower.contains(": found")) {
            throw new Exception("IBootControl service is unavailable: " + result);
        }
    }

    private static int readInt(int transaction, Integer... args) throws Exception {
        String reply = call(transaction, args);
        List<Integer> words = parcelWords(reply);
        if (words.size() < 2) {
            throw new Exception("Unexpected Binder reply: " + reply);
        }
        if (words.get(0) != 0) {
            throw new Exception("Binder exception code: " + words.get(0));
        }
        return words.get(1);
    }

    private static String readString(int transaction, int slot) throws Exception {
        List<Integer> words = parcelWords(call(transaction, slot));
        if (words.size() < 3 || words.get(0) != 0) {
            throw new Exception("Could not read slot suffix from IBootControl.");
        }

        int length = words.get(1);
        if (length < 1 || length > 16) {
            throw new Exception("Invalid slot suffix length: " + length);
        }

        StringBuilder value = new StringBuilder();
        for (int i = 0; i < length; i++) {
            int wordIndex = 2 + (i / 2);
            if (wordIndex >= words.size()) {
                throw new Exception("Truncated slot suffix reply.");
            }
            int word = words.get(wordIndex);
            int ch = (i % 2 == 0) ? (word & 0xffff) : ((word >>> 16) & 0xffff);
            if (ch == 0) break;
            value.append((char) ch);
        }
        return value.toString();
    }

    private static String call(int transaction, Integer... args) throws Exception {
        StringBuilder command = new StringBuilder("service call ")
                .append(SERVICE).append(' ').append(transaction);
        for (Integer arg : args) {
            command.append(" i32 ").append(arg);
        }
        return run(command.toString());
    }

    private static List<Integer> parcelWords(String output) {
        List<Integer> words = new ArrayList<>();
        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile("(?i)(?<![0-9a-f])[0-9a-f]{8}(?![0-9a-f])")
                        .matcher(output);
        while (matcher.find()) {
            words.add((int) Long.parseLong(matcher.group(), 16));
        }
        return words;
    }

    private static String run(String command) throws Exception {
        Process process = new ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true).start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader =
                     new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
            }
        }
        if (!process.waitFor(15, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new Exception("Timed out running root command: " + command);
        }
        if (process.exitValue() != 0) {
            throw new Exception("Root command failed (" + process.exitValue() + "): "
                    + output.toString().trim());
        }
        return output.toString().trim();
    }
}
