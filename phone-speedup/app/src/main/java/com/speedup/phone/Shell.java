package com.speedup.phone;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

/** Runs shell commands with ADB-level rights through Shizuku. */
final class Shell {
    static final class Result {
        final int code;
        final String out;
        Result(int code, String out) { this.code = code; this.out = out; }
        boolean ok() { return code == 0; }
    }

    private static Method newProcess;

    static synchronized Result run(String cmd) {
        try {
            if (newProcess == null) {
                newProcess = Shizuku.class.getDeclaredMethod(
                        "newProcess", String[].class, String[].class, String.class);
                newProcess.setAccessible(true);
            }
            Process p = (Process) newProcess.invoke(null,
                    new String[]{"sh", "-c", cmd + " 2>&1"}, null, null);
            String out = read(p.getInputStream());
            int code = p.waitFor();
            return new Result(code, out.trim());
        } catch (Throwable t) {
            return new Result(-1, String.valueOf(t));
        }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) buf.write(b, 0, n);
        in.close();
        return buf.toString("UTF-8");
    }

    private Shell() {}
}
