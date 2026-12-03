package com.termux.x11;

import android.view.KeyEvent;

/**
 * Translates Android KeyEvent keycodes and Unicode characters to standard X11 KeyCodes (8..255)
 * and X11 KeySyms for the Termux:X11 embedded server keyboard map.
 */
public final class X11KeySymMapper {

    public static final int MIN_KEYCODE = 8;
    public static final int MAX_KEYCODE = 255;
    public static final int KEYSYMS_PER_KEYCODE = 2;

    // Standard X11 Special KeySyms
    public static final int XK_BackSpace = 0xFF08;
    public static final int XK_Tab = 0xFF09;
    public static final int XK_Return = 0xFF0D;
    public static final int XK_Escape = 0xFF1B;
    public static final int XK_Delete = 0xFFFF;
    public static final int XK_Home = 0xFF50;
    public static final int XK_Left = 0xFF51;
    public static final int XK_Up = 0xFF52;
    public static final int XK_Right = 0xFF53;
    public static final int XK_Down = 0xFF54;
    public static final int XK_Page_Up = 0xFF55;
    public static final int XK_Page_Down = 0xFF56;
    public static final int XK_End = 0xFF57;
    public static final int XK_Insert = 0xFF63;
    public static final int XK_F1 = 0xFFBE;
    public static final int XK_F2 = 0xFFBF;
    public static final int XK_F3 = 0xFFC0;
    public static final int XK_F4 = 0xFFC1;
    public static final int XK_F5 = 0xFFC2;
    public static final int XK_F6 = 0xFFC3;
    public static final int XK_F7 = 0xFFC4;
    public static final int XK_F8 = 0xFFC5;
    public static final int XK_F9 = 0xFFC6;
    public static final int XK_F10 = 0xFFC7;
    public static final int XK_F11 = 0xFFC8;
    public static final int XK_F12 = 0xFFC9;
    public static final int XK_Shift_L = 0xFFE1;
    public static final int XK_Control_L = 0xFFE3;
    public static final int XK_Alt_L = 0xFFE9;
    public static final int XK_Super_L = 0xFFEB;

    // Fixed X11 keycodes in our keymap table (offset by +8 per X11 spec)
    private static final int[][] KEYMAP = new int[256][2];

    static {
        // Printable ASCII 32..126 mapped to keycodes 32..126
        for (int c = 32; c <= 126; c++) {
            KEYMAP[c][0] = c;
            if (c >= 'a' && c <= 'z') {
                KEYMAP[c][1] = Character.toUpperCase(c);
            } else {
                KEYMAP[c][1] = shiftedAscii(c);
            }
        }
        // Special keys in keycodes 130..165
        setKey(130, XK_BackSpace, XK_BackSpace);
        setKey(131, XK_Tab, XK_Tab);
        setKey(132, XK_Return, XK_Return);
        setKey(133, XK_Escape, XK_Escape);
        setKey(134, XK_Delete, XK_Delete);
        setKey(135, XK_Home, XK_Home);
        setKey(136, XK_End, XK_End);
        setKey(137, XK_Page_Up, XK_Page_Up);
        setKey(138, XK_Page_Down, XK_Page_Down);
        setKey(139, XK_Left, XK_Left);
        setKey(140, XK_Up, XK_Up);
        setKey(141, XK_Right, XK_Right);
        setKey(142, XK_Down, XK_Down);
        setKey(143, XK_Insert, XK_Insert);
        setKey(144, XK_Shift_L, XK_Shift_L);
        setKey(145, XK_Control_L, XK_Control_L);
        setKey(146, XK_Alt_L, XK_Alt_L);
        setKey(147, XK_Super_L, XK_Super_L);
        setKey(148, XK_F1, XK_F1);
        setKey(149, XK_F2, XK_F2);
        setKey(150, XK_F3, XK_F3);
        setKey(151, XK_F4, XK_F4);
        setKey(152, XK_F5, XK_F5);
        setKey(153, XK_F6, XK_F6);
        setKey(154, XK_F7, XK_F7);
        setKey(155, XK_F8, XK_F8);
        setKey(156, XK_F9, XK_F9);
        setKey(157, XK_F10, XK_F10);
        setKey(158, XK_F11, XK_F11);
        setKey(159, XK_F12, XK_F12);
    }

    private static void setKey(int keycode, int unshifted, int shifted) {
        KEYMAP[keycode][0] = unshifted;
        KEYMAP[keycode][1] = shifted;
    }

