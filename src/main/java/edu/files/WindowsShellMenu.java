package edu.files;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Runs third-party context menu handlers in a separate JVM and Win32 STA. */
public final class WindowsShellMenu {
    private static final String FOLDER_IID = "{000214E6-0000-0000-C000-000000000046}";
    private static final String MENU_IID = "{000214E4-0000-0000-C000-000000000046}";
    private static final String MENU2_IID = "{000214F4-0000-0000-C000-000000000046}";
    private static final String MENU3_IID = "{BCFCE0A0-EC17-11D0-8D10-00A0C90F2719}";
    private static final int FIRST_COMMAND = 1;
    private static final int LAST_COMMAND = 0x6fff;
    private static final int WM_DRAWITEM = 0x2b;
    private static final int WM_MEASUREITEM = 0x2c;
    private static final int WM_INITMENUPOPUP = 0x117;
    private static final int WM_MENUCHAR = 0x120;
    private static final int ROOT_OWNER = 3;
    private static final int CANCELLED = 2;
    private static final String COMMAND_SELECTED = "FILE_MANAGER_SHELL_COMMAND_SELECTED";

    record Anchor(long owner, int x, int y) { }

    private WindowsShellMenu() { }

    /** Called on the FX thread. Offsets start at the JavaFX scene's client origin. */
    static Anchor anchor(double offsetX, double offsetY) throws IOException {
        var user = User.INSTANCE;
        Pointer active = user.GetActiveWindow();
        Pointer owner = active == null ? null : user.GetAncestor(active, ROOT_OWNER);
        var point = new Point();
        if (owner == null || !user.ClientToScreen(owner, point)) {
            throw new IOException("无法确定 Windows 菜单所属的窗口");
        }
        return new Anchor(Pointer.nativeValue(owner), point.x + (int) Math.round(offsetX),
                point.y + (int) Math.round(offsetY));
    }

    static Path commonParent(List<Path> selection) throws IOException {
        Path parent = selection.isEmpty() ? null : selection.getFirst().getParent();
        if (parent == null || selection.stream().anyMatch(path -> !parent.equals(path.getParent()))) {
            throw new IOException("Windows 菜单只支持同一父文件夹下的文件或文件夹");
        }
        return parent;
    }

    static final class Session {
        private enum State { WAITING, AUTHORIZED, CANCELLED }

        private State state = State.WAITING;
        private Process process;

        synchronized boolean register(Process helper) {
            if (state != State.WAITING) { return false; }
            process = helper;
            return true;
        }

        synchronized boolean authorize() {
            if (state != State.WAITING || process == null || !process.isAlive()) { return false; }
            state = State.AUTHORIZED;
            return true;
        }

        boolean cancel() {
            Process helper;
            synchronized (this) {
                if (state != State.WAITING) { return false; }
                state = State.CANCELLED;
                helper = process;
            }
            if (helper != null) { helper.destroyForcibly(); }
            return true;
        }

        synchronized boolean cancelled() { return state == State.CANCELLED; }
    }

