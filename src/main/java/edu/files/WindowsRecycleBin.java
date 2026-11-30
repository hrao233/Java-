package edu.files;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

final class WindowsRecycleBin {
    private static final int CLSCTX_INPROC_SERVER = 1;
    private static final int RECYCLE_ONLY = 0x00080000; // FOFX_RECYCLEONDELETE
    private static final int STOP_ON_ERROR = 0x00100000; // FOFX_EARLYFAILURE
    private static final int NO_ERROR_UI = 0x0400;
    private static final int NO_PROGRESS_UI = 0x0004;
    private static final int RELEASE = 2;
    private static final int SET_OPERATION_FLAGS = 5;
    private static final int DELETE_ITEM = 18;
    private static final int PERFORM_OPERATIONS = 21;
    private static final int GET_ANY_OPERATIONS_ABORTED = 22;

    private interface Ole extends WindowsShellItems.Ole {
        int CLSIDFromString(WString name, Pointer result);
        int CoCreateInstance(Pointer clsid, Pointer outer, int context, Pointer iid, PointerByReference result);
    }

    private interface Shell extends StdCallLibrary {
        int SHQueryRecycleBinW(WString root, Pointer info);
        int SHCreateItemFromParsingName(WString path, Pointer context, Pointer iid, PointerByReference item);
    }

    private static final class Api {
        static final Ole OLE = Native.load("ole32", Ole.class);
        static final Shell SHELL = Native.load("shell32", Shell.class);
    }

    private WindowsRecycleBin() { }

    static boolean recycle(Path fullPath, NtfsFileOperations.Item expected) throws IOException {
        // Native capture proves fixed local NTFS and rejects reparse points.
        if (expected == null || !fullPath.equals(expected.path())
                || fullPath.startsWith(fullPath.getRoot().resolve("$Recycle.Bin"))) {
            throw unavailable(fullPath);
        }
        try {
            if (Api.OLE.OleInitialize(null) < 0) { throw unavailable(fullPath); }
        } catch (LinkageError failure) {
            throw unavailable(fullPath);
        }
        Pointer operation = null;
        Pointer item = null;
        try (var clsid = new Memory(16); var operationIid = new Memory(16); var itemIid = new Memory(16);
             var binInfo = new Memory(24)) {
            // SHQUERYRBINFO on the supported x64 ABI: DWORD, padding, two 64-bit values.
            binInfo.clear();
            binInfo.setInt(0, (int) binInfo.size());
            if (Api.SHELL.SHQueryRecycleBinW(new WString(fullPath.getRoot().toString()), binInfo) != 0) {
                throw unavailable(fullPath);
            }
            var result = new PointerByReference();
            if (Api.OLE.CLSIDFromString(new WString("{3AD05575-8857-4850-9277-11B85BDB8E09}"), clsid) < 0
                    || Api.OLE.CLSIDFromString(new WString("{947AAB5F-0A5C-4C13-B4D6-4BF7836FC9F8}"), operationIid) < 0
                    || Api.OLE.CLSIDFromString(new WString("{43826D1E-E718-42EE-BC55-A1E261C37BFE}"), itemIid) < 0
                    || Api.OLE.CoCreateInstance(clsid, null, CLSCTX_INPROC_SERVER, operationIid, result) < 0) {
                throw unavailable(fullPath);
            }
            operation = result.getValue();
            if (operation == null || call(operation, SET_OPERATION_FLAGS,
                    RECYCLE_ONLY | STOP_ON_ERROR | NO_ERROR_UI | NO_PROGRESS_UI) < 0) {
                throw unavailable(fullPath);
            }
            result = new PointerByReference();
            if (Api.SHELL.SHCreateItemFromParsingName(new WString(fullPath.toString()), null, itemIid, result) < 0) {
                throw unavailable(fullPath);
            }
            item = result.getValue();
            if (item == null || call(operation, DELETE_ITEM, item, null) < 0) { throw unavailable(fullPath); }
            try {
                NtfsFileOperations.verify(expected);
            } catch (IOException changed) {
                var refused = new LocalFiles.RecycleUnavailable("回收前无法重新核验原项目，请刷新后重新选择", fullPath);
                refused.initCause(changed);
                throw refused;
            }
            if (call(operation, PERFORM_OPERATIONS) < 0) { return false; }
            var aborted = new IntByReference();
            return call(operation, GET_ANY_OPERATIONS_ABORTED, aborted) >= 0 && aborted.getValue() == 0
                    && Files.notExists(fullPath, NOFOLLOW_LINKS);
        } finally {
            if (item != null) { call(item, RELEASE); }
            if (operation != null) { call(operation, RELEASE); }
            Api.OLE.OleUninitialize();
        }
    }

    private static LocalFiles.RecycleUnavailable unavailable(Path path) {
        return new LocalFiles.RecycleUnavailable("此位置无法安全使用 Windows 回收站，已拒绝操作", path);
    }

    private static int call(Pointer object, int slot, Object... arguments) {
        Pointer address = object.getPointer(0).getPointer((long) slot * Native.POINTER_SIZE);
        Object[] parameters = new Object[arguments.length + 1];
        parameters[0] = object;
        System.arraycopy(arguments, 0, parameters, 1, arguments.length);
        return Function.getFunction(address, Function.ALT_CONVENTION).invokeInt(parameters);
    }
}
