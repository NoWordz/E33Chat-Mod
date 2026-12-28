package com.niuqu.e33chat.compat;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.Platform;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.File;
import java.util.Locale;

/** System image chooser; the GLFW handle must be resolved on the render thread. */
public final class SystemImagePicker {
    private static final String[] TYPES = {"*.png", "*.jpg", "*.jpeg", "*.gif"};
    private SystemImagePicker() {}

    static long owner(long window) {
        return Platform.get() == Platform.WINDOWS ? org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window) : 0;
    }

    static File choose(long owner, String title) {
        String path;
        if (Platform.get() == Platform.WINDOWS) {
            path = windows(owner, title);
        } else {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var patterns = stack.mallocPointer(TYPES.length);
                for (String type : TYPES) patterns.put(stack.UTF8(type));
                path = TinyFileDialogs.tinyfd_openFileDialog(title, (CharSequence)null, patterns.flip(), "PNG, JPEG, GIF", false);
            }
        }
        if (path == null) return null;
        File file = new File(path);
        String name = file.getName().toLowerCase(Locale.ROOT);
        for (String type : TYPES) {
            if (name.endsWith(type.substring(1)) && file.isFile() && file.canRead()) return file;
        }
        throw new IllegalArgumentException("Unreadable or unsupported image");
    }

    // Same Unicode common dialog and OPENFILENAMEW layout as AtomChat's Win32 backend.
    private static String windows(long owner, String title) {
        if (owner == 0) throw new IllegalStateException("Missing Minecraft HWND");
        var args = new OpenFileName();
        args.size = args.size();
        args.owner = Pointer.createConstant(owner);
        args.title = new WString(title);
        args.filter = new WString("PNG, JPEG, GIF\0" + String.join(";", TYPES) + "\0");
        args.filterIndex = 1;
        // EXPLORER | FILEMUSTEXIST | PATHMUSTEXIST | NOCHANGEDIR | HIDEREADONLY
        args.flags = 0x80000 | 0x1000 | 0x800 | 8 | 4;
        args.capacity = 32768;
        try (Memory buffer = new Memory((long)args.capacity * Native.WCHAR_SIZE)) {
            buffer.clear();
            args.file = buffer;
            Common api = Native.load("comdlg32", Common.class);
            if (api.GetOpenFileNameW(args)) return buffer.getWideString(0);
            int error = api.CommDlgExtendedError();
            if (error != 0) throw new IllegalStateException("Win32 dialog error " + error);
            return null;
        }
    }

    interface Common extends StdCallLibrary {
        boolean GetOpenFileNameW(OpenFileName args);
        int CommDlgExtendedError();
    }

    @Structure.FieldOrder({"size", "owner", "instance", "filter", "customFilter", "customSize", "filterIndex",
            "file", "capacity", "fileTitle", "titleSize", "directory", "title", "flags", "offset", "extension",
            "defaultExtension", "data", "hook", "template", "reserved", "reservedSize", "flagsEx"})
    public static final class OpenFileName extends Structure {
        public int size;
        public Pointer owner, instance;
        public WString filter;
        public Pointer customFilter;
        public int customSize, filterIndex;
        public Pointer file;
        public int capacity;
        public Pointer fileTitle;
        public int titleSize;
        public WString directory, title;
        public int flags;
        public short offset, extension;
        public Pointer defaultExtension, data, hook, template, reserved;
        public int reservedSize, flagsEx;
    }
}