    private static int shiftedAscii(int c) {
        switch (c) {
            case '1': return '!';
            case '2': return '@';
            case '3': return '#';
            case '4': return '$';
            case '5': return '%';
            case '6': return '^';
            case '7': return '&';
            case '8': return '*';
            case '9': return '(';
            case '0': return ')';
            case '-': return '_';
            case '=': return '+';
            case '[': return '{';
            case ']': return '}';
            case '\\': return '|';
            case ';': return ':';
            case '\'': return '"';
            case ',': return '<';
            case '.': return '>';
            case '/': return '?';
            case '`': return '~';
            default: return c;
        }
    }

    public static int getKeySym(int xKeyCode, int col) {
        if (xKeyCode < 0 || xKeyCode >= KEYMAP.length || col < 0 || col >= KEYSYMS_PER_KEYCODE) {
            return 0;
        }
        return KEYMAP[xKeyCode][col];
    }

    public static int xKeyCodeForKeySym(int keysym) {
        if (keysym >= 32 && keysym <= 126) {
            if (keysym >= 'A' && keysym <= 'Z') {
                return Character.toLowerCase(keysym);
            }
            return keysym;
        }
        for (int kc = 130; kc <= 165; kc++) {
            if (KEYMAP[kc][0] == keysym) return kc;
        }
        return 0;
    }

    public static int xKeyCodeFromAndroid(int androidKeyCode, int unicodeChar) {
        switch (androidKeyCode) {
            case KeyEvent.KEYCODE_DEL: return 130;
            case KeyEvent.KEYCODE_TAB: return 131;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER: return 132;
            case KeyEvent.KEYCODE_ESCAPE: return 133;
            case KeyEvent.KEYCODE_FORWARD_DEL: return 134;
            case KeyEvent.KEYCODE_MOVE_HOME: return 135;
            case KeyEvent.KEYCODE_MOVE_END: return 136;
            case KeyEvent.KEYCODE_PAGE_UP: return 137;
            case KeyEvent.KEYCODE_PAGE_DOWN: return 138;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 139;
            case KeyEvent.KEYCODE_DPAD_UP: return 140;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 141;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 142;
            case KeyEvent.KEYCODE_INSERT: return 143;
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return 144;
            case KeyEvent.KEYCODE_CTRL_LEFT:
            case KeyEvent.KEYCODE_CTRL_RIGHT: return 145;
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT: return 146;
            case KeyEvent.KEYCODE_META_LEFT:
            case KeyEvent.KEYCODE_META_RIGHT: return 147;
            case KeyEvent.KEYCODE_F1: return 148;
            case KeyEvent.KEYCODE_F2: return 149;
            case KeyEvent.KEYCODE_F3: return 150;
            case KeyEvent.KEYCODE_F4: return 151;
            case KeyEvent.KEYCODE_F5: return 152;
            case KeyEvent.KEYCODE_F6: return 153;
            case KeyEvent.KEYCODE_F7: return 154;
            case KeyEvent.KEYCODE_F8: return 155;
            case KeyEvent.KEYCODE_F9: return 156;
            case KeyEvent.KEYCODE_F10: return 157;
            case KeyEvent.KEYCODE_F11: return 158;
            case KeyEvent.KEYCODE_F12: return 159;
            default:
                if (unicodeChar >= 32 && unicodeChar <= 126) {
                    return xKeyCodeForKeySym(unicodeChar);
                }
                if (androidKeyCode >= KeyEvent.KEYCODE_A && androidKeyCode <= KeyEvent.KEYCODE_Z) {
                    return 'a' + (androidKeyCode - KeyEvent.KEYCODE_A);
                }
                if (androidKeyCode >= KeyEvent.KEYCODE_0 && androidKeyCode <= KeyEvent.KEYCODE_9) {
                    return '0' + (androidKeyCode - KeyEvent.KEYCODE_0);
                }
                if (androidKeyCode == KeyEvent.KEYCODE_SPACE) return ' ';
                return 0;
        }
    }

    public static int modifierMaskForKeySym(int keysym) {
        switch (keysym) {
            case XK_Shift_L: return 1;      // ShiftMask
            case XK_Control_L: return 4;    // ControlMask
            case XK_Alt_L: return 8;        // Mod1Mask
            case XK_Super_L: return 64;     // Mod4Mask
            default: return 0;
        }
    }

    private X11KeySymMapper() {}
}
