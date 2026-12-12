package org.telegram.messenger;

import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DetorFontEngine {

    public static final int FONT_NORMAL = 0;
    public static final int FONT_SMALLCAPS = 1;
    public static final int FONT_BOLD = 2;
    public static final int FONT_ITALIC = 3;
    public static final int FONT_BOLD_ITALIC = 4;
    public static final int FONT_MONO = 5;
    public static final int FONT_SCRIPT = 6;
    public static final int FONT_DOUBLE = 7;

    public static final String[] FONT_NAMES = {
            "Normal",
            "ꜱᴍᴀʟʟᴄᴀᴘꜱ",
            "𝗕𝗼𝗹𝗱",
            "𝘐𝘵𝘢𝘭𝘪𝘤",
            "𝘽𝙤𝙡𝙙 𝙄𝙩𝙖𝙡𝙞𝙘",
            "𝙼𝚘𝚗𝚘",
            "𝒮𝒸𝓇𝒾𝓅𝓉",
            "𝔻𝕠𝕦𝕓𝕝𝕖"
    };

    // Protects URLs, @mentions, #hashtags, and /commands from Unicode font conversion
    private static final Pattern PROTECTED_TOKEN = Pattern.compile(
            "(https?://\\S+|t\\.me/\\S+|@[A-Za-z0-9_]{3,}|#[\\p{L}0-9_]+|(?<=^|\\s)/[A-Za-z0-9_@]+)"
    );

    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    public static String getFontName(int fontId) {
        if (fontId < 0 || fontId >= FONT_NAMES.length) return FONT_NAMES[0];
        return FONT_NAMES[fontId];
    }

    public static boolean isAnyAutoStyleActive(long dialogId) {
        return DetorConfig.getEffectiveFont(dialogId) != FONT_NORMAL
                || DetorConfig.isAutoBlockquote()
                || DetorConfig.isAutoSpoiler()
                || DetorConfig.isAutoReverse()
                || DetorConfig.isAutoMocking()
                || !TextUtils.isEmpty(DetorConfig.getMsgPrefix())
                || !TextUtils.isEmpty(DetorConfig.getMsgSuffix());
    }

    public static String applyOutgoingText(long peer, String text) {
        if (TextUtils.isEmpty(text)) return text;
        // Skip pure bot commands (e.g. "/start")
        String trimmed = text.trim();
        if (trimmed.startsWith("/") && !trimmed.contains(" ")) {
            return text;
        }

        String out = text;

        if (DetorConfig.isAutoReverse()) {
            out = new StringBuilder(out).reverse().toString();
        }
        if (DetorConfig.isAutoMocking()) {
            out = toMocking(out);
        }

        int font = DetorConfig.getEffectiveFont(peer);
        if (font != FONT_NORMAL) {
            out = applyFontSafe(out, font);
        }

        String prefix = DetorConfig.getMsgPrefix();
        String suffix = DetorConfig.getMsgSuffix();
        if (!TextUtils.isEmpty(prefix)) {
            out = prefix + " " + out;
        }
        if (!TextUtils.isEmpty(suffix)) {
            out = out + " " + suffix;
        }
        return out;
    }

    public static ArrayList<TLRPC.MessageEntity> applyOutgoingEntities(String finalText, ArrayList<TLRPC.MessageEntity> existing) {
        if (TextUtils.isEmpty(finalText)) return existing;
        boolean quote = DetorConfig.isAutoBlockquote();
        boolean spoiler = DetorConfig.isAutoSpoiler();
        if (!quote && !spoiler) return existing;

        ArrayList<TLRPC.MessageEntity> list = existing != null ? new ArrayList<>(existing) : new ArrayList<>();
        int len = finalText.length();

        if (quote) {
            boolean hasQuote = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) instanceof TLRPC.TL_messageEntityBlockquote) {
                    hasQuote = true;
                    break;
                }
            }
            if (!hasQuote) {
                TLRPC.TL_messageEntityBlockquote bq = new TLRPC.TL_messageEntityBlockquote();
                bq.offset = 0;
                bq.length = len;
                list.add(bq);
            }
        }

        if (spoiler) {
            boolean hasSpoiler = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) instanceof TLRPC.TL_messageEntitySpoiler) {
                    hasSpoiler = true;
                    break;
                }
            }
            if (!hasSpoiler) {
                TLRPC.TL_messageEntitySpoiler sp = new TLRPC.TL_messageEntitySpoiler();
                sp.offset = 0;
                sp.length = len;
                list.add(sp);
            }
        }
        return list;
    }

    public static String applyFontSafe(String input, int font) {
        if (TextUtils.isEmpty(input) || font == FONT_NORMAL) return input;
        Matcher m = PROTECTED_TOKEN.matcher(input);
        StringBuilder sb = new StringBuilder(input.length() + 16);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) {
                sb.append(convertChunk(input.substring(last, m.start()), font));
            }
            sb.append(m.group());
            last = m.end();
        }
        if (last < input.length()) {
            sb.append(convertChunk(input.substring(last), font));
        }
        return sb.toString();
    }

    private static String convertChunk(String s, int font) {
        StringBuilder sb = new StringBuilder(s.length() * 2);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (font) {
                case FONT_SMALLCAPS:
                    if (c >= 'a' && c <= 'z') sb.append(SMALL_CAPS.charAt(c - 'a'));
                    else sb.append(c);
                    break;
                case FONT_BOLD:
                    if (c >= 'A' && c <= 'Z') sb.append(Character.toChars(0x1D5D4 + (c - 'A')));
                    else if (c >= 'a' && c <= 'z') sb.append(Character.toChars(0x1D5EE + (c - 'a')));
                    else if (c >= '0' && c <= '9') sb.append(Character.toChars(0x1D7EC + (c - '0')));
                    else sb.append(c);
                    break;
                case FONT_ITALIC:
                    if (c >= 'A' && c <= 'Z') sb.append(Character.toChars(0x1D608 + (c - 'A')));
                    else if (c >= 'a' && c <= 'z') sb.append(Character.toChars(0x1D622 + (c - 'a')));
                    else sb.append(c);
                    break;
                case FONT_BOLD_ITALIC:
                    if (c >= 'A' && c <= 'Z') sb.append(Character.toChars(0x1D63C + (c - 'A')));
                    else if (c >= 'a' && c <= 'z') sb.append(Character.toChars(0x1D656 + (c - 'a')));
                    else sb.append(c);
                    break;
                case FONT_MONO:
                    if (c >= 'A' && c <= 'Z') sb.append(Character.toChars(0x1D670 + (c - 'A')));
                    else if (c >= 'a' && c <= 'z') sb.append(Character.toChars(0x1D68A + (c - 'a')));
                    else if (c >= '0' && c <= '9') sb.append(Character.toChars(0x1D7F6 + (c - '0')));
                    else sb.append(c);
                    break;
                case FONT_SCRIPT:
                    appendScriptChar(sb, c);
                    break;
                case FONT_DOUBLE:
                    appendDoubleStruckChar(sb, c);
                    break;
                default:
                    sb.append(c);
            }
        }
        return sb.toString();
    }

    private static void appendScriptChar(StringBuilder sb, char c) {
        switch (c) {
            case 'B': sb.append('\u212C'); return;
            case 'E': sb.append('\u2130'); return;
            case 'F': sb.append('\u2131'); return;
            case 'H': sb.append('\u210B'); return;
            case 'I': sb.append('\u2110'); return;
            case 'L': sb.append('\u2112'); return;
            case 'M': sb.append('\u2133'); return;
            case 'R': sb.append('\u211B'); return;
            case 'e': sb.append('\u212F'); return;
            case 'g': sb.append('\u210A'); return;
            case 'o': sb.append('\u2134'); return;
        }
        if (c >= 'A' && c <= 'Z') sb.append(Character.toChars(0x1D49C + (c - 'A')));
        else if (c >= 'a' && c <= 'z') sb.append(Character.toChars(0x1D4B6 + (c - 'a')));
        else sb.append(c);
    }

    private static void appendDoubleStruckChar(StringBuilder sb, char c) {
        switch (c) {
            case 'C': sb.append('\u2102'); return;
            case 'H': sb.append('\u210D'); return;
            case 'N': sb.append('\u2115'); return;
            case 'P': sb.append('\u2119'); return;
            case 'Q': sb.append('\u211A'); return;
            case 'R': sb.append('\u211D'); return;
            case 'Z': sb.append('\u2124'); return;
        }
        if (c >= 'A' && c <= 'Z') sb.append(Character.toChars(0x1D538 + (c - 'A')));
        else if (c >= 'a' && c <= 'z') sb.append(Character.toChars(0x1D552 + (c - 'a')));
        else if (c >= '0' && c <= '9') sb.append(Character.toChars(0x1D7D8 + (c - '0')));
        else sb.append(c);
    }

    private static String toMocking(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        boolean up = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) {
                sb.append(up ? Character.toUpperCase(c) : Character.toLowerCase(c));
                up = !up;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
