package org.shou.switchmyslot;

import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.stericson.RootTools.RootTools;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private TextView halInfoTV, numberOfSlotsTV, currentSlotTV, currentSlotSuffixTV;
    private TextView activeSlotTV;
    private Button button;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private AidlBootControl.SlotInfo slotInfo;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        halInfoTV = findViewById(R.id.halInfoTV);
        numberOfSlotsTV = findViewById(R.id.numberOfSlotsTV);
        currentSlotTV = findViewById(R.id.currentSlotTV);
        currentSlotSuffixTV = findViewById(R.id.CurrentSlotSuffixTV);
        activeSlotTV = findViewById(R.id.activeSlotTV);
        button = findViewById(R.id.button);

        button.setEnabled(false);
        halInfoTV.setText("Boot control: checking AIDL service…");

        if (android.os.Build.VERSION.SDK_INT < 25) {
            showError("Android 7.1 or newer is required.");
            return;
        }
        if (ABChecker.check() == null) {
            showError(getString(R.string.error_ab_device));
            return;
        }
        if (!RootTools.isRootAvailable()) {
            showError(getString(R.string.error_root_required));
            return;
        }
        if (!RootTools.isAccessGiven(0, 0)) {
            showError(getString(R.string.error_root_denied));
            return;
        }

        refreshSlotInfo();
    }

    private void refreshSlotInfo() {
        setBusy(true);
        worker.execute(() -> {
            try {
                AidlBootControl.SlotInfo info = AidlBootControl.readSlotInfo();
                runOnUiThread(() -> {
                    slotInfo = info;
                    halInfoTV.setText("Boot control: android.hardware.boot.IBootControl");
                    numberOfSlotsTV.setText(getString(R.string.number_of_slots) + " " + info.count);
                    currentSlotSuffixTV.setText(
                            getString(R.string.current_slot_suffix) + " " + info.currentSuffix);
                    currentSlotTV.setText(getString(R.string.current_slot) + " "
                            + slotName(info.current));
                    activeSlotTV.setText("Next boot slot: " + slotName(info.active)
                            + " (" + info.activeSuffix + ")");
                    button.setText(getString(R.string.switch_slot_to) + " "
                            + slotName(1 - info.current));
                    setBusy(false);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setBusy(false);
                    showError("Could not read boot slot information:\n" + e.getMessage());
                });
            }
        });
    }

    private String slotName(int slot) {
        return slot == 0 ? "A" : (slot == 1 ? "B" : Integer.toString(slot));
    }

    private void setBusy(boolean value) {
        busy = value;
        if (button != null) button.setEnabled(!value && slotInfo != null);
    }

    public void switchSlot(View view) {
        if (busy || slotInfo == null) return;

        final int target = slotInfo.current == 0 ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle(android.R.string.dialog_alert_title)
                .setMessage("Set slot " + slotName(target)
                        + " as the next boot slot and reboot?")
                .setPositiveButton(android.R.string.ok, (dialog, which) -> performSwitch(target))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void performSwitch(int target) {
        setBusy(true);
        worker.execute(() -> {
            try {
                AidlBootControl.switchTo(target);
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("Slot updated")
                        .setMessage("The boot service confirmed slot " + slotName(target)
                                + " as the next boot slot. Reboot now?")
                        .setCancelable(false)
                        .setPositiveButton("Reboot", (dialog, which) ->
                                worker.execute(() -> {
                                    try {
                                        new ProcessBuilder("su", "-c", "svc power reboot || reboot")
                                                .start();
                                    } catch (Exception e) {
                                        runOnUiThread(() -> showError(
                                                "Slot was changed, but reboot failed: " + e.getMessage()));
                                    }
                                }))
                        .setNegativeButton("Later", (dialog, which) -> refreshSlotInfo())
                        .show());
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setBusy(false);
                    showError("Slot switch failed. No reboot was requested.\n" + e.getMessage());
                    refreshSlotInfo();
                });
            }
        });
    }

    public void openRepo(View view) {
        Intent browserIntent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/plotnikovmisa135-bit/Switch-My-Slot-Android"));
        startActivity(browserIntent);
    }

    private void showError(String message) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_error_title))
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
    }
}