    /** Returns after the menu and the selected synchronous Shell command have returned. */
    static boolean show(Anchor anchor, Path directory, List<Path> selection, Session session) throws IOException {
        if (session.cancelled()) { return false; }
        String classpath = classLocation(WindowsShellMenu.class) + File.pathSeparator + classLocation(Native.class);
        Path java = Path.of(System.getProperty("java.home"), "bin", "javaw.exe");
        Process process = new ProcessBuilder(java.toString(), "-Djna.nosys=true", "-cp", classpath,
                WindowsShellMenu.class.getName()).redirectErrorStream(true).start();
        if (!session.register(process)) {
            process.destroyForcibly();
            return false;
        }
        try (var request = new DataOutputStream(process.getOutputStream())) {
            User.INSTANCE.AllowSetForegroundWindow((int) process.pid());
            request.writeLong(anchor.owner());
            request.writeInt(anchor.x());
            request.writeInt(anchor.y());
            request.writeUTF(directory.toString());
            request.writeInt(selection.size());
            for (Path path : selection) { request.writeUTF(path.getFileName().toString()); }
            request.flush();

            var diagnostics = Thread.startVirtualThread(() -> {
                try (var output = process.inputReader(StandardCharsets.UTF_8)) {
                    for (String line; (line = output.readLine()) != null; ) {
                        if (COMMAND_SELECTED.equals(line)) {
                            if (session.authorize()) {
                                request.writeBoolean(true);
                                request.flush();
                            }
                        } else {
                            System.getLogger(WindowsShellMenu.class.getName()).log(System.Logger.Level.WARNING, line);
                        }
                    }
                } catch (IOException closed) {
                    // The streams close when the parent exits or the helper finishes.
                }
            });
            int result = process.waitFor();
            diagnostics.join(1000);
            if (session.cancelled() || result == CANCELLED) { return false; }
            if (result != 0) { throw new IOException("Windows 菜单进程退出（" + result + "），请检查相关文件"); }
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Windows 菜单已中断", interrupted);
        } catch (IOException failure) {
            if (session.cancelled()) { return false; }
            throw failure;
        } finally {
            if (process.isAlive()) { session.cancel(); }
        }
    }

    private static String classLocation(Class<?> type) throws IOException {
        try { return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(); }
        catch (URISyntaxException e) { throw new IOException("无法定位 Windows 菜单的运行依赖", e); }
    }

    public static void main(String[] args) {
        try (var request = new DataInputStream(System.in)) {
            var anchor = new Anchor(request.readLong(), request.readInt(), request.readInt());
            Path directory = Path.of(request.readUTF());
            int count = request.readInt();
            List<Path> selection = new ArrayList<>();
            for (int i = 0; i < count; i++) { selection.add(directory.resolve(request.readUTF())); }
            System.exit(showNative(anchor, directory, selection, request) ? 0 : CANCELLED);
        } catch (Exception exception) {
            exception.printStackTrace();
            System.exit(1);
        }
    }

    private static boolean showNative(Anchor anchor, Path directory, List<Path> selection, DataInputStream request)
            throws IOException {
        User user = User.INSTANCE;
        Pointer parent = Pointer.createConstant(anchor.owner());
        Pointer foreground = user.GetForegroundWindow();
        if (foreground == null || !parent.equals(user.GetAncestor(foreground, ROOT_OWNER))) { return false; }
        user.SetThreadDpiAwarenessContext(Pointer.createConstant(-4));
        check(Ole.INSTANCE.OleInitialize(null), "OleInitialize");
        Pointer owner = null;
        try {
            // A cross-process owner would couple the JavaFX and Shell input queues.
            owner = user.CreateWindowExW(0x00080080, new WString("STATIC"), null, 0x80000000,
                    anchor.x(), anchor.y(), 1, 1, null, null, null, null);
            if (owner == null || !user.SetLayeredWindowAttributes(owner, 0, (byte) 0, 2)) {
                throw win32("Create menu owner");
            }
            user.ShowWindow(owner, 4); // SW_SHOWNOACTIVATE
            return track(owner, anchor, directory, selection, request);
        } finally {
            if (owner != null) { user.DestroyWindow(owner); }
            Ole.INSTANCE.OleUninitialize();
        }
    }

