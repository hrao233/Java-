package edu.files;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import javafx.beans.binding.Bindings;
import javafx.scene.Scene;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.List;

enum UiTheme {
    LIGHT("theme-light.css"), DARK("theme-dark.css");

    private static final String COMPONENTS = stylesheet("ui-components.css");
    private static final String FILE_MANAGER = stylesheet("file-manager.css");
    private final String palette;

    UiTheme(String palette) {
        this.palette = stylesheet(palette);
    }

    interface Registry extends StdCallLibrary {
        int RegGetValueW(Pointer key, WString subKey, WString value, int flags,
                         IntByReference type, IntByReference data, IntByReference size);
    }

    static UiTheme system() {
        if (!com.sun.jna.Platform.isWindows()) { return LIGHT; }
        try {
            Registry registry = Native.load("advapi32", Registry.class);
            var value = new IntByReference();
            var size = new IntByReference(Integer.BYTES);
            int result = registry.RegGetValueW(Pointer.createConstant(0xffffffff80000001L),
                    new WString("Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"),
                    new WString("AppsUseLightTheme"), 0x10, null, value, size);
            return result == 0 && value.getValue() == 0 ? DARK : LIGHT;
        } catch (LinkageError | RuntimeException failure) {
            return LIGHT;
        }
    }

    void applyTo(Scene scene) {
        scene.getStylesheets().setAll(palette, COMPONENTS, FILE_MANAGER);
    }

    void applyTo(Stage stage) {
        applyTo(stage.getScene());
        // PopupWindow copies the owner Scene's stylesheets when shown.
        // Refresh those already visible, including the menus of owned dialogs.
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window instanceof PopupWindow popup && belongsTo(popup, stage)) {
                applyTo(popup.getScene());
            }
        }
    }

    static void inherit(Scene scene, Window owner) {
        Bindings.bindContent(scene.getStylesheets(), owner.getScene().getStylesheets());
    }

    private static boolean belongsTo(Window window, Stage stage) {
        while (window != null && window != stage) {
            window = window instanceof PopupWindow popup ? popup.getOwnerWindow()
                    : window instanceof Stage child ? child.getOwner() : null;
        }
        return window == stage;
    }

    private static String stylesheet(String name) {
        return UiTheme.class.getResource(name).toExternalForm();
    }
}
