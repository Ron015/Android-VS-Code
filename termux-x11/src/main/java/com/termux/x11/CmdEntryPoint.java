package com.termux.x11;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Termux:X11 CLI entry point (`com.termux.x11.CmdEntryPoint`) compatible with `termux-x11 :0`,
 * `termux-x11 :1`, `--show`, `--stop`, `--list`, and `--resize`. Communicates with the in-app
 * [TermuxX11Manager] control bridge on `127.0.0.1:6099`.
 */
public final class CmdEntryPoint {

    public static void main(String[] args) {
        String command = buildControlCommand(args);
        try (Socket socket = new Socket("127.0.0.1", TermuxX11Manager.CONTROL_PORT);
             PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            out.println(command);
            String response = in.readLine();
            if (response != null) {
                System.out.println(response);
            }
        } catch (Exception e) {
            System.err.println("termux-x11: unable to reach RonIDE X11 manager on 127.0.0.1:"
                    + TermuxX11Manager.CONTROL_PORT + " (" + e.getMessage() + ")");
            System.exit(1);
        }
    }

    public static String buildControlCommand(String[] args) {
        if (args == null || args.length == 0) {
            return "SHOW 0";
        }
        int displayNum = 0;
        String verb = "SHOW";
        String extra = "";
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.startsWith(":")) {
                displayNum = TermuxX11Manager.parseDisplayNum(a);
            } else if ("--list".equals(a) || "-l".equals(a)) {
                return "LIST";
            } else if ("--stop".equals(a)) {
                verb = "STOP";
            } else if ("--start".equals(a) || "--background".equals(a)) {
                verb = "START";
            } else if ("--show".equals(a)) {
                verb = "SHOW";
            } else if ("--resize".equals(a) && i + 1 < args.length) {
                String[] dims = args[++i].toLowerCase().split("x");
                if (dims.length == 2) {
                    verb = "RESIZE";
                    extra = " " + dims[0] + " " + dims[1];
                }
            }
        }
        return verb + " " + displayNum + extra;
    }

    private CmdEntryPoint() {}
}