    private static boolean track(Pointer owner, Anchor anchor, Path directory, List<Path> selection,
                                 DataInputStream request) throws IOException {
        Pointer desktop = null, folder = null, handler = null, handler3 = null, handler2 = null, menu = null;
        var pidls = new ArrayList<Pointer>();
        ComCtl.SubclassProc callback = null;
        boolean subclassInstalled = false;
        try (var folderIid = guid(FOLDER_IID); var menuIid = guid(MENU_IID);
             var menu2Iid = guid(MENU2_IID); var menu3Iid = guid(MENU3_IID);
             var children = new Memory(Math.max(1, selection.size()) * (long) Native.POINTER_SIZE)) {
            var result = new PointerByReference();
            check(Shell.INSTANCE.SHGetDesktopFolder(result), "SHGetDesktopFolder");
            desktop = result.getValue();
            Pointer parent = parse(directory, pidls);
            check(call(desktop, 5, parent, null, folderIid, result), "IShellFolder.BindToObject");
            folder = result.getValue();
            for (int i = 0; i < selection.size(); i++) {
                var childResult = new PointerByReference();
                check(call(folder, 3, owner, null, new WString(selection.get(i).getFileName().toString()),
                        null, childResult, null), "IShellFolder.ParseDisplayName");
                Pointer child = childResult.getValue();
                pidls.add(child);
                children.setPointer(i * (long) Native.POINTER_SIZE, child);
            }
            if (selection.isEmpty()) {
                check(call(folder, 8, owner, menuIid, result), "IShellFolder.CreateViewObject");
            } else {
                check(call(folder, 10, owner, selection.size(), children, menuIid, null, result),
                        "IShellFolder.GetUIObjectOf");
            }
            handler = result.getValue();
            if (call(handler, 0, menu3Iid, result) >= 0) { handler3 = result.getValue(); }
            else if (call(handler, 0, menu2Iid, result) >= 0) { handler2 = result.getValue(); }

            final Pointer message3 = handler3, message2 = handler2;
            callback = (window, message, w, l, id, data) -> {
                if (message == WM_INITMENUPOPUP || message == WM_DRAWITEM
                        || message == WM_MEASUREITEM || message == WM_MENUCHAR) {
                    if (message3 != null) {
                        var reply = new PointerByReference();
                        if (call(message3, 7, message, w, l, reply) == 0) { return reply.getValue(); }
                    } else if (message2 != null && message != WM_MENUCHAR
                            && call(message2, 6, message, w, l) == 0) {
                        return message == WM_INITMENUPOPUP ? null : Pointer.createConstant(1);
                    }
                }
                return ComCtl.INSTANCE.DefSubclassProc(window, message, w, l);
            };
            subclassInstalled = ComCtl.INSTANCE.SetWindowSubclass(owner, callback, Pointer.createConstant(1), null);
            if (!subclassInstalled) { throw win32("SetWindowSubclass"); }

            User user = User.INSTANCE;
            menu = user.CreatePopupMenu();
            if (menu == null) { throw win32("CreatePopupMenu"); }
            int span = call(handler, 3, menu, 0, FIRST_COMMAND, LAST_COMMAND, 0);
            check(span, "IContextMenu.QueryContextMenu");
            Pointer foreground = user.GetForegroundWindow();
            if (foreground == null || Pointer.nativeValue(user.GetAncestor(foreground, ROOT_OWNER)) != anchor.owner()) {
                return false;
            }
            if (!user.SetForegroundWindow(owner) && !owner.equals(user.GetForegroundWindow())) { return false; }
            int command = user.TrackPopupMenuEx(menu, 0x0102, anchor.x(), anchor.y(), owner, null);
            if (command == 0) { return false; }
            if (command < FIRST_COMMAND || command >= FIRST_COMMAND + (span & 0xffff) || command > LAST_COMMAND) {
                throw new IOException("Windows 菜单返回无效的命令编号");
            }
            System.out.println(COMMAND_SELECTED);
            System.out.flush();
            if (request.read() != 1) { return false; }
            boolean propertySheet = isPropertiesCommand(handler, command);
            if (propertySheet && selection.size() <= 1) {
                Path target = selection.isEmpty() ? directory : selection.getFirst();
                String name = target.toString();
                boolean drive = name.matches("(?i)[a-z]:\\\\");
                WString propertyTarget = new WString(drive ? name.substring(0, 2) : name);
                if (!Shell.INSTANCE.SHObjectProperties(owner, drive ? 4 : 2, propertyTarget, null)) {
                    throw win32("SHObjectProperties");
                }
            } else {
                invoke(handler, owner, command, directory, anchor);
            }
            awaitShellWindows(owner, propertySheet);
            return true;
        } finally {
            if (subclassInstalled) { ComCtl.INSTANCE.RemoveWindowSubclass(owner, callback, Pointer.createConstant(1)); }
            if (menu != null) { User.INSTANCE.DestroyMenu(menu); }
            release(handler2);
            release(handler3);
            release(handler);
            release(folder);
            release(desktop);
            pidls.forEach(Ole.INSTANCE::CoTaskMemFree);
        }
    }

    private static Pointer parse(Path path, List<Pointer> pidls) throws IOException {
        var result = new PointerByReference();
        check(Shell.INSTANCE.SHParseDisplayName(new WString(path.toString()), null, result, 0, null),
                "SHParseDisplayName");
        Pointer pidl = result.getValue();
        pidls.add(pidl);
        return pidl;
    }

    private static void invoke(Pointer handler, Pointer owner, int command, Path directory, Anchor anchor)
            throws IOException {
        String path = directory.toString();
        try (var wideDirectory = new Memory((path.length() + 1L) * Native.WCHAR_SIZE)) {
            wideDirectory.setWideString(0, path);
            var info = new InvokeInfo();
            info.size = info.size();
            info.mask = 0x00004000 | 0x20000000 | 0x00000100; // UNICODE | PTINVOKE | NOASYNC
            info.owner = owner;
            info.verb = Pointer.createConstant(command - FIRST_COMMAND);
            info.verbW = info.verb;
            info.directoryW = wideDirectory;
            info.show = 1;
            info.point.x = anchor.x();
            info.point.y = anchor.y();
            info.write();
            check(call(handler, 4, info.getPointer()), "IContextMenu.InvokeCommand");
        }
    }

    private static boolean isPropertiesCommand(Pointer handler, int command) {
        try (var name = new Memory(128)) {
            name.clear();
            int result = call(handler, 5, Pointer.createConstant(command - FIRST_COMMAND), 4, null, name, 64);
            return result == 0 && "properties".equalsIgnoreCase(name.getWideString(0));
        }
    }

    private static void awaitShellWindows(Pointer owner, boolean propertySheet) throws IOException {
        // Some property sheets are created on a Shell thread after InvokeCommand returns.
        long deadline = System.nanoTime() + (propertySheet ? 5_000_000_000L : 350_000_000L);
        var user = User.INSTANCE;
        var message = new Message();
        int processId = (int) ProcessHandle.current().pid();
        var visible = new boolean[1];
        var windowProcess = new IntByReference();
        User.WindowVisitor visitor = (window, data) -> {
            if (!owner.equals(window) && user.IsWindowVisible(window)) {
                user.GetWindowThreadProcessId(window, windowProcess);
                visible[0] = windowProcess.getValue() == processId || owner.equals(user.GetWindow(window, 4));
            }
            return !visible[0];
        };
        boolean sawWindow = false;
        while (true) {
            while (user.PeekMessageW(message, null, 0, 0, 1)) {
                if (message.message == 0x12) { return; } // WM_QUIT
                user.TranslateMessage(message);
                user.DispatchMessageW(message);
            }
            visible[0] = false;
            user.EnumWindows(visitor, null);
            if (visible[0]) { sawWindow = true; }
            else if (sawWindow || System.nanoTime() >= deadline) { return; }
            try { Thread.sleep(40); }
            catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("Windows 菜单窗口等待已中断", interrupted);
            }
        }
    }

    private static Memory guid(String value) throws IOException {
        var guid = new Memory(16);
        int result = Ole.INSTANCE.CLSIDFromString(new WString(value), guid);
        if (result < 0) { guid.close(); check(result, "CLSIDFromString"); }
        return guid;
    }

    private static void release(Pointer object) { if (object != null) { call(object, 2); } }

    private static int call(Pointer object, int slot, Object... args) {
        var params = new Object[args.length + 1];
        params[0] = object;
        System.arraycopy(args, 0, params, 1, args.length);
        return Function.getFunction(object.getPointer(0).getPointer(slot * (long) Native.POINTER_SIZE),
                Function.ALT_CONVENTION).invokeInt(params);
    }

    private static void check(int result, String action) throws IOException {
        if (result < 0) { throw new IOException(action + " HRESULT=0x" + Integer.toHexString(result)); }
    }

    private static IOException win32(String action) {
        return new IOException(action + " Win32=" + Native.getLastError());
    }

    @Structure.FieldOrder({"x", "y"})
    public static class Point extends Structure {
        public int x, y;
    }

    @Structure.FieldOrder({"size", "mask", "owner", "verb", "parameters", "directory", "show",
            "hotKey", "icon", "title", "verbW", "parametersW", "directoryW", "titleW", "point"})
    public static class InvokeInfo extends Structure {
        public int size, mask;
        public Pointer owner, verb, parameters, directory;
        public int show, hotKey;
        public Pointer icon, title, verbW, parametersW, directoryW, titleW;
        public Point point = new Point();
    }

    @Structure.FieldOrder({"window", "message", "w", "l", "time", "point", "privateData"})
    public static class Message extends Structure {
        public Pointer window;
        public int message;
        public Pointer w, l;
        public int time;
        public Point point = new Point();
        public int privateData;
    }

    public interface User extends StdCallLibrary {
        User INSTANCE = Native.load("user32", User.class);
        interface WindowVisitor extends StdCallCallback {
            boolean invoke(Pointer window, Pointer data);
        }
        boolean EnumWindows(WindowVisitor visitor, Pointer data);
        boolean IsWindowVisible(Pointer window);
        Pointer GetWindow(Pointer window, int relationship);
        int GetWindowThreadProcessId(Pointer window, IntByReference process);
        boolean PeekMessageW(Message message, Pointer window, int first, int last, int flags);
        boolean TranslateMessage(Message message);
        Pointer DispatchMessageW(Message message);
        Pointer GetActiveWindow();
        Pointer GetAncestor(Pointer window, int flags);
        boolean ClientToScreen(Pointer window, Point point);
        boolean AllowSetForegroundWindow(int processId);
        Pointer GetForegroundWindow();
        boolean SetForegroundWindow(Pointer window);
        Pointer SetThreadDpiAwarenessContext(Pointer context);
        Pointer CreateWindowExW(int extendedStyle, WString className, WString title, int style, int x,
                               int y, int width, int height, Pointer parent, Pointer menu, Pointer instance, Pointer data);
        boolean SetLayeredWindowAttributes(Pointer window, int colorKey, byte opacity, int flags);
        boolean ShowWindow(Pointer window, int how);
        boolean DestroyWindow(Pointer window);
        Pointer CreatePopupMenu();
        boolean DestroyMenu(Pointer menu);
        int TrackPopupMenuEx(Pointer menu, int flags, int x, int y, Pointer window, Pointer parameters);
    }

    public interface Shell extends StdCallLibrary {
        Shell INSTANCE = Native.load("shell32", Shell.class);
        boolean SHObjectProperties(Pointer owner, int type, WString path, WString page);
        int SHGetDesktopFolder(PointerByReference folder);
        int SHParseDisplayName(WString name, Pointer context, PointerByReference pidl, int flags, Pointer attributes);
    }

    public interface Ole extends StdCallLibrary {
        Ole INSTANCE = Native.load("ole32", Ole.class);
        int OleInitialize(Pointer reserved);
        void OleUninitialize();
        int CLSIDFromString(WString value, Pointer guid);
        void CoTaskMemFree(Pointer value);
    }

    public interface ComCtl extends StdCallLibrary {
        ComCtl INSTANCE = Native.load("comctl32", ComCtl.class);
        interface SubclassProc extends StdCallCallback {
            Pointer invoke(Pointer window, int message, Pointer w, Pointer l, Pointer id, Pointer data);
        }
        boolean SetWindowSubclass(Pointer window, SubclassProc callback, Pointer id, Pointer data);
        boolean RemoveWindowSubclass(Pointer window, SubclassProc callback, Pointer id);
        Pointer DefSubclassProc(Pointer window, int message, Pointer w, Pointer l);
    }
}
